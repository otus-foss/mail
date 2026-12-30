# Architecture

Both Otus repositories use the same conventions. Their package roots are `com.otusfoss.mail` and
`com.otusfoss.calendar`.

```text
androidApp/                         Android lifecycle and entry point
  src/main/kotlin/<package>/
iosApp/                             Swift host and Xcode project
shared/src/
  commonMain/kotlin/<package>/
    app/                            Construction and routing only
    core/                           What several features share
      <slice>/                      Flat contracts, or domain/data/presentation like a feature
    feature/<feature>/
      domain/                       Models, contracts, business behavior
      data/                         Repository implementations, local/remote adapters
      presentation/
        components/                 Feature-specific UI pieces
        screens/                    Complete *Screen.kt views
                                    State holders and UI state live in presentation
  commonMain/composeResources/      Strings and assets as needed
  androidMain/kotlin/<package>/     Android implementations
  iosMain/kotlin/<package>/         iOS implementations and framework entry point
  commonTest/kotlin/<package>/      Tests mirroring production packages
  commonTest/kotlin/<package>/testing/  Fakes and fixtures that tests of several slices share
```

A feature has only the layers it needs. Only create directories when they contain real
functionality.

## Mail's packages

`app/` builds the services and routes pages: `App`, `MailPage` and `MailPageSaver`, `MailPages`,
`MailNavigation`, page requests, `MailServices` and `MailDeviceStores` (construction), the
state bundles `MailStates` holds for the pages (`FolderStates`, `ListStates`, `ContactStates`,
`ComposeStates`, `ReadWiring`), the settings routing, and one input builder per page kind, such
as `ListPage` for the Inbox and every folder page. It holds no feature behavior and does not draw.

`core/` holds what more than one feature needs:

- `core/mail`: RFC 8621 wire objects, keywords, address keys, and `MailFailure`.
- `core/mailbox`: folders, roles, the folder tree, shared folders, and the one `Mailboxes` source.
- `core/messages`: the shared message model in `domain` (messages, scopes, drafts, the action
  model, `EmailWriter`, and in `domain/quotes` the split between what a reply says and what it
  quotes), the writer and change queue in `data`, and in `presentation` the edits every list and
  Read view observe, the action offers and bars, toasts, the Move sheet, the sheet that picks a time
  (`TimeSheet`), and `MailClock`, the time the screens follow. Its `data` also holds what more than
  one background reader of mail needs: the mail created since a state, the request for a body, and
  passing over mail that does not read. `app` moves the clock while Mail is on screen and provides it
  as `LocalMailClock`; screens ask `mailToday()`, `mailHasPassed()`, and `mailZone()`.
- `core/settings`: the settings models, their store, and the labels settings and lists share.
- `core/calendars`: the user's calendars, for invitations and for any other event Mail saves: the
  calendar as pickers name it in `domain`, in `data` whether a login has calendars and which of them
  an event can go to, and in `presentation` the sheet that chooses one.
- `core/settingsfile`: the [settings file](settings-file.md): its format, its limits, and
  `SettingsPart`, one section of it, which the feature that owns the settings implements.
- `core/newsletters`: leaving a mailing list, for the Read view and Subscriptions: its headers,
  the mail and one-click routes, the flow with its Undo toast and web page prompt, and what the
  user left; see [Subscriptions](subscriptions.md).
- `core/codes`: finding the one-time code a message gives, which the Read view and alerts share;
  see [one-time codes](codes.md).
- `core/dates`: the [dates a mail gives](dates.md), such as a booking's: the model and the rules
  for which date counts in `domain`, in `data` the reader of a cached body, the records it keeps,
  and the [events of dates](dates.md#the-calendar), and in `presentation` the state screens read,
  their wording, and the date and event sheets.
  `data` also reads new mail ahead for its dates and asks the server about
  [calendar files](dates.md#calendar-files), by the rule in `core/calendars/data` that the invite card
  shares. `app/DateServices` connects both to saved bodies,
  and `app/Foreground` keeps the reading out of the way of what the user waits for.
- `core/tracking` checks [package tracking](tracking.md) numbers and delivery stages for the inbox
  and Read view. The Read feature extracts structured data from HTML.
- `core/relay`: the client of a blind image relay: its endpoint and credentials, the tunnel
  transport, the health check, and the protected store of an own relay's token.
- `core/remoteimages`: remote images fetched ahead through the relay: finding them in a message,
  the fetcher, the cache, and their state in an open message. See [image relay](image-relay.md).
- `core/reminders`: mail and drafts that come back at a time: the records, the due check and its
  rules, the reply lookup in `data`, the time sheet, and what the user's changes do to them. See
  [reminders](reminders.md).
- `core/cache`, `core/files`, `core/text`: the mail cache, picked, saved, and downloaded files,
  size text, and clipboard text.
- `core/storage`: `StoreSpec` and `DeviceStore`, the typed app-private stores each feature
  declares.
- `core/relay`: the client of the image privacy relay. `domain` has the relay endpoint, its
  authentication, the own relay's token store, and the health check contract; `data` has the
  loopback CONNECT bridge and its tunnels (`RelayTunnels`), the relay's HTTP client, the Privacy
  Pass token pool in `privacypass`, and the blind RSA arithmetic in `crypto`. The TLS connector,
  the bridge's HTTP engine, and the token stores are platform code. See
  [image relay](image-relay.md).
- `core/remoteimages`: the relay route's images. `domain` has the image limits, the prefetch plan
  and its rule, which images a message shows, the cache and fetcher contracts, and `MessageImages`,
  the reader's view of each message's images; `data` has the fetcher that checks every address and
  answer (`RelayImageFetcher`), the sealed disk cache, the JMAP discovery of new mail, the
  background prefetch (`ImagePrefetcher`), and `QueuedMessageImages`, which serves `MessageImages`
  from its queue. `app` builds them in `RemoteImageServices` and the relay in `ImageRelay`.

Features:

- `inbox`: the message list, search, filters, the quick view, and list actions.
- `read`: the Read view, bodies and HTML, headers, unsubscribe, newsletters, invitations, CID
  images, and attachment downloads. The inbox shows it through a `ReadView` the app supplies.
- `compose`: drafts, sending, the outbox, signatures, templates, and inline images.
- `outofoffice`: each account's automatic reply. The folders feature keeps the rules running beside
  it through core's `RulesBesideReply`, and `app` puts its strip in the inbox as a `ListStrip`.
- `subscriptions`: the newsletters in the user's mail; see [Subscriptions](subscriptions.md).
- `mailsettings`: the Mail settings screens and the rows they declare once for the screens and
  settings search.
- `sidebar`: sidebar mailboxes, counts, and the folder tree; destinations are `SidebarPin`s, which
  app maps to pages.
- `folders`: folders, rules, and filing: move targets, cleanup, sorting by rules, Rule for sender,
  and rule-based sender blocks.
- `contacts`, `notifications` (alert data, push status, Apple push), and `updates`.

Features never import each other. When two features need something, it moves to `core`; when a
feature shows another's screen, as the inbox shows the Read view and its preview of a mail, it
takes a slot that `app` fills. The checker applies the layer rules inside a core slice too.

Dependency direction: app wiring may assemble every layer; presentation depends on domain; data
implements domain contracts. Domain depends only on portable contracts and libraries. Core and
design system cannot reach into features. UI hierarchy is elements → components → screens: arrows
mean composition, so screens may use components and elements directly.

Design-system elements/components and feature components are driven by values and callbacks.
ViewModels and navigation are connected at screen entry points. Networking, persistence, and
synchronization do not belong inside UI components.

The provider-independent JMAP client and login storage come from the `com.otusfoss.core:jmap` library in
core. See [JMAP](jmap.md) and [shared libraries](shared-libraries.md). Code shared with
Calendar moves to core when both apps need it; other shared package names do not share code
across Git repositories. Shared account setup and settings screens come from core.
Mail supplies their state, persistence, service requirement, and destinations in
app wiring. Mail-specific inbox, folder, and rule screens stay here.
Mail's `feature/folders` holds folders and the Sieve rules that file into them; see
[Folders and rules](folders.md).

The architecture checker enforces paths, package alignment, UI locations, import/reference
boundaries, and selected forbidden APIs. It is a source-level guard, not a Kotlin type resolver:
transitive behavior, aliases hidden behind third-party APIs, and semantic design quality still
require review. Promote important boundaries to Gradle modules as the system grows.

The Android host currently uses the system placeholder icon. Production launcher artwork is a
separate design task. Application backup is disabled until account-data backup requirements are
defined.

## CPU work

Everything Mail computes off the main thread goes through Core's `CpuScheduler.shared`; see
[scheduling](https://github.com/otus-foss/core/blob/main/docs/scheduling.md). New code picks a priority by
who waits for it:

| Priority | In Mail |
| --- | --- |
| `Immediate` | reading and folding the body of an opened mail |
| `High` | the rows of a list: opening and decoding them, codes, and parcels; server answers the app asks for from the main thread; saving an opened mail and finding its dates |
| `Normal` | nothing yet, since each sync of Mail ends in a list on screen |
| `Low` | [reading ahead](dates.md#reading-ahead), fetching bodies and images ahead, and the dates of that mail |
| `Low`, as a model | the [date model](date-model.md) |

Background work keeps to one task at a time while a message list scrolls, with the battery saver on, and
when the device is hot. Decoding avatars and drawing the pages of a file do not go through it yet.

## Device storage

Mail keeps each login's mailboxes, emails, threads, bodies, and sync states in an SQLite database
behind `core/cache/MailCache`, and downloaded attachments as files behind `core/files/DownloadFolder`,
which `FileDownloadFolder` keeps in a folder each platform names. See [storage](storage.md) for what they hold, where the files
live, and how long they keep them. Each other app-private store is a `StoreSpec` in
`core/storage`, declared once beside the feature that owns it: its name on the device and the text
form of its keys and values. A `DeviceStore` reads and writes its values typed.
`MailDeviceStores.named` opens every spec, and removing an account drops what each store keeps for
it.

## Network destinations

Every host the app may contact, when it does, what it sends, and which setting turns it off is
listed in [network destinations](network.md). Update it with any change that adds a network
client, a host, or a new trigger for an existing one.

## Avatar service

The portable account-scoped avatar resolver comes from the `com.otusfoss.core:avatar` library. App wiring
supplies sources; presentation resolves photos before passing bitmap or initial values to
design-system elements. Mail resolves senders progressively after inbox loading. See
[avatars](avatars.md) for Mail's wiring.

## Shared libraries

The design system (`com.otusfoss.core.designsystem`), date formatting (`com.otusfoss.core.dateformat`), avatars
(`com.otusfoss.core.avatar`), JMAP client (`com.otusfoss.core.jmap`), settings (`com.otusfoss.core.settings`), and accounts
(`com.otusfoss.core.accounts`) come from core; see
[shared libraries](shared-libraries.md). All visual tokens, including `InboxTokens`, and symbol resources live in Core.
A new element or reusable component belongs in Core even when Mail is its only current consumer.
Mail feature adapters supply domain-derived labels, values, and callbacks to shared renderers.
The checker rejects local production design-system code and drawable resources.

Core groups rendering beneath `com.otusfoss.core.designsystem.shared.<group>` and
`com.otusfoss.core.designsystem.mail.<feature>`, each with `elements` and `components` where needed.
For example, contact rows come from `shared.contacts.components` and message HTML from
`mail.read.elements`. Theme declarations use `theme.colors`, `theme.motion`, `theme.brand`,
`theme.typography`, and `theme.tokens.<family>`. `theme.OtusTheme` and `resources.Res` retain
their packages. These groups contain UI; the feature layers above keep their responsibilities.
See [Core's migration guide](https://github.com/otus-foss/core/blob/main/docs/ui-package-migration.md).

## Apple notification delivery

`feature/notifications/data/ApplePushRuntime` connects the Swift lifecycle to `ApplePushSession`,
which reaches Mail's services through `PushServices` and uses the shared JMAP subscription library and Mail's bridge client. Swift owns APNs registration, the shared
push Keychain group, and CryptoKit. The notification extension links only `PushSupport`, not the
Compose framework, and receives no mail credentials. The iOS app and background refresh use the
same `MailServices` instance.

`push_bridge/` is the deployable APNs provider for Mail. It accepts encrypted Web Push, stores
short-lived ciphertext in SQLite and sends APNs alerts. It is a separate process with Apple
signing credentials; neither the app nor shared libraries hold those credentials. See
[Apple push](apple-push.md) for the protocol, setup, limits and validation.
