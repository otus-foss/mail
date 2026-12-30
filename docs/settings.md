# Settings

Implemented through the shared `settings` and `accounts` libraries from core, with
Mail-specific destination entries in `app/MailSettings.kt`. Settings is a sidebar destination
with subpages.

## Pages

Each top-level page has one subject, named by what the user wants to change rather than by where
the code lives. Settings home lists **Email accounts**, **Notifications**, **Appearance**, **Mail
behavior**, **Privacy & security**, and **Folders & rules**, each a `SettingPageRow` with an icon,
a summary, and a chevron. A wider gap sets **Changelog**, **Contributors**, and **License** apart below
them. Settings pages follow Notion's layout: title and description on the left, the control on the right,
and large section titles. Search covers every page; see [Search](#search).

- **Email accounts** (`com.otusfoss.core.accounts`) lists connected accounts as flat rows with a Remove
  button, under large section titles, and connects new ones with a JMAP server, username, and
  password or app password. It supports compatible JMAP mail servers with HTTP Basic
  authentication, such as Stalwart; no provider-specific behavior exists.
- **Notifications** chooses Google Play services or a UnifiedPush app for instant delivery. Under
  **Previews**, **All mail** shows what alerts show in a `ValueButton` and opens a `ChoiceSheet`,
  and **Accounts and addresses** sets it per account and address. Under **Buttons**, **Alert buttons**
  shows how many alert buttons are chosen and opens an `OrderedChoiceSheet` that picks up to three
  and their order (Android only, since iOS alerts show no message). **Not instant** lists only
  accounts whose push failed; see [notifications](notifications.md#buttons).
- **Appearance** (`AppearanceSettingsScreen` from `com.otusfoss.core.settings`) holds only how Otus looks,
  in one **Look** section: **Theme** (its page), **App icon**, **Mail list** (its page),
  **Date format**, and **Animations**. Nothing on it changes what Mail does.
  - **Theme** shows a phone with the inbox under the control panel, in the current colors or the
    set the hue picker is trying, then offers the **Otus**, **Ink**, **Light**, and **Black**
    themes as cards, then **System** on Android 12 and newer. System uses the device's Material
    You colors and follows its light or dark mode; it hides Colors. **Reset to Otus** restores the
    default theme and accent. Every choice applies to the whole app at once and is saved through
    `themeChoice()`. Below the preview, a warning names custom colors that are hard to read, and
    **Colors from one hue** generates a custom theme from a hue; see
    [the color theme](design.md#colors-from-one-hue).
  - **Mail list** previews a row, then sets **Size** (Comfortable by default, or Compact), **Show
    sender**, **Order**, **Preview**, and **Folder icons** under **Rows**, and the date **Style**
    and **Show this year** under **Dates**. **Relative** and **Full date** name the month, as
    "Oct 8", and each has a numeric form in the date format. Relative without this year's year is
    the default. Order and Preview only apply while the sender shows, so they wait, disabled, below
    Show sender.
  - **Date format** shows the pattern in a `ValueButton`, with an example date below the title,
    and **Animations** chooses Instant, Slow, Regular, or Fast; both open a `ChoiceSheet`.
- **Mail behavior** (`MailBehaviorScreen`) holds how Mail acts, in the order the user meets it:
  - **Inbox**: **Inbox shows** opens a sheet with Archive, Your folders, Spam, and Trash switches
    (see [Inbox contents](inbox.md#inbox-contents)); **Pills** opens `InboxPillsSheet`, where the
    user can add, remove and reorder filters, saved views and folders; the **Read later** switch
    gives each account a Read later folder (see [Read later](folders.md#read-later)).
  - **Panels**: **Start page** opens a `ChoiceSheet` of the page Mail opens on: **Inbox** (the
    default, alone at the top), then every mailbox the sidebar can pin, such as Read later,
    Convos, **Contacts**, Upcoming while Find dates in mail is on, a combined system folder like Sent,
    a saved view, or one of the user's folders shared across accounts. **Sidebar** and **Filter panel**
    open their pages. The sidebar is a way
    around Mail, not a look, so it lives here rather than on Appearance.
  - **Actions**: **Swipe right** and **Swipe left** open a `ChoiceSheet` of message actions, whose
    **Move to folder…**, **Label as folder…**, and **Chain of actions…** rows each open a second
    sheet, and **Action bar** opens its page.
  - **Reading**: **Mark as read when opened**, **Show quoted text**, **Show outdated details**,
    **Highlight key phrases**,
    **Highlight amount** while highlighting is on, **Download mail ahead**,
    which opens a `ChoiceSheet` and also decides whether mail is
    [read ahead for its dates](dates.md#reading-ahead) with its
    [calendar files](dates.md#calendar-files), the **Find dates in mail** switch (see
    [dates](dates.md)), the **Find more dates** switch, which downloads the [date
    model](date-model.md#the-switch-and-the-file), says how far it is, and waits while Find dates in
    mail is off, **Default calendar**, and **Storage**, which opens its page.
  - **Default calendar** picks where the events of invitations and dates in mail go. It reuses the
    event sheet's calendar picker and sets the account's default on the server
    (`onSuccessSetIsDefault`), which Otus Calendar reads too; Mail keeps no setting of its own. The
    row shows the server's default, or the first calendar while there is none, and only for an
    account with a calendar the user can add events to. With several accounts it is a section of its
    own with one row per account. A pick shows at once; when the server does not take it, the old
    calendar returns and a toast offers **Retry**. Events already saved stay where they are.
  - **Writing**: **Undo send** opens a `ChoiceSheet`. **Signatures** opens its page, which has
    **Add to replies** and one signature for each address the user sends from. **Templates** says
    how many are saved and opens their page (see [Templates](compose.md#templates)). **Out of
    office** opens the accounts' [automatic replies](out-of-office.md). It shows only when an
    account's server can send one, and says who is away and until when.
- **Storage** (`StorageScreen`), under Mail behavior, says that all mail stays on the server, then
  has a **Keep mail for** row for each account: 30 days, 90 days, 1 year, or everything, in a
  `ChoiceSheet`. Under each row is what the account's mail and attachments take on the device. With
  one account the row is called **Keep mail for**; with several, that is the heading and the rows
  carry the accounts' names. See [storage](storage.md#retention-and-removal).
- **Sidebar** (`SidebarSettingsScreen`), under Mail behavior, arranges the sidebar for every
  account: drag a section's handle to move it, or switch it off to hide it. **Mailboxes and
  folders** opens the Pinned page; it waits, disabled, while the Pinned section is off, since
  nothing would show the pins. **Counts** and **Folder colors** follow. See
  [Mail destinations](sidebar.md#mail-destinations).
- **Pinned** (`PinnedSettingsScreen`) starts with **Show as**, Grid or Rows, and shows only the
  editor for that style. Grid edits like Control Center: hold a tile to move it, drag its corner
  to resize it, or tap its minus to unpin it. Rows have no sizes, so each pin is a row with a drag
  handle and a remove button. Below, each group of the other mailboxes, saved views, and folders
  lists what can be pinned.
- **Filter panel** (`FilterPanelSettingsScreen`), under Mail behavior, picks the panel's
  **Sections** and their order, its **Quick filters**, and under **Pull down** the modules of its
  **Quick view**, each in an ordered sheet. Quick filters waits, disabled, until the panel shows
  its Quick filters section.
- **Action bar** (`ActionBarSettingsScreen`), under Mail behavior, starts with a **Layout** row
  whose `ChoiceSheet` picks **Per screen** or **Same everywhere**.
  **Per screen** shows a card for **Message list**, **Selected messages**, **Open message**, and
  **Writing**; **Same everywhere** shows one **Every screen** card. Each card previews the saved
  bar and opens its editor. See [action bar](action-bar.md).
- **Privacy & security** (`PrivacyScreen`) decides what mail and avatars load from other servers
  and how the device protects Mail. [Network destinations](network.md) lists every host the app
  may contact and which of these choices turns each off.
  - Under **Load remote images**, **Load images** opens a `ChoiceSheet`: **In your contacts**
    (the default: contacts, people the user wrote to, and allowed senders, each only when the
    user's server confirmed the sender with a DMARC pass), **Always**, or
    **Never**. The section's info button says that images inside the mail itself always show, that
    In your contacts needs the sender confirmed by the user's mail server, and that mail in Spam
    never loads remote images. **Allowed senders** names how many there are and
    opens their page (`AllowedSendersScreen`); while Load images is not In your contacts, its
    summary says the list only counts with that choice. The page stays open so senders can still
    be removed. **Load images through** names how those images travel and opens its sheet; see
    [Load images through](#load-images-through).
  - Under **Photos you attach**, **Photo details** opens a `ChoiceSheet`: **Ask each time** (the
    default), **Always remove details**, or **Keep details**; see [attachments](compose.md).
  - Under **Avatars**, the **Website icons** switch, off by default, lets avatars load website
    icons and photos that contact cards link to. **Icons from** waits, disabled, while it is off;
    it opens one sheet with **Sender websites**, **DuckDuckGo**, and **Bulwark** as radio rows and
    Bulwark's address field under them. Done saves both, and stays off while the address is not a
    public HTTPS one, which is why this is the one settings choice saved on Done. See
    [website icons](avatars.md#website-icons).
  - On Android, **This device** adds **Screen security**, off by default, which sets
    `FLAG_SECURE`, and **Incognito keyboard**, on by default, which adds
    `IME_FLAG_NO_PERSONALIZED_LEARNING` to every text field through `IncognitoKeyboard`.
    `DevicePrivacy` names the protections a platform offers; iOS offers neither yet. The keyboard
    setting moved to a new key when this default returned; from the keys before it, only Never
    carries over.
  - Where the platform can open and save files, today Android, **This device** ends with **Export
    settings** and **Import settings**, two rows that act on tap (`ActionRowSpec`). Export opens the
    system's save dialog; its row says that the file can contain addresses and folder names. Import
    picks a file and opens a sheet that names what the file holds, shows which account here gets
    each account's settings, and offers **Merge** or **Replace**. Nothing changes before **Import**.
    See [settings file](settings-file.md).
- **Folders & rules** lists every account's folders, or one account's through the account picker,
  as trees. Dragging a folder's handle moves it, holding a folder opens quick actions (Rename,
  Move into, Color, Delete), and a plus button creates a folder. Tapping a folder opens its page:
  a summary line, then **Name**, **Move into**, **Color** (kept on this device), **Rules**, and
  **Delete folder**. See [Folders and rules](folders.md#the-folder-page).

## Kinds of setting

Every setting is one of a few kinds, so each kind reads and behaves the same on every page.

- **Switch**: `SettingToggleRow`. The whole row toggles, and the change saves at once.
- **Choice**: a `SettingRow` that shows the current value in a `ValueButton` and opens a
  `ChoiceSheet`. Choosing applies at once and moves the check; Done, the scrim, Back, or a swipe
  down closes it, and the default sits alone at the top. A choice is never a list of radio rows on
  the page itself. Only **Icons from** uses `ChoiceSheet(saveOnDone)`, which saves on Done, because its
  Bulwark choice needs an address that has to be valid first.
- **Ordered list**: a `SettingRow` that shows how many are chosen, such as "4 shown", and opens
  Core's `OrderedChoiceSheet`, a `ListSheet` where chosen items are dragged by their handles or
  tapped out and others are added; Done saves. Pills, the filter panel's Sections and Quick
  filters, both Quick views, and the alert buttons use it. A list with a limit, such as the three
  alert buttons, says "Take one out to add another." once it is full.
- **Page**: `SettingPageRow`, which ends in a chevron and names the page's value or contents
  under the title. A page holds a setting that needs room of its own, such as the theme cards,
  action bar previews, or the pinned tile editor.
- **Action**: a row without a control that does one thing on tap, such as Export settings.
- **Arranged in place**: the only settings edited on the page itself, because what they arrange
  is the page's content: the sidebar's sections (switches with drag handles) and the Pinned
  editors.

A setting that only applies while another one is set stays where it is inside Core's
`DependentSettings`: dimmed, ignoring taps, with a description that says what it waits on, such
as "Turn on Show sender to change this". It is not hidden, so the page keeps its shape and search
still finds it. The same reason is passed to the index through `unavailable(reason) { ... }`, so
search results say it too. Settings that do this today: Order and Preview (wait on Show sender),
Quick filters (wait on the panel's Quick filters section), Mailboxes and folders (wait on the
Pinned section), and Icons from (waits on Website icons).

## Load images through

The row sits under **Load remote images** and decides how the images that Load images allows
travel; see [image relay](image-relay.md). Its `ChoiceSheet` offers **Directly** (the default,
alone at the top: senders can see the IP address and when mail is opened), **Otus relay** (hides the
IP address from senders), and **My own relay (Selfhosted)** (a home relay can reveal the home IP).
The footnote says relays download images in the background for new mail only.

The help button at the header's start, where a page of the sheet has its back arrow, opens **How
relays work** as such a page. It recommends the Otus relay and says what senders see, what the Otus
relay can and cannot see, and why a relay of one's own belongs in a data center. The section's info
button on the page adds what else to expect, such as that a device that is asleep or offline may not
have the images ready.

Directly and Otus relay apply at once. **My own relay (Selfhosted)** opens a second sheet
(`OwnRelaySheet`, a `SheetFrame`) over the first, and nothing is saved before its Done:

- **Relay address** takes an `https://` origin, or a bare host, with an optional port.
  `parseRelayUrl` refuses `http://`, a user name, a path, a query, and a fragment rather than
  dropping them, keeps a name in another script in its `xn--` form, and takes a host that ends in
  a number only as a dotted IPv4 address. Done stays off while the address names no relay.
- **Access token** is optional and masked like a password, with the field's Show button. A saved
  token is never put back into the field: the field reads "Saved. Type to replace.", typing
  replaces it, **Remove saved token** forgets it on Done, and an untouched field keeps it. A token
  belongs to the relay it was saved for, so changing the address forgets it unless a new one is
  typed; one relay's token is never sent to another.
- **Test connection** sends one `GET /healthz` to the typed address over a connection of its own
  (`RelayHttpHealth` on the transport's `RelayHttp`): no token, cookies, cache, or redirects, and
  at most five seconds. The line under the address then says whether a relay answered (`200` with
  the body `ok`), another server answered, or no relay did. Typing in the address clears the
  result.

The row then names the relay by its host. The route is saved with the other Mail behavior settings
under `image_route`, as `direct`, `otus`, or `own:` before the origin. Only a missing value and
`direct` read as Directly. Any other value, or an own relay whose address names no relay, reads as
an own relay that needs an address: the row says so, and no images load until the user names one,
so a damaged setting never makes messages load images straight from senders.

The token is a credential and never goes into those settings, a log, or saved screen state.
`RelayTokenStore` keeps it the way the platform keeps login passwords, tied to its relay's origin:
on Android sealed with AES-256-GCM by a key that never leaves the Android Keystore, with the origin
as associated data, in preferences of its own (`AndroidRelayTokenStore`); on iOS as a Keychain
item under the service `com.otusfoss.mail.relay-token` with the origin as its account, on this
device only and readable after the first unlock (`IosRelayTokenStore`). Picking Directly or Otus
relay forgets it, and so does the next start if no route uses it. The store is read and written
off the main thread. If the device refuses to store or forget a token, the route stays as it was
and the form comes back with its address and says so under the token field, where screen readers
announce it.

After a relay is picked in place of Directly while Load images is not Always, a dialog offers to
show the images Load images holds back: **Show images from people outside your contacts?** with In
your contacts, and **Show images from everyone?** with Never. It says that automatic downloads through
a relay don't reveal when mail is read, and that senders can still tell the address is active. **Show
images** switches Load images to Always; **Keep hidden** keeps the rule. Switching between relays, or
changing a relay's address, does not ask again.

`ImageRouteState` and `OwnRelayForm` in `feature/mailsettings/presentation` hold this behavior, so
the sheets only draw it. The open form, its address, and the offer survive a recreated screen,
such as a rotation; a typed token does not and is typed again. The first run does not show the
row, and no preset changes the route.

## Start page

The choice is saved as its `SidebarPin` under `start_page` with the other Mail behavior settings,
and is read once per launch, so a change applies the next time Mail starts. `launchPage` opens the
chosen page at once, before the folders load. Once the first folder load of the launch finishes,
`startPage` looks the choice up among `pinnableMailboxes`. When no account has it any more, such as
a renamed or deleted folder or Read later while it is off, Mail opens the Inbox instead, as
`MailPage.Shared` already does for a folder that goes away. The choice stays saved, so it applies
again once the folder exists, and the row reads Inbox meanwhile. Upcoming as the start page does
the same while Find dates in mail is off (`MailBehavior.startChoice`). If an account failed to load, the
page stays, since that account may still hold the folder. Leaving the start page before the folders
load also cancels the fallback. `StartPageTest` covers the resolution and fallback, and
`StartPageStorageTest` the saved value.

## Search

The settings home searches `mailSettingsIndex` in `app/MailSettings.kt`. Each Mail page declares
its rows once in `feature/mailsettings/presentation/components`, as Core's `SettingsSectionSpec`
values built from the current state: `mailListSettings`, `mailBehaviorSettings`,
`sidebarSettings`, `pinnedSettings`, `filterPanelSettings`, `actionBarSettings`,
`storageSettings`, and `privacySettings`, with `mailListRow` for Appearance and `alertButtonsRow` for Notifications. The
screen shows that list with `SettingSections`, and the index walks the same list with `sections`,
so titles, values, options, icons, and disabled reasons cannot drift apart. Previews, the Pinned
editors, the action bar cards, and the Sidebar's reorderable sections stay in the screens around
the list. The Signatures page belongs to the compose feature, so its Add to replies switch is
repeated in `writingRows` for search. The Out of office page belongs to the `outofoffice` feature
and `app` hands its row in through `BehaviorPages`. The top-level pages and the Notifications page's other
rows are listed by hand in `app/MailSettings.kt`.

A search finds a page, setting, option, or keyword, such as "Dark mode" for Theme, "drawer" for
Sidebar, "proxy" for Load images through, or "screenshots" for Screen security, and a query of several words finds a setting that
holds each word somewhere, such as "swipe archive". Results are one list, best first, and each names the pages and
the section that lead to it, such as "Privacy & security › Load remote images". Opening a result opens its page with the row
flashed, and Back returns to the results. `MailSettingsIndexTest` checks where moved settings
live.

## Changelog

**Changelog** (`ChangelogScreen` from `com.otusfoss.core.settings`) lists every change in the installed build, one day
after another, back to October 2026. It reads `composeResources/files/changelog.txt`, so it works offline. Refresh the
file from Mail's root, beside a Core checkout, before a release:

```sh
GH_TOKEN=$(gh auth token) python3 ../core/tools/app_changelog.py
```

Nightly builds do this themselves. Core's
[shared features](https://github.com/otus-foss/core/blob/main/docs/shared-features.md#changelog) says which changes the
file lists.

## Contributors

**Contributors** (`ContributorsScreen` from `com.otusfoss.core.settings`) shows everyone who contributed to Otus on
GitHub, as faces around the one with the most contributions. A tap opens a sheet with the way to their profile. The page
asks GitHub only when it opens; see [network destinations](network.md#contributors).

## License

**License** (`LicenseScreen` from `com.otusfoss.core.settings`) shows the GNU GPL and the additional permission for app
stores in full. **Source code** opens Mail's repository in the browser. **Other software** lists what others made that
is in the installed build, and each row opens that software's license. The three pages work offline.

The list is `composeResources/files/other_software.json` in `androidMain` and `iosMain`. After a dependency changes, run
`./gradlew updateOtherSoftware` and commit both files; `qualityCheck` fails until then. What only Mail contains is in
`config/software.toml`. Core's
[shared features](https://github.com/otus-foss/core/blob/main/docs/shared-features.md#other-software) describes the
format and what the check covers.

## Reusable pieces

- `PageScaffold` (component): context-panel header with a leading chevron and a scrolling body.
- `Subpage` (component): a `PageScaffold` whose chevron and the system back gesture call `onBack`.
- `PageSection` (component): a captioned group of rows.
- `ChoiceSheet` (component): single-choice bottom sheet for settings; choosing applies at once.
  The default option, "Use device format" or a swipe's own default marked "Default", is listed
  first in a group of its own.
- `DialogFrame` (component): the shared popup frame with a title.
- `SheetFrame` (component): the shared bottom sheet with a title, Done, and dismissal gestures.
- `ConfirmDialog` (component): asks before a destructive change, with Cancel and the
  confirming action. Removing an account and deleting a folder use it.
- `ActionDialog` and `InputDialog` (components): a confirmation or menu of `DialogAction`s, and a
  popup with one validated text field.
- `InputField` and `InputKind` (elements).

App wiring owns the page (`app/MailPage`): subpages name their parent and belong to the Settings
sidebar entry. Each page keeps its saved state while another is shown. The password is held in
memory only and is not written to saved instance state.

## JMAP server address

`parseJmapServer` resolves the typed server. A bare host uses the discovery path
`https://<host>/.well-known/jmap` (RFC 8620, section 2.2); a full `https://` URL with a path is used
as the session URL. Plain `http://` is refused because JMAP requires TLS. The field shows no text
under it: a check or a circled exclamation mark at its end says whether a JMAP server answered, and
a failed sign-in says why. The password field ends with a Show button.

Connect verifies the server and credentials, then saves the account; see [JMAP](jmap.md). If the
server hands sign-in to another host, the page names that host and continues only after the user
trusts it.
"Connect an account" opens the shared `SheetFrame` with the server, username, password, and
connection status. The form scrolls above the keyboard. Success closes the sheet. Dismissing it
discards the draft and cancels pending connection work, including credentials awaiting host consent.
Connected accounts show the sign-in address, server, and any distinct sending addresses the server
reports through `Identity/get`. Discovery requires submission support on the selected mail account;
receiving aliases without an identity cannot be listed. Address discovery errors keep the saved
account visible. The address list refreshes when accounts reload and is not persisted.
Each account has a Remove button, which asks in a `ConfirmDialog` before
the device forgets the account and its saved password; Cancel keeps it.
Local storage failures keep the page open with an error and a reload action. A failed removal can
be retried using the same account row. Inbox refresh preserves existing messages if account
metadata cannot be read.

## Checks

The account library's `JmapServerAddressTest` covers address resolution and that drafts never print passwords.
`ImageRouteStateTest` covers choosing a route and the Always offer; `OwnRelayFormTest` the own
relay's form, its token, and Test connection; `RelayAddressTest` the address rules;
`RelayHttpHealthTest` the health check; `ImageRouteStorageTest` the saved value;
`AndroidRelayTokenStoreTest` the sealed token; and `ImageRouteSettingsTest` the sheets.
`SettingsPagesTest` covers the popup, dismissal, subpage back navigation, server hints, and password
semantics. `AccountConnectionTest` covers connecting, listing, and the filled inbox. Settings pages were checked on a Pixel 9a; iOS runtime
validation requires macOS/Xcode.
