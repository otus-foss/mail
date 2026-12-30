# Inbox and search

Inbox is Mail's default start page. A device without an account opens on the
[first run](onboarding.md) instead. Without connected accounts the Inbox is empty; no sample messages
are shipped. Shared account setup verifies JMAP discovery and authentication. The device keeps
each login's mailboxes, listed emails, threads, and opened bodies in its mail cache. A list opened
with nothing shown yet shows the device's copy at once, keeps its loading state, and then shows
the server's answer. A copy read after the server answered is dropped. Each mailbox loads 50
conversations first, and scrolling within 10 rows of the end loads the next 50 of each mailbox that
has more, with the pull-to-refresh spinner under the last row while it loads. A refresh keeps every
page already loaded. An opened message's body comes from the device when it has one, so it opens
again at once and offline. Reading the body and splitting off its quote run off the main thread,
in time that grows only with the body's length, so markup made to stall a parser cannot freeze
the app.

The codes and parcels that rows name are read off the main thread too, before a list shows
(`MailSource.prepared`). `RowFindings` keeps them for the rows of every page, in memory only, so grouping
and drawing rows only look them up. A row it does not know, or whose text or folder changed, is read
when it is asked for.

## Implemented

- The existing `ContextPanel` uses detached quick filters in Inbox and overlapping filter pills in
  search. The user chooses the quick filters; see [inbox pills](#inbox-pills).
- Search focuses the input, updates results as text changes, supports clearing, and dismisses the
  keyboard on IME Search. The header back control and completed system back return to Inbox and
  reset search criteria.
- Portable domain matching requires every whitespace-separated query term to match somewhere in
  subject, sender name/address, or plain-text body, without case sensitivity. Punctuation is literal.
- Unread, attachment, flagged, multiple senders, inclusive date ranges, account-specific mailboxes, and
  multiple accounts combine with the query. Inbox is the default scope. Custom selection sheets
  have independent picker search and draft/Clear/Done behavior. See [selection sheets](selection-sheets.md).
- Results sort newest first using ISO dates and 24-hour times normalized by the JMAP data
  adapter, which also supplies mailbox/account identifiers. The server
  searches the rest of the mail; see [how a search finds mail](#how-a-search-finds-mail).
- Empty inbox and no-result states are distinct. Clearing search and filters restores the default
  Inbox scope. Tapping a row opens the message as a read-only page over the list; see
  [open message and selection](#open-message-and-selection).
- Search mode, query, and filters use saveable screen state.
- Pulling the message area down past a fixed 80 dp threshold reloads the inbox, in both Inbox and
  search modes. The design-system `PullToRefresh` component uses Compose Material's pull gesture
  with the `RefreshIndicator` element: a pill-styled `bgDark` circle with a `strokeBgDark` outline
  that slides down with the pull, with a `text1` arc that grows and turns with the distance and
  spins while the feed loads. While rows are shown, a load behind them, such as the sync at launch,
  shows no spinner unless the user pulled for it; an empty list shows it for every load. A
  confirming haptic plays when a pull triggers the reload. Short
  pulls spring back without loading. The element draws its own arc because Material's indicator
  is an elevated surface, which the dark theme lightens and shades.

## Boundaries

`core/messages/domain` owns message values shared with other features; `feature/inbox/domain` owns
search, filters, and matching. `presentation` owns screen input state.
Feature components receive values/callbacks; they reuse the design-system panel, pills, input,
icons, and avatar from Core. App wiring connects `InboxFeedState` to the domain's `MailSource`
contract and the `JmapMailSource` data implementation, then supplies messages to `InboxScreen`.
On the Inbox page it also passes a `MailboxSearch` in `InboxContext`, with saved account metadata,
folder names, and the feed's `show` to search the mailboxes a search picks.

## Design reference and adaptations

Inspected Figma `meta` nodes: `23:488` (inbox frame), `10:58` (message row), and the previously
inspected `19:386` / `19:322` panel variants. The frame does not contain a populated message list;
the separate row reference defines that layout. The empty-state copy/layout is new.

The icons are the shared design system's symbols. The Figma row's black avatar and
`#2A5E96` label border are outside the approved palette: generated avatars use named dark background
tokens with `text1` initials, and metadata uses
named text tokens rather than introducing that border color. Text is allowed sufficient height at
large font scales instead of reproducing Figma's clipped 48 px row. Root Inbox now reserves a
left chevron for the planned sidebar navigation. The list and selected rows now get an action bar,
whose **New mail** button stands in for the prototype's compose button. The deletion toast is
deferred with its product behavior.

## Validation

`./gradlew checkAll` includes common domain tests via `:shared:testAndroidHostTest`, Android local
UI tests, lint, and debug assembly. UI tests supply fixtures only in test code, exercise actual
matching/filter callbacks, and produce screenshots under `androidApp/build/reports/inbox/`.
The existing panel playground remains available as a test fixture screen, not the app entry point.
Physical Android device and iOS runtime testing remain separate platform checks.

## Inbox header actions

The control panel runs edge to edge behind the status bar. Its header row holds the chevron, which
opens the sidebar, a "Search Inbox" pill named after the shown mailbox, and the account stack:
the avatars of the accounts or address the page shows, which opens the account switcher inside
the panel. The pills sit across the panel's bottom edge, with the filter button at their end.

Scrolling the list collapses the panel over 60 dp, read through a nested scroll connection: the
pills fade, the search pill tightens, the stack folds into one avatar with a "+N" badge, and a
filter button grows into the search pill, with a dot while a filter is on. A release halfway
settles on the nearer state; the top of the list expands the panel again.

Tapping the search pill grows the panel into search: the field, "Narrow it" chips (In subject,
Has files, This month), the people and first three messages that match, and "Show all N results".
Show all or the keyboard's search key puts every result in the list under the field, with the
People, Date, and Accounts pills. The chevron closes search. The filter panel and the account
switcher open inside the panel the same way, over a scrim, with a grab handle; back, a tap
outside, or a swipe up closes them. The action bar stays bright above the scrim and keeps working. While rows are selected the header shows ✕, "N selected",
and Select all, which selects the rows the search and the filters show.

## Strips above the list

While an account's [automatic reply](out-of-office.md) goes out, the Inbox shows a strip above its
first row, such as "Out of office until Nov 13", with **Turn off**. It scrolls with the rows, shows
above an empty inbox too, and hides during a search. Several accounts away get one strip each,
which names the account. An account outside the chosen "Show mail from" has none. Folder pages show
no strips. The list draws any `ListStrip` that `app` gives it in `InboxContext.strips`.

## Page width

The control panel runs edge to edge; the page content below it has an 8 dp inset and full-width elements, such as
Settings rows, fields, and buttons, use it directly. Free-standing text, such as the message count,
section captions, and notes (`PageNote`), lines up with the text inside those rows. Inbox and folder
message rows are the exception: they reach the screen edges so a swipe's color does too, and pad
their content by the same 8 dp so it stays aligned with the context panel.

## Connected account identity

Account and mailbox filters use the stable saved login ID. Display names and sign-in addresses are
separate, so two accounts called the same name remain independently selectable. Mailbox rows show
the account avatar and address. Account rows show the avatar and include the address only when it
differs from the account name. Renaming an account does not change filter identity. Account avatars
use the same resolver as senders and stay visible during an inbox refresh.

Sender avatars now resolve contact photos after messages appear. The people picker uses the same
resolved sender values. Generated initials remain visible while loading or if image decoding fails.
See [avatars](avatars.md) for the capability checks, account isolation, and external-image options.

Selected-person pills reuse those avatars. One sender shows an avatar and first name; multiple
senders show up to four overlapping avatars and a count for additional senders. The accessibility
label retains the sender's full name or the selected count. Selected addresses that are no longer
in the supplied messages still have an initials fallback.

Selected-account pills follow the same rule, with the account avatar and full account name. Beside
particular inboxes, one account shows only its avatar. The
accessibility label reads "<name> account" or "<count> accounts", followed by the chosen inboxes.
Saved accounts remain available even when they have no loaded messages. Their selection remains
named in the pill, with generated initials when no photo has resolved.

## Inbox contents

Mail behavior › **Inbox shows** opens `InboxContentsSheet`, a `SheetFrame` whose **Spam** and
**Trash** switches choose whether those folders join
the Inbox. The row names the choice: **Inbox**, **Inbox + Spam**, **Inbox + Trash**, or **All mail** with both. The choice is saved in `MailBehavior.inbox`
(`InboxContents`) on the device.

- **Spam** and **Trash** add every account's folder with the `junk` or `trash` role (RFC 8621,
  section 2). The page loads them with `MailScope.Roles` and files their mail as Spam and Trash,
  the names the sidebar uses, so rows, search, and actions still see where each message is.
  Emptying a folder is not offered on the Inbox, even with Trash in it.
- Mail stays in its own folders; only the Inbox page changes. The sidebar's Inbox count adds up
  the folders the Inbox loads.
- Whose mail the Inbox shows is "Show mail from" in the sidebar, which every page shares. The Inbox
  page has no address choice of its own, so there is one place to pick addresses. Address choices
  saved by earlier versions are ignored.

`InboxContentsTest` covers the roles and saving. `JmapMailSourceRolesTest` loads the inbox and Spam under the app's
names, and `InboxSettingsTest` drives the sheet.

## Searching other inboxes

Choosing inboxes or accounts makes `InboxFeedState.show` search the selected scope. With no inbox
checked, a search looks in every mailbox of the selected accounts but Spam and Trash. No account
selected means every account. Closing search shows the page's own messages again and refreshes them.
A message in two chosen mailboxes is listed once, under the
first. Choices are names: each account's inbox is Inbox, and other folders use the server's name.
Folders with the same name in different accounts are one choice, and so are nested folders with the
same name. Account-specific mailbox selections keep their login IDs when the source loads them.
Scope changes clear the previous list before loading; cancelled requests cannot publish old mail
or end the new request's loading state. Empty loading and failed loads have separate states, and a
failed empty load offers Try again.

### How a search finds mail

A search, and the page of a [saved view](#saved-views) with a text, shows the union of two answers.

- **The device** matches the mail it holds on every keystroke. `SearchableMail` sorts the list and
  lowercases its text once, and keeps its last answer, which the list, its bar, and the search room
  share. The cache seals each email on its own, so the database cannot search inside them and the
  match runs in memory.
- **The server** searches all mail in the scope, 300 ms after the last keystroke. `JmapMailSearch`
  sends each login one `Email/query` over all of its chosen mailboxes, then loads only the found mail
  the device lacks. Found mail stays in the cache, but the search is not kept as a list.

Opening a search reads the scope's mail from the device and syncs no folder lists. It starts with
the page's messages it covers, so something shows at once. `FeedSearch` owns the question to the
server: a new text cancels the one still running, and scrolling near the end asks for 50 more
conversations of each account.

The server matches whole words in full bodies and the device any part of a word in what a row holds,
so either can find mail the other misses. `FoundMail` names the conversations the server found, and
those match without the device checking the text again. While the text's end changes, the last answer
stays until the next one arrives, so rows do not leave and come back between two letters. The server
can find a conversation by an older email than the one its row shows, such as one by the person
searched for. The row then shows the email that was found, whichever answer came first.

Until the server answers, a search without matches says "Searching mail". When an account cannot be
reached, the search says so in place of "No matching mail". The Show button names no number while
the server has more. A found email that the device already holds shows as the last sync left it.

### How a filter shows its mail

A new filter shows mail in three steps, each replacing the one before.

- **At once**, the rows on screen that match stay (`MailSource.narrowed`). This reads nothing. It is
  skipped when the filter changes the order, leaves the folders the rows came from, or asks for
  what a row does not say: Newsletters, Awaiting reply, a size, or Bcc. When no row matches, the
  list stays until the next step.
- **From the device**, the filter's saved list, or the matches in the folders' own lists.
- **From the server**, one list across all folders of the page; see [JMAP](jmap.md).

A search or filter that matches nothing loaded so far loads older pages by itself, since
an empty list has nothing to scroll (`IdlePaging`). It stops after three pages in a row that add
nothing, and says the list is empty only then.

## Folder pages and message actions

A page opened again, such as Trash, shows the list of its last visit in its first frame. The
device's copy and then the server's answer replace it. The app keeps the last eight lists of all
pages, in memory only (`RecentLists`). A row that leaves a closed page's folder leaves its kept list
too, and adding or removing an account drops every kept list.

A folder opened from the sidebar uses the same screen. `InboxContext` gives it its default scope
(every message of that folder, not the Inbox scope), its search prompt ("Search <folder>"), and its
empty-state title. Closing search and clearing filters return to that default. Folder pages offer
no inbox choices. [The Upcoming page](dates.md#the-upcoming-page) uses the same screen for mail
with a date still coming. `ListPage` builds the inputs of the Inbox and of every folder page, so a folder
page pulls down into the same quick view, searches in the same search room, grows the same
filters, and has the same scope switcher as the Inbox. `MailSource.messages(MailScope)` loads named mailboxes across accounts, folders
with a shared role through `MailScope.Role`, or selected folders from their own accounts. The
unified inbox uses the inbox role. [Combined folders](folders.md#combined-folders) use the other
system roles, and [shared folders](folders.md#shared-folders) load each account's folder at their
path. Messages keep their server and mailbox IDs so actions use the correct account.

An open message or a selection can offer **Mark read**/**Mark unread**, **Flag**/**Unflag**,
**Read later**, **Remind me**, **Archive**, **Delete**, **Spam**, **Move**, and **Rule for sender** through
`MessageActions`, which app wiring builds from the loaded folders and rules. The action bar and
the open message's **More actions** menu show them; see [action bar](action-bar.md).

- Marks set or clear one keyword with an `Email/set` patch (RFC 8621, section 4.1.1): `$seen` for
  read and `$flagged` for the flag. Other keywords are untouched; turning a mark off removes the
  keyword. The open message shows the change at once. If the server refuses, the mark goes back.
  Changing the read mark refreshes the folder unread counts.
- A selection and **Mark all read** mark their messages together: one `Email/set` call per
  account for at most `maxObjectsInSet` messages, capped at 256. Only the messages the server
  refuses go back, and the folder counts refresh once.
- Each mark from a button, a swipe, a selection, or **Mark all read** shows a toast with **Undo**,
  such as "Email marked as read" or "3 emails flagged". It counts only the messages whose mark
  changes, and marks of the same kind while it is up count up in it, like moves. Undo sets each
  message back as it was: a message that already had the mark keeps it, and one the server
  refused is left alone. The automatic mark when a message opens offers no Undo.
- When the server refuses some messages of a mark, they go back and a toast names them, such as
  "Couldn't mark 2 emails as read", with **Retry**. It has no timer; Retry sends only the
  refused messages again, and the ones it changes get their own Undo. A refused Undo offers
  Retry the same way. `MarkOutcome` works out what Undo and Retry send, and `MessageMarking` runs
  them in the toasts' process-wide scope, so they still reach the server after a rotation.
- Every mark, move, and cleanup is a `MailEdits` edit: each list and the open Read view show it at
  once and take it back when the server refuses, and folder counts reload once the server saved
  an edit that changes them.
- Archive, Trash, and Spam move the message to the account's folder with the `archive`, `trash`,
  or `junk` role, found by role because servers name these folders differently. Each is offered
  only when that folder exists and the message is not already in it. Archive also takes the
  message out of the inbox, and Trash and Spam out of every folder. Trash moves the message;
  nothing is permanently deleted. Spam sets no keyword.
- Every move, including Archive, Trash, Spam, and Move to, shows a toast above the action bar
  with **Undo**, such as "Email deleted" or "Moved to Clients". Moves to the same folder while
  its toast is up count up in it, and so do deletes, archives, and spam whichever folder or account
  took them, such as "3 emails deleted", and Undo puts all of them back
  once their own moves have finished. The toast comes from Core's `ToastHost`; dismissing it
  keeps the move. Marks share these toasts (`MoveToasts`).
- **Read later**, when it is on, adds the account's Read later folder and keeps the message where
  it is; a saved message offers **Remove from Read later**. See
  [Folders and rules](folders.md#read-later).
- **Remind me** hides the message from the Inbox list on this device until a time the user picks.
  See [Reminders](reminders.md).
- Actions follow the rights of the folder the message is shown in (RFC 8621, section 2):
  `maySetSeen` for the read mark, `maySetKeywords` for the flag, and `mayRemoveItems` for
  Archive, Trash, Spam, Move, Not spam, Restore, and deleting for good. The target must allow `mayAddItems`. The server still checks every
  other mailbox the message belongs to.
- Opening an unread message marks it read with the same `$seen` patch, unless **Mark as read when
  opened** is off in Mail behavior. Undo is not implemented yet; see issue #27.
- In Spam and Trash, **Not spam** and **Restore** move a message to the inbox, and **Delete
  forever** and **Empty spam** or **Empty trash** delete messages for good after a confirm dialog.
  On a conversation row merged from several folders, Delete forever removes only emails in Trash
  or Spam, Not spam moves only emails in Spam, Restore moves only emails in Trash, and Move and
  Archive file each email from its own folder while leaving emails in Sent, Trash, and Spam where
  they are. In Sent, **Follow up** writes to the people a message went to. See
  [folder bars](action-bar.md#folder-bars).

A moved message leaves the list at once. If the server refuses, it comes back and the inbox shows
a notice. See [Folders and rules](folders.md).

`InboxFeedState` keeps each mark and move as a pending change until the server answers. A reload
that started before the server saved a change can return the old state, so the feed applies the
change to every load requested before the server confirmed it. A refused change is dropped at
once, and later loads show the server's state.

## Open message and selection

Tapping a row opens the message as a page over the list, with a back chevron, the subject, and a
**More actions** button in the header. The chevron and system Back close it. The action bar at
the bottom shows the user's chosen actions, and **More actions** lists the rest. An action that
takes the message out of the list closes the page first; marks keep it open.

Tapping or holding a row's avatar selects the row. Holding the rest of it opens its
[preview](#preview), whose **Select** selects it too. While rows are selected, a tap or a hold
anywhere on a row toggles it. Dragging up or down after a hold that toggled its row, before lifting,
does the same for every row passed. Selected rows show a check in place of the avatar, and system
Back clears the selection. The avatar's side reaches from the row's edge to halfway between the
avatar and the text, over the row's whole height. In the search room and in Scheduled, where rows
never select, the avatar does what the rest of the row does. The selection bar shows the number of selected messages beside its main button, and each action ends
the selection. With nothing selected, the list shows its own bar with **New mail**, **Search**,
**Filters**, and **Mark all read**. See [action bar](action-bar.md) for the actions, settings, and
storage.

### Preview

Holding a row in a list, or a hit in the search room, opens a look at the mail over the dimmed
list: the sender, subject, and date, then the body, in Core's `PreviewOverlay`. It never marks the
mail read. The card is as tall as its content up to a limit, then the body scrolls. A tap on the
card opens the mail as a tap on its row does. A tap outside, Back, or a drag down closes it. A mail
that leaves the list takes its preview along, and the preview survives a recreated screen.

The body is the Read view's own, `MessagePreviewBody`, which `app` passes in as
`InboxContext.previewBody`. It uses the body on the device when there is one, blocks remote images by
the same rule, and shows the row's text until the page has drawn. Links and image placeholders in
it take no taps. When the body cannot load, the row's text stays with the note the Read view shows.

The menu under the card offers **Reply**, **Mark read** or **Mark unread**, **Archive**, **Delete**,
and **Move**, as far as the mail can take them, and **Select** last. In the search room Select is
left out, since the list it would select in is covered. A draft has no preview, because a tap opens
it in Write, and holding it selects it. Holding a row in Scheduled does nothing.

Screen readers call the hold "Preview" and offer "Select" as an action of the row, since they cannot
tell its avatar from the rest.

## Tickets on top

A conversation whose [date](dates.md) is an event today or tomorrow, by the day the mail prints,
stands first in the Inbox, from every folder that counts, read or unread. Several come soonest
first: by day, then a date without a time, then by time. Two of one minute stand as they arrived.
The other rows follow [the replies](#replies-on-top), under a thin line. A conversation shows once.
Deadlines do not come up. Where the Inbox also shows Trash, Spam, or Sent, a conversation
listed only from there still comes up for a ticket in another folder, and shows once, on top. As on
the line,
a newer mail of the conversation can
[speak for](dates.md#which-date-shows) an older event, so a visit it calls off stays down. A later
bill in the conversation does not take the ticket's place: the row's pill and the line name the
event too. A bill due no later than the event shows instead, and the row is on top all the same.

Only the Inbox page's own list does this. A search, a folder pill, and a filter show their mail
as it arrived, and so do folder pages. `DatedMailSource` in `feature/inbox/data` adds the rows:
it reads the loaded ones' dates and fetches the rest with `MailSource.rowsOf`, from the device
first. A mail the server no longer has loses its date record. A row on top for its date says
nothing about how far the list has loaded.

The place is decided when the list loads, so a row does not move at midnight; the next load moves
it. Mail that comes on screen on another day than before loads the Inbox and the open list pages
again, as after a change on the server (`reloadOnNewDay`). A date the user changes or removes, and
the **Find dates in mail** switch, load the list again at once. A list's first rows wait for the
dates saved on the device (`DateServices.load`), so pills and tickets are there from the start. The
first rows' bodies download ahead, so a ticket on top opens offline.

A ticket that waits for a [reminder](reminders.md) stays hidden until then, also on its own day.
Once it came back it stands in the ticket's place and says "Reminder" until opened.

### Putting a ticket away

Filing a ticket from the top of the Inbox, or from the mail opened there, means the user has seen
it. It then stays off the top for that date, also when a newer mail of the conversation repeats
it. A later day, such as the return leg of a trip, comes up on its own day before. The date and its
pill stay. A date the user changes afterwards comes up again, also when another mail of the
conversation still names the old one. Only the action that put it away brings it back, by its Undo
or when the server refuses it, so an Undo of a later move leaves it put away.

- **In the Inbox:** Archive, Move, and Read later work as on every row, and put it away. Undo
  brings both back, and so does a move the server refuses.
- **Elsewhere,** as in the Archive or a folder of the user's: Archive moves nothing. It only puts
  the ticket away, with the toast "Email archived" and Undo, so Archive is offered for such a row
  also where the mail already is in Archive, whether the Inbox shows that folder or not. Where it
  does, the row leaves the top and stays in the list. Move and Read later move the mail from its
  folder, as there, and put it away.
- **Delete and Spam** work as everywhere. In a conversation they also put away the tickets of the
  mail that stays where it is, such as an archived one, so the row does not come straight back. What
  went to Trash or Spam needs no decision and keeps its date; moved out by hand, it shows it again,
  though the conversation stays off the top. Undo or a refusal brings everything back. On Upcoming
  they take the dates themselves off; see [the Upcoming page](dates.md#the-upcoming-page).
- Marking read, flagging, and answering leave the row where it is.

Today's and tomorrow's days are put away together, so one Archive always takes the row down.
Filing the mail from its folder's page, from Upcoming, or from an alert does not put it away, and
an alert's Archive still lets the date come up on its day. `DateEdits` follows the edits, and
`PutAway` ends a ticket and a reminder that came back with one Archive. Read later gives no toast
and so no Undo; taking the mail out of Read later again brings back the ticket that saving it put
away, once the server keeps that. This also works after a restart, since the decision keeps that
Read later put it away. A ticket that Archive or another move had put away stays away, and so does
one whose mail is filed again before the server answers.

## Replies on top

A conversation where someone answered the user stands under the tickets and above the other mail,
for up to three days after the reply arrived. Several stand newest reply first. In place of the
sender, the row has the reply symbol and "Martin Keller replied". One line separates the tickets and
replies, as one group, from the rest.

A reply counts when all of these hold:

- The user wrote in the conversation before it, and has not written since.
- It is unread, without the `$answered` keyword, and in a mailbox the Inbox shows.
- A person wrote it from an address that is not the user's. Automatic mail (an out-of-office note, a
  delivery report, anything with `Auto-Submitted` or an empty return path) and mail with list
  headers do not count. Such mail after a reply does not take the reply off the top.

The row goes back to its own place as soon as it is read, or when the user answers. Marked unread
within the three days, it comes up again. A ticket on top keeps its place and its sender line. As
with tickets, only the Inbox's own list does this.

`ThreadView` finds the reply while it builds the conversation, and `RepliedMailSource` in
`feature/inbox/data` places the rows. Where the loaded pages do not reach back three days, it also
asks for the unread mail of those days, 50 conversations per account at most. The end of the three
days takes effect when the list next loads. Mail the device saved before this feature has no
automatic-mail headers for older emails of a conversation until the server sends them again.

A conversation that waits for a [reminder](reminders.md) stays hidden, also with a new reply.

## Message rows

Each row is Core's `CompactContentRow`. The first line is the subject, bold while unread, with when the
message arrived: the time today, "Yesterday", the weekday within the last week, and the saved date
format before that (`receivedLabel`). The second line is the sender's name, or the address when
the message has none. A [reply on top](#replies-on-top) says who replied instead. Mail that a
[reminder](reminders.md) brought back shows and sorts by the time it
came back, and its second line starts with "Reminder" until it is opened. Sent mail
[without a reply](reminders.md#mail-without-a-reply) shows who did not reply there. A
[ticket on top of the Inbox](#tickets-on-top) leaves out when it arrived while its pill says when
the event is: "Today, 14:30" or "Tmrw, 14:30", and only the day for an event without a time. The
open mail still says when it arrived. Where the pill names something else, such as a bill due
first, or a code or parcel takes its place, the row keeps the time.

A row whose mail names a date can end in a pill with it, which says:

| Date | On the day | The day before | Earlier |
| --- | --- | --- | --- |
| Due | Due today | Due tomorrow | Due 29 Jan |
| Renewal | Renews today | Renews tomorrow | Renews 3 Feb |
| Trial end | Trial ends today | Trial ends tomorrow | Trial ends 1 Feb |
| Event | Today | Tomorrow | 12 Mar |

An event's pill starts with a calendar symbol. The year shows when the day is in another year and
six months or more ahead. The pill names the date the open mail names (`conversationDate`), and goes
once its day is over. Every list shows it except Drafts, Scheduled, Sent, Trash, and Spam.
A tap opens the date sheet over the list, without opening the mail or marking it read. While rows
are selected, a tap on a date pill selects the row. TalkBack reads the pill's words with the row,
"Event 12 Mar" for an event, and its action is "Show the date".

The pill is worked out while the row draws (`RowDates`), so a new date, a correction, and midnight
redraw only the rows they change.

All rows share the inbox background. Conversations, [repeated codes](codes.md#repeated-deliveries) and parcel
updates share a stack when a row represents multiple messages. Two messages show one sheet behind
the row, three or more show two. The 13sp count sits at the center of the lower edge and follows
the subject’s weight and color as the row changes from unread to read. Tapping the count
opens the same mail as tapping the subject. TalkBack reads the count once as part of the row.

Read rows step back through weight and color. They use regular
weight, the subject in text2, and the rest in text3. Mail in Drafts, Scheduled, and Sent steps back
too. A selected row fills with `selectedFill`, takes the unread colors, and shows a check in place of
its avatar. Selected rows round less where they meet. **Size** in Mail list settings picks
Comfortable rows, the default, or Compact ones with less room above and below.

A row ends with one mark, the first of these that applies:

1. A sign-in code to copy; see [codes](codes.md).
2. "Reminder" or "No reply from" and a name, with a bell before the second line.
3. **Track**, or a parcel's delivery date.
4. The pill for a [date](dates.md) the mail names.
5. An invitation.
6. Flagged.
7. Read later.
8. Files.
9. A folder the mail is in, while **Folder icons** is on in Mail list settings. Rows name the inbox and
   the user's own folders, not Sent, Trash, and other system folders, nor the folder the page shows
   (`labelFolders`).

Screen readers hear every mark, that the user answered, how many others take part, and all of its
folders, since the row shows only one of them. While a list mixes addresses, a badge on the avatar
shows the one the mail came to.

`toMessage` cleans sender names, subjects, bodies, and attachment names before any screen shows
them. `displayText` and `displayLine` remove control characters and the bidirectional marks,
embeddings, overrides, and isolates (U+061C, U+200E, U+200F, U+202A to U+202E, U+2066 to U+2069)
that can make "lapyap" read as "paypal". Single-line fields also turn line breaks and whitespace
runs into one space. The open message shows the sender's address after the name.

Addresses are never cleaned, because removing a character can turn one address into another.
`displayAddress` keeps a clean address as it is and shows each hidden character, inner whitespace,
or backslash in any other address as an escape such as `\u{200E}`. Hidden here also covers the
format characters that draw nothing, such as a zero-width space or a soft hyphen. Such an address fails
`isUsableAddress`: it loads no avatar or website icon, matches no contact or allowed sender, loads
remote images only when the setting is Always, and offers no block or sorting rule.

## Swipe actions

Each inbox and folder row is wrapped in Core's `SwipeActions`. Mail behavior chooses what
a swipe right and a swipe left do: **Read / unread**, **Flag / unflag**, **Read later** (while it
is on), **Remind me**, **Archive**, **Delete**, **Spam**, **Move**, **Move to folder…**, **Label as folder…**,
**Chain of actions…**, or **Nothing**. Delete moves the message to Trash. The defaults are mark read or unread on a swipe right and delete on a
swipe left. Right-to-left layouts mirror the directions.

- **Move** springs the row back and opens the Move to sheet for that message.
- **Move to folder…** opens a sheet of the user's folders across all accounts. The picked folder
  becomes a [Move to button](action-bar.md#move-to-a-folder) as the swipe, and the choice then
  names it, such as "Move to Receipts". The swipe moves the message to the folder at that path in
  its own account. A row whose account has no such folder does not move in that direction.
- **Label as folder…** and **Chain of actions…** work the same way: the choice opens the sheet
  the action bar's picker uses, and the swipe then runs that
  [button](action-bar.md#buttons-with-a-choice). A label swipe keeps the row in the list, and a
  chain swipe takes it away only when the chain files the message.

- A swipe runs the same action as the open message's button, with the same folder rights and role
  checks. A row whose message cannot take the chosen action does not move in that direction.
- Dragging uncovers a full-height accent area that grows out of the screen edge. Its concave
  corners at the edge cut 12 dp into the rows above and below, and its free end is rounded. The action's icon grows in beside its label, and the row
  stops once the action is fully revealed. Releasing past
  96 dp, marked by a haptic, flashes and runs the action. Archive and Trash leave the row to the
  list, which removes it at once. Read later saves the message in place, so the row returns to
  rest with its new label; it leaves only where the message leaves the page. Marks return the row to rest showing the new state.
- TalkBack and VoiceOver offer each available swipe as a custom action on the row.
- `MailBehavior` holds the two swipes, the open-to-read choice, whether Read later is on, the
  inbox pills, and the [action bars](action-bar.md). Turning Read later off returns a swipe set
  to it to that swipe's default.
  `MailBehaviorStore` saves them in app-private preferences: `SharedPreferences` on Android and
  `NSUserDefaults` on iOS. Unknown saved values read as the defaults.

## Inbox pills

Open the Inbox filter panel and choose **Edit pills**, or go to **Mail behavior › Pills**.
Both open the same `OrderedChoiceSheet`. The pills at the top appear in row order. Drag a handle
to move a pill, or use Move up and Move down with TalkBack or VoiceOver. Tap a pill to remove it.
Tap a filter, saved view or folder below to add it at the end. **Done** saves the order. Dismissing
the sheet keeps the old row and leaves any filter changes in the panel alone.

A new install shows **Unread** and **Attachments**. With no pills, the filter button moves into
the header beside the search prompt. Search still shows its own filters.

- A filter pill toggles **Unread**, **Attachments**, **Flagged** or **Conversations**.
- Tap a [saved view](#saved-views) to apply its filters and search text to current mail.
  The selected view moves to the front. Tap it again to return to the Inbox. Reopening a view
  from its pill starts with the saved filters, even after a temporary change on its page.
- Renaming a view keeps its position. Removing its pill keeps the view and any sidebar pin.
  Deleting the view removes both shortcuts.
- A folder pill shows that folder's mail in place of the inbox. Pressing it again returns to the
  inbox, and one folder pill is on at a time. Filters and search then apply to the folder's mail,
  and the prompt reads "Search <folder>". In search, the pill stays first. The account picker has
  no Inboxes section, and selected accounts narrow the pill's folders.
- **Read later** covers each account's Read later folder. Turning Read later on adds its pill to
  the end of the row, and turning it off removes it. The user can remove the pill and keep Read
  later on.
- Each role the servers report (RFC 8621, section 2), such as `archive`, `sent`, or `trash`, gives
  one pill that covers every account with that folder. The folder name labels it when every account
  uses the same name; otherwise the role does. The inbox is not offered, because the page shows it.
- Each of the user's own folders can be a pill too. Settings lists them under their account with
  their full path.
- A folder pill is saved as a role or a server mailbox id, never a name, so renaming the folder
  keeps the pill. A pill whose folder is missing, because it was deleted elsewhere or its account
  failed to load, stays saved but hidden. An active pill whose folder is no longer available
  returns to the inbox after the folder list finishes loading.
- Folder pages show only the filter pills, since a folder pill would leave the folder.
- App wiring finds the folder pills in the loaded folders (`folderPillOptions`), because the inbox
  feature does not import folders. The feed loads a pill's folders with `MailScope.Folders`, 50
  conversations per folder at a time. The inbox's mail leaves the list at once, so it never shows
  under the pill. A message in two of the folders is listed once.
- `MailBehaviorStore` saves the row as one value with a pill per line. Lines this version doesn't
  know are skipped.

## Saved views

A view is a list the user saved under a name: its filters, sort order, and search text.

- While every filter shows, the bar holds **Save view** beside Reset. It waits, disabled, until a
  filter or search text narrows the list. The save sheet suggests a name from the first three
  filters, in the words of their pills. Saving opens the view and pins it last in the sidebar.
  Turn on **Pin to Inbox** to also add it to the end of the Inbox row.
- A view saved from the Inbox reads what **Inbox shows** picks. One saved from a search of the Inbox
  reads every folder but Spam and Trash, and one saved from a folder's page keeps that page's folders
  as its folder filter. A search's people, days, and account become filters. A search of several
  accounts cannot be saved, because the filters hold one account.
- The view's page (`MailPage.View`) is a list page like any other. Changing its filters narrows it
  for now; Reset and **Clear search and filters** return to the view's own. The search field starts
  with the view's text.
- The server runs a view's filters as it does any page's. The four it has no condition for (Needs my
  reply, Awaiting reply, Conversations, and Calendar invites) are checked on the loaded threads.
- A view with a text loads its list, and the server searches all of the view's mail for the text at
  the same time (`InboxFeedState.ownSearch`). The page shows the matches in the list and what the
  server found. Scrolling loads more found mail first, then more of the list. Offline, or on a
  server that cannot search, the matches on the device stay. Only the list names an account it
  cannot reach.
- **Edit view** in the same bar opens the editor: the name, every filter whatever the panel's
  settings leave out, the sort order, and **Delete view**. Save needs one filter or search text.
- A folder or account that no longer exists narrows nothing, so the other filters keep working. It
  reads "Missing folder" or "Missing account" until the user picks another.
- Views are kept on this device by `SavedViewStore`, each as JSON with a version. Fields and choices
  a version does not know are left out when it reads a view. `StoredFilters` is that form, and
  `InboxFiltersSaver` uses it too.
- Views cannot nest filters, choose a layout, sync, or be exported yet.
