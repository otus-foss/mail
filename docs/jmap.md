# JMAP

Mail uses the `com.otusfoss.core:jmap` library from core: a provider-independent client for RFC 8620
(core) plus protected login storage. Its API, security rules, protocol coverage, and tests are
documented in
[core's JMAP guide](https://github.com/otus-foss/core/blob/main/docs/jmap.md). This
guide covers what Mail builds on top of it.

## Mail on top of it

`core/mail` defines `MailboxType` and `EmailType` (RFC 8621). Connecting fetches the session, checks
the mail account with a `Mailbox/get`, and saves the login; reconnecting the same user replaces it.
`OtusMailApplication` owns one `MailServices` per process. Mail and the first release use the same
storage names, so earlier accounts keep working.

`core/mail` also holds what the features' data layers share. `JmapConnections.mailAccount` resolves
a saved login to the JMAP account that holds its mail, through core's account lookup.
`NEWEST_FIRST` and `inMailbox` are the `Email/query` sort and mailbox filter; every other filter is
a `JmapFilter`. `MailFailure` and `toMailFailure` read a JMAP failure once for every feature; the
folder, rule, send, and draft failures start from it. Batches use the session's `getBatch`,
`setBatch`, and `callBatch`, and optional calls `jmapCallOr`.

Account removal follows core's `LoginLifecycle`: the cache, the waiting changes, downloaded
attachments, device settings and push (`DeviceAccountData`), avatars, and contact photos each delete
their part while the login's credentials still exist, and the cache opens again if removal stops.

The inbox's filters run on the server. `emailConditions` turns a page's `InboxFilters` into one
list of `Email/query` conditions per login, joined with `AND` and with the page's mailboxes.
The Unread and Read status is `notKeyword` and `hasKeyword` with `$seen`; Flagged uses
`$flagged` and Forwarded `$forwarded`. Attachments is `hasAttachment`, Read later `inMailbox` with
that login's Read later folder, and Newsletters an `OR` of `header` conditions for `List-Id` and
`List-Unsubscribe` (RFC 2919, RFC 2369), which a server may not support. Stalwart answers those
conditions with no mail, so an empty Newsletters list shows the rows of the folder's unfiltered
list on the device that have either header, and its count is theirs. From is an `OR` of `from`
conditions over every address of the chosen people. The user's own addresses (Sent to) and other
recipients (To) become an `OR` of `to`, `cc`, and `bcc` conditions in the chosen Received in
fields, To and Cc by default; when only the fields differ from the default, the login's own
addresses stand in. Size is `minSize`, and dates are `after` and `before`, counted from local
midnight (Last 7 and Last 30 days from midnight six or 29 days before today, This year from
1 January) and sent as UTC. Every bound is a day's start, so a list's filter, and with it the key
of its saved listing, stays the same all day. Chosen folders, with their subfolders unless
"Only this folder" is on, replace the page's mailboxes; no filter leaves a folder out with `NOT`.
A login whose account, own addresses, folders, or Read later folder are not chosen is not asked at
all. Oldest first sorts `receivedAt` ascending.

Some choices depend on the whole thread, which no condition can express, so the device checks them
on the loaded conversations. Each row reads its thread's emails (`Thread/get` and `Email/get` with
the `List-Id` and `List-Unsubscribe` headers) and keeps who wrote the newest one, Sent included and
drafts, Trash, and Junk left out unless shown. Awaiting reply keeps threads whose newest email is
from one of the login's own addresses, and it also queries the Sent mailbox, because a thread the
user started may have no email elsewhere. Needs my reply keeps threads whose newest email is
someone else's, sent to the user directly or in a thread the user wrote in, and not from a list.
Conversations keeps threads with emails both in and outside Sent, and Calendar invites keeps mail
with a `text/calendar` or `application/ics` attachment or an `.ics` or `.ifb` file. With any of
these on, the panel shows no count, and since a page can then show only a few rows, the list loads
up to four more pages on its own after a new filter or scope; scrolling loads the rest. Lists the
server filters alone load only as they scroll. The same check gives a row the calendar mark: a
conversation with an invitation shows it, and the paperclip appears only for its other files.
Otherwise its count is the same query with `limit: 0`, `calculateTotal: true`, and
`collapseThreads`, one per login, summed; each panel session reads each login's mailboxes once.
A typed search is one `Email/query` per login: the scope's mailboxes joined with `OR`, the applied
filters' conditions, and one `text`, `subject`, or `body` condition per word, so words can match
different fields. It asks for no `calculateTotal`; a full page means there may be more, and when the
server answers with fewer rows than asked for, the search asks on from there. How words match is the
server's choice (RFC 8621, section 4.4.1).

`collapseThreads` covers a whole query, so Scheduled, which lists each send, has a search and a count
query of its own beside the other folders. While a draft waits on the device, Drafts is searched on
its own too, and the server copy it replaces or discards is left out of the results.
The From and To lines also search beyond the loaded rows as the user types: `Email/query` with a `from`, or `to` and
`cc`, text condition and `collapseThreads`, the newest 20, then each distinct address, plus the
address book's contacts.

A newsletter's older mail (`JmapNewsletters`) is the newest 100 emails before it with a `header`
condition on its `List-Id`, or, without one, a `from` condition on its sender. A server may match
these loosely, by substring or word, and `from` matches names too (RFC 8621, section 4.4.1), so
the device reads each match's `List-Id` and `from` and keeps only mail with the same list id, or
from the same address, ignoring case. Archive older moves only those.

Folders use `Mailbox/get` and `Mailbox/set`; rules manage one Sieve script with `SieveScript/get`
and `SieveScript/set` (RFC 9661, `JmapCapability.SIEVE`) after uploading it as a blob. Messages move
with `Email/set` patches. See [Folders and rules](folders.md).

Messages also load `to`, `cc`, `messageId`, and `references`, so a reply can address everyone and
stay in its thread. Most pages of a [long conversation](#a-conversation) come
without `references`.

A row (`data/Conversations.kt`) is the thread's newest email in the shown mailbox, with a
`MailConversation`. Its count, participants, and newest email leave out drafts and Trash or Junk
mail unless the list shows that mailbox; Sent mail counts. The row is unread when any of its emails
in the mailbox is, flagged when any counted email is, and its `mailboxIds` cover the whole thread.
When several chosen mailboxes hold one thread, their rows merge into one, and each member keeps
the folder and role it was listed in, also when a filter shows the row for one of its emails only.
Marks apply to every listed email of the row. Moves and
Archive build a patch per email from the folders that email belongs to and act only on emails in
the folders the action leaves, so emails in Sent, Trash, or Spam stay put when filing from other
folders, and Restore acts only on emails in Trash. Undo (`moveBack`) restores only the emails the
move changed to the folders they left. Not spam acts only on emails in Spam. Delete forever removes
or destroys only emails listed in Trash or Spam, decides per email whether it is only in that
folder, and refuses to destroy from any other folder.

The list shows each email's `preview`. An open message loads its body with a second `Email/get`
(`JmapMessageBodies`): the `textBody` and `htmlBody` parts with `fetchTextBodyValues` and `fetchHTMLBodyValues`, and
values up to 1 MB per part. The text shows the preview at once and then the full text, which replies and
forwards quote. A message with a `text/html` part has the text that its HTML shows: the `htmlBody`
parts, HTML read as plain text, with each line of a `blockquote` marked by ">". Its plain alternative
is not quoted, since the reader does not see it. A message without HTML has its `textBody` parts'
values (RFC 8621, section 4.1.4), with each part's `type`.

Reading HTML as text drops what the reader does not see, by Core's
[rule for hidden text](https://github.com/otus-foss/core/blob/main/docs/designsystem.md#what-a-reader-does-not-see),
comments, and the content of `script`, `style`, `title`, and `template`. It breaks lines at blocks
and `<br>`, removes other tags, and decodes character references, in one pass that tolerates broken
markup. A part longer than the limit comes back cut off with `isTruncated`. When
another part's text follows the cut, the body says "[Part of the message is missing here.]" where
the part stops. When the cut is at the end, the message has `bodyTruncated`: the open message says
only its start was loaded, and a reply or forward ends the quoted text with "[The rest of the
original message is not included.]".

When an `htmlBody` part is `text/html`, the reader shows the HTML body instead of the text; otherwise
it keeps the text body. Plain parts between HTML parts keep their line breaks, and parts without a
value, such as inline `cid:` images, are left out. A blank text or HTML alternative gives way to the
one that has something to show. HTML of pictures alone shows as it is, and a reply to it quotes no
words. A cut HTML part is marked like a cut text part, and the open message
says above the HTML that only its start was loaded. The files are the `attachments` and the images,
sound, and video a mixed body holds between its text, without the images the HTML shows by `cid:`. A
failed load also keeps the text body. The body shows as soon as it is read, from the device or the
server, and shows again with its inline `cid:` images once they download.

Drafts (`JmapComposeMail`, RFC 8621 sections 2, 4.6, and 6) live in the mail account:

- Saving finds the folder with role `drafts` in the kept folders (`Mailboxes`), then sends an
  `Email/set`. Saving and sending share the copies whose save lost its answer and the uploaded
  signature images.
  It creates the Email with keywords `$draft` and `$seen`, the addresses, the subject,
  `inReplyTo` and `references` when set, and the body (`DraftEmail`): plain text alone, or with HTML
  as alternatives when the draft is formatted, its inline images in `multipart/related` and its
  files in `multipart/mixed`. Email content cannot change, so a second `Email/set` destroys the
  previous copy.
  Each operation in one call succeeds or fails alone (RFC 8620, section 5.3), so that destroy
  waits until the server has created the new Email; a rejected save keeps the old copy. When the
  destroy fails, the save still succeeds and the old copy stays in Drafts as a duplicate.
- Discarding destroys the Email. A copy that is already gone counts as discarded.
- Failures come back as `DraftException`: no drafts mailbox, forbidden, unreachable, or another
  server problem.
- Sender addresses come from `Identity/get`, only when the mail account and the session advertise
  `urn:ietf:params:jmap:submission`. Without it, or when the call fails, the list is empty.
    Sending stores a copy and submits it by its id with `EmailSubmission/set`; see
    [Compose](compose.md#sending).
- An opened mail in Sent reads its submissions' `deliveryStatus` once, with `EmailSubmission/query`
  by `emailIds` and `EmailSubmission/get`, and names each recipient marked `delivered: "no"`. A
  server without `urn:ietf:params:jmap:submission`, or one that no longer keeps the submission,
  shows nothing.

Mail passes its own storage names to the library's login stores: `otus_accounts` and
`otus.account.credentials` on Android, and the Keychain service `otus.mail.account` on iOS, where the
list of logins is a [file](storage.md) left out of backups. Changing them would lose saved accounts.

### Mail lists and the device cache

`JmapMailSource` keeps each login's lists in a `MailCache` (`core/cache`) and builds every list from
it. The cache holds, per login, the mailboxes, the row emails with every list property, the other
thread emails with only their people, date, keywords, and mailboxes, the thread objects, the
`Email` and `Thread` states, and the listings. A listing is one mailbox's query (the mailbox with
the page's sort), or, once a filter narrows the page, one query over all of its mailboxes joined
with `OR`, so a filter over many folders loads one page and not one per folder. It holds the row
email ids loaded so far, in order, whether the server has more, and the query state. Each login
keeps its 40 most
recently loaded listings.

A refresh (`messages`) takes these requests per login:

1. `Mailbox/get` with every folder property, empty `Email/get` and `Thread/get` calls for the
   current states, and `Email/changes` and `Thread/changes` since the saved states (RFC 8620,
   section 5.2). Further pages of changes take one request each, up to four. When there is no saved
   state, the server refuses a `/changes` call (such as with `cannotCalculateChanges`), or the
   changes run past four pages, the login's cached emails or threads are dropped, except those the
   page's lists need, and the state from the empty `/get` is saved.
2. One call per listing of the page. A saved listing with a query state asks `Email/queryChanges`
   (RFC 8620, section 5.6) up to its last row and splices the changes into its ids. The others ask
   `Email/query` with `collapseThreads` and `calculateTotal`, for as many rows as the listing shows
   since the app started and at least 50. A listing whose changes the server refuses, such as more
   than 250 of them, or that would keep fewer than 50 rows while the server has more, loads again
   with `Email/query`. A queried listing has more when `position` plus the returned ids is below
   `total`, or, without a total, when the page came back full.
3. Only when something is missing or changed: `Email/get` of the rows the cache lacks, each with
   `Thread/get` of their threads and an `Email/get` of those threads' emails by back-reference
   (RFC 8621, sections 3 and 4.4); `Thread/get` of cached rows' threads that are missing or changed,
   with their emails; and `Email/get` of missing thread emails. A cached email that changed is only
   asked for `keywords`, `mailboxIds` and `threadId`: RFC 8621, section 4, lets the first two
   change, and some servers move an email to another thread. A changed row's thread is asked for its
   email ids, because James leaves threads that grew out of `Thread/changes`, and only emails the
   cache lacks are read. When the server refuses the back-referenced emails, such as with
   `requestTooLarge` because the threads hold more than `maxObjectsInGet`, the threads are kept and
   their emails follow in one more request, split at `maxObjectsInGet`. A refused `Thread/get`
   leaves each row standing for its own email.

Each cached email says which properties it was read with (`otus:readWith`, a hash of their names). A
copy that an older release read with other properties is read in full once it changes.

When the `Email` changes cannot be followed (step 1), the listed rows and their thread emails stay
usable: step 3 asks for their marks and `receivedAt`, reads the threads' email ids, and then reads
only the emails the cache lacks, which takes one more request when there are any. A `receivedAt` that
differs means the server gave the id to another email, so every row is read in full.

The calls of step 2 share the request of step 1 while they fit in it, asked for the mailboxes the
device knows. When the server's mailboxes turn out to differ, or it refuses such a query, the lists
still missing follow in a request of their own.

An unchanged refresh therefore takes one request and reads no email. Calls share requests up to the
session's `maxCallsInRequest` (16 when the server does not say), and `/get` ids are split at
`maxObjectsInGet` (500 when it does not say). Everything from one refresh, including the new
states, is saved in one cache write. Destroyed and changed objects leave the cache in that write,
and the changed ones that were read again replace them.

`more` first shows the older rows the device has of a listing that still follows the server's changes,
without a request. It asks each other listing that has more for the 50 rows after its last row whose cached email is
still in the mailbox, with `anchor` and `anchorOffset: 1` (RFC 8620, section 5.5), so rows moved
or deleted since the listing loaded skip nothing. It adds the ids it does not have yet, reads the
objects the cache lacks, and saves them in one write. When none of the listing's last 50 rows is
left, or the server refuses the anchor (`anchorNotFound`, such as after the row left on another
device), that listing loads again from position 0 with 50 more rows than it had. A listing the
cache does not hold, such as one dropped for newer ones, loads its first page; `more` never
refreshes, except for a login whose mailboxes are not cached yet. `cached` builds the same list
from the cache alone, without a request, so the inbox shows the device's copy at once.

Rows are mapped the same way from the cache in all three: a row whose email has left the mailbox,
such as after a move, is left out. When several listings are loaded, the list hides rows past the
earliest point where a listing with more stops, in the chosen sort order, so a later page never
adds rows above ones already shown. `hasMore` is true while any listing has more. Logins load in
parallel and fail alone, with a reason; a login that fails still shows its cached rows. Marks and
moves go through `JmapEmailWriter`, the one writer of emails, which applies each `Email/set` patch to
the cached emails at once and keeps it in the change queue until the server answers, so lists match
before the next refresh reads the change back. Deleting for good asks the server first and then
takes the destroyed emails out of the cache.

### A conversation

`JmapConversationMessages` reads the pages of an open conversation in one request: `Email/get` for
its `threadId`, `Thread/get`, and `Email/get` of the thread's emails by back-reference.

A thread the last sync saw with 16 emails or more keeps its emails on the device (`LongThreads`).
Opened again, the last call asks only for `keywords`, `mailboxIds`, `receivedAt`, and `size`, and the
same request asks for the emails the cached thread names and the device lacks. An email that arrived
since the last sync takes a second request. When a `receivedAt` or `size` differs, the server gave
the id to another email, so the whole thread is read. A shorter thread always arrives whole, because
one more round trip would take as long as its emails.

Only the opened email, the newest one, and those that arrive later come with `references`. Each email
names all emails before it, so for a whole thread they grow with the square of its length. A reply to
another page reads those of its original when it is saved or sent; see [Write and drafts](compose.md).

## Invitations

A mail with an invitation shows its time and answers above the text (`JmapInvites`, JMAP Calendars, IETF
draft 32). The server reads the file with `CalendarEvent/parse`, which takes a blob of its own
account, so this needs calendars and `urn:ietf:params:jmap:calendars:parse` in the account that
holds the mail. Without them, for mail in Junk, for a file with several events, and for replies to
the user's own events, the mail shows as before. Opening a mail never writes to a calendar.

- The event on the server with the same `uid` is compared with the file by `sequence`, then
  `updated`, and the newer one shows. A higher sequence with a new time says where it moved from
  and asks again. When nothing has the file's `uid`, the uids of the mail's
  [booking](dates.md#the-calendar) are looked up.
- Only a mail from the file's organizer changes or calls off an event that somebody organizes. From
  anyone else such an event shows as the calendar holds it.
- A file that asks for an answer (`method` is `request`), names an organizer who is not one of the
  user's own addresses, and lists the user as a guest can be answered whoever mailed it, as when a
  shared calendar or an assistant sends it. When the calendar already holds the meeting, the answer is
  for the stored one, and only if it has the same organizer. The opened card then ends with **Your
  answer goes to** and the organizer's address, never the name the file gives. Saving a new event
  sends a reply to that organizer and invites nobody.
- Any other file is an event to keep, saved without its guests.
- The event goes to the calendar that already has it, else the account's default, else the first
  the user can write to. The opened invitation names it, and tapping the name picks another. Once
  answered, the calendar stands under the time, where the invitation said before how it fits into the
  day.
- Answering sets the user's `participationStatus` with `CalendarEvent/set` and
  `sendSchedulingMessages`, so the server replies to the organizer. An event stays in the calendar it
  is in unless the user picks another. An event the user is not asked about is only added. Nothing is
  sent for a time the card did not show: it takes the new one and asks again.
- **Remove** is offered for a called-off event, and for one this device added that nobody else is in
  and that does not repeat.
- `InvitationFile` in Core's `jmap-calendars` compares the file with the stored event and makes the
  change that saves an answer. Calendar uses it too: its Invitations list also has the invitations that
  are only in a mail. An answer in one app takes the question away in the other at its next sync.
- The day comes from `CalendarEvent/query` with `expandRecurrences`. When it cannot be read, the
  card still takes an answer.

[Dates in mail](dates.md#the-calendar) save their events in the same calendars. Which calendars
take events and the sheet that chooses one are shared, in `core/calendars`.

## Checks

Mail's tests use Ktor's mock engine for the inbox, draft, folder, rule, and account flows, including
storage-error recovery and same-named accounts. List tests answer through `FakeMailServer`, an
in-memory mail account that resolves result references and reports changes. The library's server integration test lives in
core.
