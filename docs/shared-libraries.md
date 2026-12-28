# Shared libraries

Code that Mail and Calendar both use lives in
[core](https://github.com/otus-foss/core). Mail uses:

| Library | Version catalog entry |
| --- | --- |
| `com.otusfoss.core:jmap` | `libs.otus.jmap` |
| `com.otusfoss.core:avatar` | `libs.otus.avatar` |
| `com.otusfoss.core:dateformat` | `libs.otus.dateformat` |
| `com.otusfoss.core:designsystem` | `libs.otus.designsystem` |
| `com.otusfoss.core:settings` | `libs.otus.settings` |
| `com.otusfoss.core:accounts` | `libs.otus.accounts` |
| `com.otusfoss.core:jmap-push` | `libs.otus.jmap.push` |
| `com.otusfoss.core:text` | `libs.otus.text` |
| `com.otusfoss.core:jscontact` | `libs.otus.jscontact` |
| `com.otusfoss.core:jmap-contacts` | `libs.otus.jmap.contacts` |
| `com.otusfoss.core:jmap-calendars` | `libs.otus.jmap.calendars` |

## Building against Core

Mail builds core from source: the checkout next to it, `../core`, or the one the
`otus.core.path` Gradle property names, for example in `~/.gradle/gradle.properties` or with
`-Potus.core.path=../core-worktree`. Gradle replaces each `com.otusfoss.core:<module>` with the matching
project of that checkout, and the build also takes Core's convention plugins, its version catalog
as `libs`, its tools, and its detekt configuration from it. Nothing is downloaded from GitHub
Packages and no Core version is pinned. See
[core's consuming guide](https://github.com/otus-foss/core/blob/main/docs/consuming.md).

`gradle/app.versions.toml` holds the versions only Mail uses, SQLDelight, WorkManager, and
UnifiedPush, as the `appLibs` catalog. Every other version comes from Core's catalog.

## Changing shared code

1. Change the library in core on a branch, and make the matching Mail change on a branch
   with the same name.
2. Build Mail against that Core branch locally. CI does the same: it checks out the Core branch
   with this branch's name, else the one named after the pull request's base, else Core's `main`.
   The `pull request` workflow adds the label `needs core` when Core has a branch of the same name.
3. Merge the Core pull request first, then Mail's, so Mail's `main` always builds against
   Core's `main`.

The nightly builds Mail's `main` against Core's `main`, so merge such a pair one after the other,
away from the nightly's 00:00 UTC run.

Core is the central owner of visual elements, reusable components, tokens, and symbols. Add new
ones there, even when Mail is their only consumer. Mail keeps feature screens and the adapters
that map mail data into shared renderers.
