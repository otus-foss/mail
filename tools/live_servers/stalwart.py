"""A throwaway Stalwart on 127.0.0.1 ports 38025 to 38587, set up from an empty data folder.

Its only domain is example.org, and mail for any other domain goes to a closed local port, so
nothing leaves the machine.
"""

from __future__ import annotations

import json
import os
import shutil
import subprocess
from pathlib import Path

from web import jmap, wait_for

PASSWORD = "Compat-Test-Pw-2026"
SETUP_PORT = 38090
HTTP_PORT = 38080
ADMIN = ("admin", "compat-admin-pw")
USING = ["urn:ietf:params:jmap:core", "urn:stalwart:jmap"]
# Permissions whose absence takes Sieve, contacts, and submission out of an account's session.
WITHHELD = [
    "emailSend",
    "jmapAddressBookGet",
    "jmapContactCardCreate",
    "jmapContactCardGet",
    "jmapContactCardQuery",
    "jmapEmailSubmissionCreate",
    "jmapEmailSubmissionGet",
    "jmapIdentityGet",
    "jmapSieveScriptCreate",
    "jmapSieveScriptDestroy",
    "jmapSieveScriptGet",
    "jmapSieveScriptQuery",
    "jmapSieveScriptUpdate",
    "jmapSieveScriptValidate",
]
# The limits of the second run, low enough that ordinary mail crosses each of them. Mail reads every
# mailbox in one call, so maxGetResults stays above the folders the tests make. Its refresh sends
# seven calls in one request whatever the server allows, so a lower maxMethodCalls would stop every
# test at the second load.
LOW_LIMITS = {
    "maxGetResults": 40,
    "maxSetObjects": 4,
    "maxMethodCalls": 8,
    "maxUploadSize": 100_000,
}


class Stalwart:
    name = "stalwart"

    def __init__(self, work: Path, binary: Path, limits: bool = False) -> None:
        self.binary = binary.resolve()
        self.work = work / ("stalwart-limits" if limits else "stalwart")
        self.limits = limits
        self.process: subprocess.Popen | None = None

    def __enter__(self) -> Stalwart:
        shutil.rmtree(self.work, ignore_errors=True)
        (self.work / "data").mkdir(parents=True)
        try:
            self._bootstrap()
            self._provision()
            self._start({"STALWART_PUBLIC_URL": f"http://127.0.0.1:{HTTP_PORT}"}, HTTP_PORT)
        except BaseException:
            # Python skips __exit__ when __enter__ fails.
            self._stop()
            raise
        return self

    def __exit__(self, *_: object) -> None:
        self._stop()

    def properties(self) -> dict[str, str]:
        version = subprocess.run(
            [str(self.binary), "--version"], capture_output=True, text=True, check=True
        )
        return {
            "version": version.stdout.strip(),
            "url": f"http://127.0.0.1:{HTTP_PORT}/.well-known/jmap",
            "password": PASSWORD,
            "user": "ada@example.org",
            "other": "grace@example.org",
            "limited": "limited@example.org",
            **({"limits": "true"} if self.limits else {}),
        }

    def _start(self, environment: dict[str, str], port: int) -> None:
        with (self.work / f"server-{port}.log").open("a") as log:
            self.process = subprocess.Popen(
                [str(self.binary), "--config", str(self.work / "config.json")],
                env={**os.environ, **environment},
                stdout=log,
                stderr=log,
                start_new_session=True,
            )
        wait_for(f"http://127.0.0.1:{port}/jmap/session")

    def _stop(self) -> None:
        if not self.process:
            return
        self.process.terminate()
        try:
            self.process.wait(timeout=30)
        except subprocess.TimeoutExpired:
            self.process.kill()
            self.process.wait()
        self.process = None

    def _setup(self, *calls: list) -> list:
        url = f"http://127.0.0.1:{SETUP_PORT}/jmap/"
        return jmap(
            url, ADMIN, USING, [[name, args, str(i)] for i, (name, args) in enumerate(calls)]
        )

    def _setup_environment(self, **extra: str) -> dict[str, str]:
        return {
            "STALWART_RECOVERY_MODE_PORT": str(SETUP_PORT),
            "STALWART_RECOVERY_MODE_BIND": "127.0.0.1",
            "STALWART_RECOVERY_ADMIN": ":".join(ADMIN),
            "STALWART_PUBLIC_URL": f"http://127.0.0.1:{SETUP_PORT}",
            **extra,
        }

    def _bootstrap(self) -> None:
        self._start(self._setup_environment(), SETUP_PORT)
        log = {
            "@type": "Log",
            "path": f"{self.work}/logs/",
            "prefix": "stalwart.log",
            "rotate": "daily",
            "ansi": False,
            "multiline": False,
            "enable": True,
            "level": "info",
            "lossy": False,
            "events": {},
            "eventsPolicy": "exclude",
        }
        store = {
            "@type": "RocksDb",
            "path": f"{self.work}/data/",
            "blobSize": 4096,
            "bufferSize": 134_217_728,
            "poolWorkers": None,
            "cacheSize": None,
        }
        settings = {
            "defaultHostname": "mail.example.org",
            "defaultDomain": "example.org",
            "requestTlsCertificate": False,
            "generateDkimKeys": False,
            "dataStore": store,
            "tracer": log,
        }
        self._setup(
            ("x:Bootstrap/set", {"accountId": "d333333", "update": {"singleton": settings}})
        )
        self._stop()

    def _provision(self) -> None:
        self._start(self._setup_environment(STALWART_RECOVERY_MODE="true"), SETUP_PORT)
        found = self._setup(("x:Domain/get", {"accountId": "d333333", "ids": None}))
        domain = found[0][1]["list"][0]["id"]
        self._setup(
            ("x:NetworkListener/set", {"accountId": "d333333", "create": _listeners()}),
            ("x:MtaRoute/set", {"accountId": "d333333", "create": {"r": _closed_route()}}),
            ("x:MtaOutboundStrategy/set", _singleton({"route": _local_or_closed()})),
            ("x:Http/set", _singleton(_no_rate_limit())),
            ("x:Account/set", {"accountId": "d333333", "create": _accounts(domain)}),
        )
        if self.limits:
            self._setup(("x:Jmap/set", _singleton(LOW_LIMITS)))
        self._stop()


def _singleton(update: dict) -> dict:
    return {"accountId": "d333333", "update": {"singleton": json.loads(json.dumps(update))}}


def _listeners() -> dict:
    ports = {"http": HTTP_PORT, "smtp": 38025, "imap": 38143, "submission": 38587}
    protocols = {"http": "http", "smtp": "smtp", "imap": "imap", "submission": "smtp"}
    return {
        name: {
            "name": name,
            "protocol": protocols[name],
            "bind": {f"127.0.0.1:{port}": True},
            "useTls": False,
        }
        for name, port in ports.items()
    }


def _closed_route() -> dict:
    return {
        "@type": "Relay",
        "name": "closed",
        "host": "127.0.0.1",
        "port": 9,
        "protocol": "smtp",
        "implicitTls": False,
        "allowInvalidCerts": True,
        "auth": {"@type": "None"},
    }


def _local_or_closed() -> dict:
    local = {"if": "is_local_domain(rcpt_domain)", "then": "'local'"}
    return {"match": {"0": local}, "else": "'closed'"}


def _no_rate_limit() -> dict:
    limit = {"count": 1_000_000, "period": 60_000}
    return {"rateLimitAuthenticated": limit, "rateLimitAnonymous": limit}


def _accounts(domain: str) -> dict:
    def user(name: str, description: str, **more: object) -> dict:
        return {
            "@type": "User",
            "name": name,
            "domainId": domain,
            "description": description,
            "roles": {"@type": "User"},
            "credentials": {"0": {"@type": "Password", "secret": PASSWORD}},
            **more,
        }

    withheld = {
        "@type": "Merge",
        "disabledPermissions": dict.fromkeys(WITHHELD, True),
        "enabledPermissions": {},
    }
    return {
        "a": user("ada", "Ada Lovelace"),
        "g": user("grace", "Grace Hopper"),
        "l": user("limited", "Limited Account", permissions=withheld),
    }
