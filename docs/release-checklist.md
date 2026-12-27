# v1 release checklist

The checks a v1 release has to pass, from [issue #21](https://github.com/otus-foss/mail/issues/21).
The state column says what had run on 2026-12-22. Update it in the change that runs or adds a
check.

- **Passes** ran and passed.
- **Partial** covers part of the check. The line says which part.
- **Fails** ran and did not pass.
- **Not run** exists and has not run.
- **Missing** has nothing to run yet.

## Build and static checks

| Check | How to run | State on 2026-12-22 |
| --- | --- | --- |
| Mail formatters, linters, source boundaries and file limits | `./gradlew checkTooling` | Passes in CI on `main` (8294202e). |
| Mail Android lint and debug build | `./gradlew checkAndroidBuild` | Passes in CI on `main` (8294202e). |
| Mail host and UI tests | `./gradlew checkTests` | Passes in CI on `main` (8294202e). Live server tests are skipped there. |
| Core's own checks | `./gradlew checkAll` in Core | Passes in CI on `main` (d500efba). |
| Calendar's own checks | `./gradlew checkAll` in Calendar | The last `quality` run on `main`, 2026-11-07, failed. |
| Release build of Mail | `./gradlew :androidApp:assembleNightly` | Passes in CI on `main`. The stable `release` variant is not built anywhere. |
| Mail builds from a clean clone beside Core | The `quality` workflow | Passes. Mail needs a Core checkout by design. |
| Calendar builds from a clean clone beside Core | `./gradlew :androidApp:assembleDebug` | Not run for this list. |
| iOS shared code compiles | `./gradlew :shared:compileKotlinIosSimulatorArm64 :shared:compileKotlinIosArm64` | Not run for this list, and no CI job runs it. |
| iOS app builds and runs on a Mac | The `ios` job of `quality` | Not run. The job is off unless the repository variable `IOS_CI` is `on`. |
| Required GitHub checks | Branch rules on `main` | Missing. Mail's `main` has no protection or ruleset. |

## Live servers

| Check | How to run | State on 2026-12-22 |
| --- | --- | --- |
| Mail, submission and delivery | [Live server tests](live-servers.md) | Fails. Passes on Stalwart. James refuses delayed send, and Mail cannot send from Cyrus. |
| Sieve rules on delivery | `python3 tools/live_servers/run.py stalwart cyrus --stalwart ~/stalwart/stalwart` | Partial. Passes on Stalwart. On Cyrus the first save on a new account fails and delivery is not reached. |
| Contacts | `python3 tools/live_servers/run.py stalwart cyrus --stalwart ~/stalwart/stalwart` | Passes on both. |
| A read-only shared mailbox | `python3 tools/live_servers/run.py stalwart cyrus --stalwart ~/stalwart/stalwart` | Passes on both. |
| A server without contacts, Sieve or submission | `python3 tools/live_servers/run.py stalwart james --stalwart ~/stalwart/stalwart` | Fails. Passes on James. On Stalwart the contacts page offers an import to an account without contacts. |
| Changes made by a second client | `python3 tools/live_servers/run.py stalwart cyrus --stalwart ~/stalwart/stalwart` | Partial. Mail changes and stale rule writes pass. Contacts and two devices running Mail are not covered. |
| OAuth sign-in | | Missing. No live server test signs in with a provider. |
| Calendar scheduling and recurring changes | | Missing. Calendar has no JMAP code. |
| A hosted provider such as Fastmail | | Not run. |

## Invitations and pairing

| Check | How to run | State on 2026-12-22 |
| --- | --- | --- |
| Booking email, pending preview, source link and manual reply | `./gradlew checkTests` | Partial. Mail reads and answers invitations against a fake server only. |
| Automatic acceptance, update, cancellation and duplicate delivery | | Missing. |
| Both apps, either one absent, separate providers, missing capabilities | | Missing. Calendar is a welcome screen. |
| Uninstalling or disconnecting one app leaves the other | | Missing. |

## Devices, data and accessibility

| Check | How to run | State on 2026-12-22 |
| --- | --- | --- |
| Fixtures with 100,000 messages, 10,000 events and several accounts | | Missing. |
| Speed of a release build on a phone, with device and data sizes recorded | | Missing. CI compares the APK size only. |
| Slow networks | | Missing. |
| Offline first launch after a sync | `./gradlew checkTests` | Partial. Host tests of the cache and queues, no run on a phone. |
| Process death | | Partial. A few screen tests recreate the activity. Nothing kills the process. |
| Full storage | `./gradlew checkTests` | Partial. Tests throw a storage error from a fake cache. |
| Screen reader labels | `./gradlew :androidApp:testDebugUnitTest` | Partial. Screen tests find controls by their labels. No pass with TalkBack. |
| Text scaling | `./gradlew :androidApp:testDebugUnitTest` | Partial. A few screens are rendered at a larger font scale. |
| Right-to-left layout | | Missing. The manifest declares support and no test renders it. |
| Keyboard | | Missing. No test sends key events. |
| Back behavior | `./gradlew :androidApp:testDebugUnitTest` | Partial. Some screens test Back. |
| Reduced motion | `./gradlew checkAll` in Core | Partial. Core's components test it. No Mail screen test does. |

## Release

| Check | How to run | State on 2026-12-22 |
| --- | --- | --- |
| Artifacts | [Nightly builds](nightly.md) | Partial. A signed nightly APK is published as a prerelease. No stable APK, store build or iOS build. |
| Signing ownership | | Partial. The nightly key is described in [nightly](nightly.md). No stable key and no named owner. |
| Distribution channels | | Missing. Only GitHub prereleases are decided. |
| The changelog in the app is current | [Changelog](settings.md#changelog) | Not run for this list. Nightlies write their own. |
| Licenses of bundled software, assets and data | `./gradlew otherSoftwareCheck` | Partial. It compares the app's [list](settings.md#license) with the libraries Gradle resolves for the Android release and the iOS framework, and with the licenses their POMs name. It does not see fonts, data, or code copied into a library or into Otus, which `config/software.toml` lists by hand. One library's license is unclear and off the list. Nobody has opened the release APK to compare. |
| Each feature issue links its behavior checks and evidence | | Missing. |
| The release report separates host, live server and device results | This list and Core's [server compatibility](https://github.com/otus-foss/core/blob/main/docs/suite/server-compatibility.md) | Partial. No device results. |
