import io
import json
import sqlite3
import tempfile
import unittest
from unittest.mock import Mock, patch

import httpx

from push_bridge.application import Application
from push_bridge.store import Store


class DeliveryTest(unittest.TestCase):
    def setUp(self):
        self.directory = tempfile.TemporaryDirectory()
        self.addCleanup(self.directory.cleanup)
        self.store = Store(self.directory.name + "/push.sqlite")
        self.apns = Mock()
        self.apns.send.return_value = True
        self.apns.challenge.return_value = True
        self.app = Application(self.store, self.apns)
        self.route = self.confirmed("ab" * 32)
        self.payload = b"a" * 20 + bytes([65]) + b"b" * 100

    def confirmed(self, token):
        route = self.store.create(token, "key", "pushed")
        self.store.confirm(route["id"])
        return route

    def register(self, token="ab" * 32):
        """Registers over the API; returns the route and the secret pushed to the phone."""
        body = {"deviceToken": token, "keyId": "12345678-1234-1234-1234-123456789012"}
        status, reply = self.request("/v1/routes", "POST", json.dumps(body).encode())
        self.assertEqual(status, 201)
        route = json.loads(reply)
        pushed_to, confirmation = self.apns.challenge.call_args.args
        self.assertEqual(pushed_to, {"id": route["id"], "token": token})
        self.assertNotIn(confirmation, reply.decode())
        return route, confirmation

    def confirm(self, route, confirmation):
        return self.request(
            f"/v1/routes/{route['id']}/confirm",
            "POST",
            json.dumps({"confirmation": confirmation}).encode(),
            secret=route["secret"],
        )[0]

    def request(self, path, method="GET", body=b"", secret=None, **headers):
        return self.call(path, method, body, secret, **headers)[::2]

    def request_with_headers(self, path, method="GET", body=b"", **headers):
        return self.call(path, method, body, None, **headers)[:2]

    def call(self, path, method, body, secret, **headers):
        env = {
            "REQUEST_METHOD": method,
            "PATH_INFO": path,
            "CONTENT_LENGTH": str(len(body)),
            "wsgi.input": io.BytesIO(body),
        }
        env.update(headers)
        if secret:
            env["HTTP_AUTHORIZATION"] = f"Bearer {secret}"
        started = []
        response = b"".join(self.app(env, lambda value, sent: started.append((value, sent))))
        value, sent = started[0]
        return int(value.split()[0]), sent, response

    def push(self):
        return self.request(
            "/v1/push/" + self.route["id"], "POST", self.payload, HTTP_CONTENT_ENCODING="aes128gcm"
        )

    def activate(self):
        """Delivers and acknowledges a verification push, then activates the route."""
        self.assertEqual(self.push()[0], 201)
        route = self.route["id"]
        self.store.acknowledge(route, self.store.messages(route)[0]["id"])
        self.store.update(route, True)

    def test_verification_is_buffered_without_an_alert(self):
        self.assertEqual(self.push()[0], 201)
        self.apns.send.assert_not_called()
        route = self.route
        status, body = self.request(f"/v1/routes/{route['id']}/messages", secret=route["secret"])
        self.assertEqual(status, 200)
        message = json.loads(body)[0]
        self.assertEqual(self.request("/v1/messages/" + message), (200, self.payload))
        self.assertEqual(self.request("/v1/messages/" + message, "DELETE")[0], 204)
        self.assertEqual(self.request("/v1/messages/" + message)[0], 404)

    def test_activation_requires_management_secret(self):
        path = "/v1/routes/" + self.route["id"]
        self.assertEqual(self.request(path, "PATCH", b'{"active":true}', secret="wrong")[0], 404)
        self.assertEqual(self.push()[0], 201)
        self.assertEqual(
            self.request(path, "PATCH", b'{"active":true}', secret=self.route["secret"])[0], 204
        )
        self.assertEqual(self.push()[0], 201)
        self.apns.send.assert_called_once()

    def test_invalid_device_revokes_route(self):
        self.activate()
        self.apns.send.return_value = False
        self.assertEqual(self.push()[0], 410)
        self.assertIsNone(self.store.route(self.route["id"]))

    def test_temporary_failure_is_retryable_and_does_not_fill_storage(self):
        self.activate()
        self.apns.send.side_effect = httpx.ConnectError("offline")
        self.assertEqual(self.push()[0], 503)
        self.assertEqual(self.store.messages(self.route["id"]), [])
        self.assertIsNotNone(self.store.route(self.route["id"]))

    def test_a_locked_database_is_retryable_and_logs_no_capability(self):
        locked = sqlite3.OperationalError("database is locked")
        with (
            patch.object(self.store, "save", side_effect=locked),
            self.assertLogs("push_bridge.application") as logs,
        ):
            status, headers = self.request_with_headers(
                "/v1/push/" + self.route["id"],
                "POST",
                self.payload,
                HTTP_CONTENT_ENCODING="aes128gcm",
            )
        self.assertEqual(status, 503)
        self.assertIn(("Retry-After", "60"), headers)
        self.assertNotIn(self.route["id"], "\n".join(logs.output))

    def test_expired_routes_and_messages_disappear(self):
        self.push()
        with self.store.connect() as database:
            database.execute("UPDATE routes SET expires=0")
        self.assertEqual(self.push()[0], 410)
        self.assertEqual(self.store.messages(self.route["id"]), [])

    def test_restart_keeps_routes_and_ciphertext(self):
        self.push()
        reopened = Store(self.directory.name + "/push.sqlite")
        self.assertEqual(reopened.route(self.route["id"])["token"], "ab" * 32)
        self.assertEqual(len(reopened.messages(self.route["id"])), 1)

    def test_plaintext_oversized_and_malformed_pushes_are_rejected(self):
        path = "/v1/push/" + self.route["id"]
        self.assertEqual(self.request(path, "POST", b"secret mail")[0], 415)
        self.assertEqual(
            self.request(path, "POST", b"x" * 4097, HTTP_CONTENT_ENCODING="aes128gcm")[0], 413
        )
        self.assertEqual(
            self.request(path, "POST", b"invalid", HTTP_CONTENT_ENCODING="aes128gcm")[0], 400
        )
        self.assertEqual(self.store.messages(self.route["id"]), [])

    def test_delete_requires_secret_and_removes_pending_messages(self):
        self.push()
        path = "/v1/routes/" + self.route["id"]
        self.assertEqual(self.request(path, "DELETE")[0], 404)
        self.assertEqual(self.request(path, "DELETE", secret=self.route["secret"])[0], 204)
        self.assertEqual(self.push()[0], 410)

    def test_a_route_rings_only_a_few_times_a_minute(self):
        self.activate()
        with patch("push_bridge.application.time.time", return_value=600):
            for _ in range(10):
                self.assertEqual(self.push()[0], 201)
                self.store.acknowledge(
                    self.route["id"], self.store.messages(self.route["id"])[0]["id"]
                )
            self.assertEqual(self.push()[0], 429)
        self.assertEqual(self.apns.send.call_count, 10)
        with patch("push_bridge.application.time.time", return_value=660):
            self.assertEqual(self.push()[0], 201)

    def test_a_token_apple_does_not_know_gets_no_route(self):
        self.apns.challenge.return_value = False
        body = {"deviceToken": "cd" * 32, "keyId": "12345678-1234-1234-1234-123456789012"}
        status = self.request("/v1/routes", "POST", json.dumps(body).encode())[0]
        self.assertEqual(status, 410)
        self.apns.challenge.side_effect = httpx.ConnectError("offline")
        self.assertEqual(self.request("/v1/routes", "POST", json.dumps(body).encode())[0], 503)
        with self.store.connect() as database:
            count = database.execute("SELECT count(*) FROM routes").fetchone()[0]
        self.assertEqual(count, 1, "Only the route of setUp is left")

    def test_the_token_alone_never_rings_the_phone(self):
        self.route, confirmation = self.register()
        path = "/v1/routes/" + self.route["id"]
        self.assertEqual(self.push()[0], 201)
        self.assertEqual(
            self.request(path, "PATCH", b'{"active":true}', secret=self.route["secret"])[0], 204
        )
        self.assertEqual(self.push()[0], 201)
        self.apns.send.assert_not_called()
        self.assertFalse(self.store.route(self.route["id"])["active"])

    def test_the_phone_confirms_once_and_then_gets_alerts(self):
        self.route, confirmation = self.register()
        path = "/v1/routes/" + self.route["id"]
        # The mail server's verification can arrive before the confirmation does.
        self.assertEqual(self.push()[0], 201)
        self.assertEqual(self.confirm(self.route, confirmation), 204)
        self.assertEqual(self.confirm(self.route, confirmation), 403)
        self.assertEqual(
            self.request(path, "PATCH", b'{"active":true}', secret=self.route["secret"])[0], 204
        )
        self.assertEqual(self.push()[0], 201)
        self.apns.send.assert_called_once()

    def test_a_wrong_confirmation_or_management_secret_confirms_nothing(self):
        route, confirmation = self.register()
        self.assertEqual(self.confirm(route, "guess"), 403)
        self.assertEqual(self.confirm(route, 5), 400)
        self.assertEqual(self.confirm({**route, "secret": "wrong"}, confirmation), 404)
        self.assertIsNotNone(self.store.route(route["id"])["confirmation"])

    @patch("push_bridge.application.MAX_ALERTS_PER_MINUTE", 100)
    def test_route_and_message_quotas_bound_storage(self):
        self.activate()
        for _ in range(32):
            self.assertEqual(self.push()[0], 201)
        self.assertEqual(self.push()[0], 429)
        for _ in range(31):
            self.confirmed("ab" * 32)
        route, confirmation = self.register()
        self.assertEqual(self.confirm(route, confirmation), 429)

    def test_an_unverified_route_buffers_only_a_few_pushes(self):
        for _ in range(4):
            self.assertEqual(self.push()[0], 201)
        self.assertEqual(self.push()[0], 429)
        self.apns.send.assert_not_called()

    def test_registration_rejects_tokens_used_as_paths(self):
        payload = json.dumps(
            {"deviceToken": "../secret", "keyId": "12345678-1234-1234-1234-123456789012"}
        ).encode()
        self.assertEqual(self.request("/v1/routes", "POST", payload)[0], 400)

    def test_messages_cannot_be_acknowledged_through_another_route(self):
        self.push()
        message = self.store.messages(self.route["id"])[0]["id"]
        other = self.confirmed("cd" * 32)
        self.request(
            f"/v1/routes/{other['id']}/messages/{message}", "DELETE", secret=other["secret"]
        )
        self.assertIsNotNone(self.store.message(message))
