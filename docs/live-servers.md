# Live server tests

The tests in `shared/src/androidHostTest/kotlin/com/otusfoss/mail/live` sign Mail in to a real
JMAP server and drive the repositories the screens use, so Core's JMAP client runs too. A second
client, `OtherClient`, puts mail in place and reads back what the server holds. What each server
passed is in Core's
[server compatibility table](https://github.com/otus-foss/core/blob/main/docs/suite/server-compatibility.md).

`checkAll` does not start a server. Without `-Dotus.live.server` every live test is reported as
skipped, and `checkTests` says that they did not run.

## Run them

You need Python 3.11, and Docker for James and Cyrus. For Stalwart you need its binary. Mail is
tested against Stalwart 1.2.2.

```sh
python3 tools/live_servers/run.py stalwart james cyrus --stalwart ~/stalwart/stalwart
```

Name one server to run only it. `--tests com.otusfoss.mail.live.LiveRulesTest` runs one class,
and `--serve` starts the server and waits, without tests.

| Server | What it runs | Address |
| --- | --- | --- |
| `stalwart` | Stalwart from the binary, twice: with its default limits, then with 40 objects per `get`, 4 per `set`, 8 calls per request, and 100 kB uploads. | 127.0.0.1:38080 |
| `james` | Apache James in memory, as a Docker container. | 127.0.0.1:38180 |
| `cyrus` | The Cyrus IMAP test server, as a Docker container. | 127.0.0.1:38280 |

Each run starts from an empty server with made-up `example.org` accounts, and removes its server or
container at the end. A container's name is shared by every checkout on the machine, so a second run
of the same server stops with Docker's "name is already in use". After a run that was killed, remove
its container with `docker rm -f otus-live-james` or `otus-live-cyrus`. The script writes one line
per test to `build/live-servers/<server>/results.txt`, next to the server's log. It exits with 1
when a test failed. A test that fails because of a server or app bug stays failing.

No mail leaves the machine. Stalwart sends mail for any other domain to a closed local port. The
containers run on a Docker network without masquerading and publish on 127.0.0.1 only. Cyrus
keeps the mail it would send outside in the image's Mailpit.

## Add a test

Start it with `live { server -> ... }`, which skips it when no server is named. Sign Mail in with
`LiveMail.signedIn(server)` and seed mail through `OtherClient`, into a folder of its own, so
tests do not see each other's mail. Stalwart indexes new mail a moment after it arrives, so wait
with `eventually` before a search. When a server lacks what the test needs, skip it with
`assumeTrue` and a message that names the server. Read what the server offers through
`OtherClient`, not through Mail, so a Mail that misreads a server fails instead of skipping.

## What they do not cover

- The screens. They run Mail's data layer on the host, without Android.
- TLS and certificates. The servers answer over http on the loopback address.
- Push delivery. A server would have to reach an endpoint outside this machine, so the test only
  checks that a refused subscription is reported and leaves nothing behind.
- Sign-in with a provider (OAuth). Mail offers it on Android, and no test signs in that way.
- Fastmail and other hosted providers.
