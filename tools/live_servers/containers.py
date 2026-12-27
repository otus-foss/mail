"""Apache James and Cyrus IMAP in Docker, as second servers independent of Stalwart.

Both publish on 127.0.0.1 only, on a network without masquerading, so nothing they send can leave
the machine. The images are pinned by digest.
"""

from __future__ import annotations

import functools
import json
import os
import shlex
import shutil
import subprocess
from pathlib import Path

from web import call, wait_for

NETWORK = "otus-live-servers"
PASSWORD = "Compat-Test-Pw-2026"
STORE_PASSWORD = "james72laBalle"
JAMES = (
    "apache/james:memory-3.9.1"
    "@sha256:093b35e8e11ab63b379799d42cf4a1b095ba43f49da28de5c729c9e848b52e8e"
)
CYRUS = (
    "ghcr.io/cyrusimap/cyrus-docker-test-server"
    "@sha256:41454bbd1501a1400f318b03d80cd49269ebf706b607182817d1677c1a923325"
)


# Gives each user every right on their folders. The image's own step matches only the inbox of a
# user with a domain, whose folders are named user/ada/Drafts@example.org.
CYRUS_GRANT = r"""
use IO::Socket::INET;
my $imap = IO::Socket::INET->new(PeerAddr => "127.0.0.1:8143", Timeout => 10) or die "no IMAP";
sub send_line {
    my ($line) = @_;
    my @answer;
    print $imap "t $line\r\n";
    while (defined(my $reply = <$imap>)) {
        die "$line: $reply" if $reply =~ /^t (NO|BAD)/;
        return @answer if $reply =~ /^t OK/;
        push @answer, $reply;
    }
    die "$line: no answer";
}
scalar <$imap>;
send_line("login admin admin");
for my $user (@ARGV) {
    for (send_line(qq(list "" "user/$user/*\@example.org"))) {
        send_line(qq(setacl "$1" $user\@example.org lrswipkxtecdan)) if m{ "/" "?([^"\r]+)"?\r};
    }
}
"""


@functools.cache
def _needs_docker_group() -> bool:
    """Whether only the docker group reaches Docker. Rootless Docker and contexts need neither."""
    return (
        not os.access("/var/run/docker.sock", os.W_OK)
        and shutil.which("sg") is not None
        and subprocess.run(["docker", "version"], capture_output=True).returncode != 0
    )


def docker(*args: str, check: bool = True) -> subprocess.CompletedProcess:
    command = ["docker", *args]
    if _needs_docker_group():
        command = ["sg", "docker", "-c", shlex.join(command)]
    return subprocess.run(command, check=check, capture_output=True, text=True)


class Container:
    name: str
    image: str

    def __init__(self, work: Path) -> None:
        self.work = work / self.name

    def __enter__(self) -> Container:
        shutil.rmtree(self.work, ignore_errors=True)
        self.work.mkdir(parents=True)
        isolated = "com.docker.network.bridge.enable_ip_masquerade=false"
        docker("network", "create", "--opt", isolated, NETWORK, check=False)
        options = ["--name", f"otus-live-{self.name}", "--network", NETWORK, *self.options()]
        # A taken name fails here, so another run's container is never stopped.
        created = docker("create", *options, self.image, check=False)
        if created.returncode:
            raise RuntimeError(created.stderr.strip())
        self.container = created.stdout.strip()
        try:
            docker("start", self.container)
            self.provision()
        except BaseException:
            # Python skips __exit__ when __enter__ fails.
            self.__exit__()
            raise
        return self

    def __exit__(self, *_: object) -> None:
        log = docker("logs", self.container, check=False)
        (self.work / "server.log").write_text(log.stdout + log.stderr)
        docker("rm", "-f", self.container, check=False)
        docker("network", "rm", NETWORK, check=False)

    def options(self) -> list[str]:
        raise NotImplementedError

    def provision(self) -> None:
        raise NotImplementedError


class James(Container):
    """Mail and submission; no Sieve, contacts, or calendars over JMAP."""

    name = "james"
    image = JAMES
    admin = "http://127.0.0.1:38800"

    def options(self) -> list[str]:
        files = {
            "keystore": None,
            "jmap.properties": [
                "enabled=true",
                "tls.keystoreURL=file://conf/keystore",
                f"tls.secret={STORE_PASSWORD}",
                "delay.sends.enabled=true",
                "url.prefix=http://127.0.0.1:38180",
                "websocket.url.prefix=ws://127.0.0.1:38180",
            ],
            "webadmin.properties": [
                "enabled=true",
                "port=8000",
                "host=0.0.0.0",
                f"password={PASSWORD}",
            ],
        }
        self._keystore()
        mounts = []
        for name, lines in files.items():
            path = self.work / name
            if lines:
                path.write_text("\n".join(lines) + "\n")
            mounts += ["-v", f"{path.resolve()}:/root/conf/{name}:ro"]
        return ["-p", "127.0.0.1:38180:80", "-p", "127.0.0.1:38800:8000", *mounts]

    def _keystore(self) -> None:
        path = self.work / "keystore"
        subprocess.run(
            [
                *("keytool", "-genkeypair", "-alias", "james", "-keyalg", "RSA", "-validity", "30"),
                *("-storetype", "PKCS12", "-keystore", str(path), "-storepass", STORE_PASSWORD),
                *("-dname", "CN=mail.example.org"),
            ],
            check=True,
            capture_output=True,
        )
        path.chmod(0o644)

    def provision(self) -> None:
        wait_for(f"{self.admin}/domains")
        wait_for("http://127.0.0.1:38180/jmap/session")
        headers = {"Password": PASSWORD}
        paths = {"/domains/example.org": None}
        paths |= {f"/users/{name}@example.org": {"password": PASSWORD} for name in ("ada", "grace")}
        for path, body in paths.items():
            status, reply = call(self.admin + path, body=body, method="PUT", headers=headers)
            if status != 204:
                raise RuntimeError(f"James refused {path}: {status} {reply[:200]!r}")

    def properties(self) -> dict[str, str]:
        return {
            "version": "Apache James 3.9.1 (memory)",
            "url": "http://127.0.0.1:38180/.well-known/jmap",
            "password": PASSWORD,
            "user": "ada@example.org",
            "other": "grace@example.org",
        }


class Cyrus(Container):
    """The Cyrus project's test server, whose postfix keeps mail for other domains in Mailpit.

    Its login service accepts any password, so password checks cannot be tested on it.
    """

    name = "cyrus"
    image = CYRUS
    management = "http://127.0.0.1:38201"

    def options(self) -> list[str]:
        # A user of the default domain gets an identity without an address, so pick another one.
        environment = {
            "DEFAULTDOMAIN": "internal.invalid",
            "JMAPBASEURL": "http://127.0.0.1:38280",
            "SERVERNAME": "mail.example.org",
        }
        settings = [value for pair in environment.items() for value in ("-e", "=".join(pair))]
        return ["-p", "127.0.0.1:38280:8080", "-p", "127.0.0.1:38201:8001", *settings]

    def provision(self) -> None:
        # The image makes user1 to user5 and only then starts its management server.
        wait_for(f"{self.management}/user1")
        status, empty = call(f"{self.management}/user1")
        if status != 200:
            raise RuntimeError(f"Cyrus did not export user1: {status}")
        for name in ("ada", "grace"):
            # Only the image's older routes take a dot in a user name.
            path = f"{self.management}/{name}@example.org"
            status, reply = call(path, body=json.loads(empty), method="PUT")
            if status != 204:
                raise RuntimeError(f"Cyrus refused {name}: {status} {reply[:200]!r}")
        deliver = "postconf -e virtual_mailbox_domains=example.org && postfix reload"
        docker("exec", self.container, "sh", "-c", deliver)
        docker("exec", self.container, "perl", "-e", CYRUS_GRANT, "ada", "grace")

    def properties(self) -> dict[str, str]:
        return {
            "version": "Cyrus IMAP 3.13.8-650-g373ea661b",
            "url": "http://127.0.0.1:38280/.well-known/jmap",
            "password": PASSWORD,
            "user": "ada@example.org",
            "other": "grace@example.org",
        }
