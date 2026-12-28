import sqlite3
import tempfile
import time
import unittest
from unittest.mock import patch

from push_bridge import store
from push_bridge.store import Store

TOKEN = "ab" * 32
KEY = "12345678-1234-1234-1234-123456789012"


def register(target, token=TOKEN):
    """A confirmed route that is not active yet."""
    route = target.create(token, KEY, "pushed")
    target.confirm(route["id"])
    return route


def activate(target, route):
    """Delivers and acknowledges a verification push, then activates the route."""
    target.acknowledge(route, target.save(route, b"x", 60, active=False))
    target.update(route, True)


class StoreTest(unittest.TestCase):
    def setUp(self):
        self.directory = tempfile.TemporaryDirectory()
        self.addCleanup(self.directory.cleanup)
        self.path = self.directory.name + "/push.sqlite"
        self.store = Store(self.path)

    def later(self, seconds):
        return patch("push_bridge.store.time.time", return_value=time.time() + seconds)

    def test_unverified_registrations_free_the_quota_within_an_hour(self):
        with patch.object(store, "MAX_ROUTES", 3):
            kept = register(self.store)
            activate(self.store, kept["id"])
            register(self.store, "cd" * 32)
            register(self.store, "ef" * 32)
            with self.assertRaises(OverflowError):
                register(self.store, "01" * 32)
            with self.later(store.INACTIVE_ROUTE_LIFETIME + 1):
                register(self.store, "01" * 32)
                self.assertIsNotNone(self.store.route(kept["id"]), "An active route lives on")

    def test_an_active_route_lives_until_it_is_renewed(self):
        route = register(self.store)["id"]
        activate(self.store, route)
        with self.later(store.ROUTE_LIFETIME - 60):
            self.assertIsNotNone(self.store.route(route))
        with self.later(store.ROUTE_LIFETIME + 1):
            self.assertIsNone(self.store.route(route))

    def test_a_route_without_a_delivered_push_stays_inactive(self):
        route = register(self.store)["id"]
        self.store.update(route, True)
        self.assertFalse(self.store.route(route)["active"])
        with self.later(store.INACTIVE_ROUTE_LIFETIME + 1):
            self.assertIsNone(self.store.route(route))

    def test_a_pending_route_ends_after_ten_minutes_even_when_updated(self):
        route = self.store.create(TOKEN, KEY, "pushed")["id"]
        self.store.save(route, b"x", 60, active=False)
        self.store.update(route, True)
        self.assertFalse(self.store.route(route)["active"])
        with self.later(store.PENDING_ROUTE_LIFETIME - 60):
            self.assertIsNotNone(self.store.route(route))
        with self.later(store.PENDING_ROUTE_LIFETIME + 1):
            self.assertIsNone(self.store.route(route))

    def test_pending_routes_neither_push_out_a_confirmed_one_nor_block_the_owner(self):
        kept = register(self.store)["id"]
        activate(self.store, kept)
        strangers = [self.store.create(TOKEN, KEY, "pushed")["id"] for _ in range(100)]
        self.assertTrue(self.store.route(kept)["active"])
        waiting = [route for route in strangers if self.store.route(route) is not None]
        self.assertEqual(waiting, strangers[-store.MAX_PENDING_PER_DEVICE :])
        self.assertTrue(register(self.store)["id"])

    def test_pending_routes_do_not_count_toward_the_route_limits(self):
        with patch.object(store, "MAX_ROUTES", 1), patch.object(store, "MAX_ROUTES_PER_DEVICE", 1):
            self.store.create(TOKEN, KEY, "pushed")
            register(self.store)
            with self.assertRaises(OverflowError):
                register(self.store)

    def test_routes_stored_before_confirmation_are_dropped(self):
        path = self.directory.name + "/old.sqlite"
        with sqlite3.connect(path) as database:
            database.execute(
                "CREATE TABLE routes (id TEXT PRIMARY KEY, secret TEXT, token TEXT, key_id TEXT,"
                " active INTEGER DEFAULT 0, expires INTEGER)"
            )
            database.execute("INSERT INTO routes VALUES ('old', '', ?, ?, 1, 0)", (TOKEN, KEY))
        database.close()
        upgraded = Store(path)
        with upgraded.connect() as database:
            self.assertEqual(database.execute("SELECT count(*) FROM routes").fetchone()[0], 0)
        self.assertIsNotNone(upgraded.route(register(upgraded)["id"]))

    def test_an_inactive_route_holds_only_a_few_messages(self):
        route = register(self.store)["id"]
        for _ in range(store.MAX_INACTIVE_MESSAGES):
            self.store.save(route, b"x", 60, active=False)
        with self.assertRaises(OverflowError):
            self.store.save(route, b"x", 60, active=False)

    def test_expired_rows_are_never_served_before_they_are_pruned(self):
        route = register(self.store)["id"]
        message = self.store.save(route, b"x", 60, active=False)
        with self.later(120):
            self.assertEqual(self.store.messages(route), [])
            self.assertIsNone(self.store.message(message))
        with self.store.connect() as database:
            count = database.execute("SELECT count(*) FROM messages").fetchone()[0]
        self.assertEqual(count, 1, "Reading deletes nothing")

    def test_pruning_runs_at_most_once_per_interval(self):
        route = register(self.store)["id"]
        self.store.save(route, b"x", 1, active=False)
        with self.later(10):
            self.store.save(route, b"y", 60, active=False)
        with self.store.connect() as database:
            self.assertEqual(database.execute("SELECT count(*) FROM messages").fetchone()[0], 2)
        with self.later(store.PRUNE_INTERVAL + 1):
            self.store.save(route, b"z", 60, active=False)
        with self.store.connect() as database:
            self.assertEqual(database.execute("SELECT count(*) FROM messages").fetchone()[0], 2)

    def test_an_existing_database_gains_the_indexes(self):
        path = self.directory.name + "/old.sqlite"
        with sqlite3.connect(path) as database:
            database.executescript("""
                CREATE TABLE routes (id TEXT PRIMARY KEY, secret TEXT, token TEXT, key_id TEXT,
                    active INTEGER DEFAULT 0, expires INTEGER);
                CREATE TABLE messages (id TEXT PRIMARY KEY, payload BLOB, expires INTEGER,
                    route TEXT REFERENCES routes(id) ON DELETE CASCADE);
            """)
        database.close()
        with Store(path).connect() as database:
            names = {row[0] for row in database.execute("SELECT name FROM sqlite_master")}
        self.assertTrue({"messages_expires", "routes_expires", "routes_token"} <= names)
