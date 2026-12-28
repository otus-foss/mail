# Mail storage

Mail keeps a copy of each login's mail on the device, so lists and opened messages show before the
server answers and stay readable offline. `MailCache` in `core/cache` is the contract. It stores
server objects as JSON text by login, kind, and id, plus named text values such as JMAP state
strings. It knows nothing of JMAP; the callers encode and decode the objects.

## What it holds

- Mailboxes, with their counts.
- Emails with the properties a list row shows, and the smaller member emails a conversation counts.
- Threads, as lists of email ids.
- The emails of conversations of 16 and more that were opened, with what a page of the Read view
  shows. Opening one again reads only the emails the device lacks; see
  [JMAP](jmap.md#a-conversation). Drafts are left out. Offline, they use the list's marks, since only
  the server knows their current keywords and mailboxes. A conversation of 400 emails takes about
  0.6 MB.
- Bodies of opened messages: the values of their text and HTML body parts, never the content of an
  attached file, a text file's neither. The Inbox and each opened folder page also save the bodies
  of their first 20 rows ahead, so they open without a download and offline. A body with more than
  256 kB of text waits until it is opened; the size of images and files does not count, since their
  content does not come with a body. Settings › Mail
  behavior › **Download mail ahead** limits that to networks that are not metered or turns it off,
  and Android's Data Saver stops it whatever the setting.
- Address books and contact cards of every account the login reaches, by account and id.
- Sync values per login, such as the `Email` and `Thread` states and the loaded listings, where
  [reading ahead](dates.md#reading-ahead) stands, and each contacts account's name, sharing, and
  `AddressBook` and `ContactCard` states.
- The Inbox category of each listed email, with its reasons and the classifier's version; see
  [categories](categories.md).
- What the device found in each saved body, and in each mail it
  [read ahead](dates.md#reading-ahead) without keeping the body: its dates, the verified sender's
  registrable domain, the finder's version, the blob id of a calendar file with what the server
  read in it, and the version of the [date model](date-model.md) that judged it; see
  [dates](dates.md#what-is-kept).
- The newsletter mail the last [Subscriptions](subscriptions.md) load found, and in one value the
  `Email` state and the ids and dates of the other mail it read, so the next load reads only new mail.
- Each login's identities with their signatures, so Write offers the From addresses and signs a
  message offline, and Settings › Signatures lists them. A load that the server answers replaces
  them; one it does not answer returns the kept ones.
- Each login's folder rules as the server last gave them, with what its server can run and the
  script's state. `KeptFolderRules` returns them only when the server cannot be reached, so the
  folders show their rules offline. Saving a rule still needs the server.

## Where it lives

`SqlMailCache` keeps the cache in one SQLite database through SQLDelight. The schema is in
`shared/src/commonMain/sqldelight/com/otusfoss/mail/core/cache/`. Every read and write runs on
`Dispatchers.IO`, and each `write {}` is one transaction, so a failed write saves nothing.
A read runs without a transaction, 500 ids to a query: on Android every transaction starts as a write,
so a read in one would wait for a sync that is saving. `SettledReads` still gives each read one moment
of the database. It counts saves, and runs a read again when one landed in the middle. After three
tries it takes a transaction.

- Android opens `otus_mail_sealed_cache.db` in the app's private databases folder. The manifest
  sets `allowBackup="false"` and its backup and data extraction rules exclude every domain, so
  neither cloud backup nor device transfer copies the file.
- iOS opens `otus_mail_sealed_cache.db` in `Application Support/cache`, which is marked to stay
  out of backups. iOS does not empty that folder when space runs low, so the mail kept for offline
  use stays.
- Tests, previews, and any platform without a driver use `InMemoryMailCache`.

The device stores beside the cache, such as the outbox, waiting mail and contact changes, folder
settings, and the newsletters the user left (account, list or sender, and when), use the same split. Android keeps them in shared preferences, which the backup
rules leave out. iOS keeps each in a file, Core's `FileMapStore`, in `Application Support/stores`.
That folder is marked to stay out of backups and its files take the protection class
`NSFileProtectionCompleteUntilFirstUserAuthentication`.

User defaults go into backups, so on iOS the same folder also holds the list of logins and the Mail
behavior, which names senders, the user's own addresses, folders, and views. Neither is sealed, as
on Android. Only plain choices, such as the theme, the font, and the date format, stay in user
defaults.

## Encryption

The cache and the device stores are encrypted on the device, on top of each platform's app-private
storage. Core's `TextCipher` (`com.otusfoss.core:storage`) seals each text, and seals bytes, such
as the relay route's cached images, with the same key and no text in between. One cipher per process
serves the cache, every store, and the image cache.

- `SealedMailCache` wraps the database's cache. It seals every object's JSON and every named value
  before it is written, and opens them when they are read. Logins, kinds, ids, and received times
  stay readable, because the database finds and trims rows by them; subjects, addresses, bodies,
  contacts, sync states, and list contents do not. Each text is tied to its login, kind, and id, so
  a row copied over another does not open. A list's rows are opened and decoded in chunks that run
  in parallel, off the UI thread (`mapInParallel`). A write is sealed before its transaction opens.
  `held` asks which ids have a row that opens. It opens each row once per process and then trusts
  its id, since the key stays the same, so asking about bodies does not read them each time.
- `SealedMapStore` wraps each device store: the outbox, the waiting changes and drafts,
  [reminders](reminders.md), waiting contact changes, folder settings, address pins, saved views,
  the [dates](dates.md) the user changed, removed, put away, or put in the calendar, where
  [reading ahead](dates.md#reading-ahead) stands, mail states, templates, push subscriptions, a
  sign-in that waits for the browser, and the image
  relay's queue, states, and data count, whose image addresses name the recipient to senders, and
  its unspent Privacy Pass tokens, which are written at once. A store is kept as one sealed value,
  so its keys are hidden too. The own relay's static token is a credential and lives apart, like
  login passwords: in preferences of its own sealed by a Keystore key on Android, and as a Keychain
  item on iOS.
- A queued alert button and a new push address wait in WorkManager's own database, which is not
  encrypted and keeps the input of finished work for a while. The alert's sender, subject, preview,
  code, and addresses, and the push address with its keys, are sealed inside that input. Login and
  mail ids stay readable.
- Android's `KeystoreTextCipher` uses AES-256-GCM with a random storage key. The key is kept in
  the `otus_storage_key` preferences, wrapped by a key that never leaves the Android Keystore.
- iOS's `KeychainTextCipher` uses AES-256-CBC with an HMAC-SHA-256 over the context, nonce, and
  sealed bytes, checked before anything is decrypted. Its keys are one Keychain item, on this
  device only and readable after the first unlock, like the login secrets.
- A text that does not open reads as missing: a cached row is fetched again, and a store reads as
  empty. That happens when the platform's key is lost, such as after the Keystore key was
  invalidated; what waited for the server in a store is then lost with it. While the Keystore or
  Keychain only fails to answer, as on iOS before the first unlock, the cipher uses a key for that
  process and leaves the saved one alone, and each store keeps that process's writes in memory, so
  they never replace what waited. A template or a changed date is not kept that way: saving it fails,
  as it does when the device is full.

The avatar cache and the [contact photos](#contact-photos-on-the-device) are files too, sealed and
named so that they do not tell the senders or contacts; see Core's
[avatar guide](https://github.com/otus-foss/core/blob/main/docs/avatar.md).

What is not encrypted: downloaded attachments, which are files (see below; pictures embedded in mail
are sealed), the plain settings such as the theme, the Mail behavior, and the notification preview choices, the
row ids and times named above, list names, which hold their filters, and the WebView's own HTTP
cache of remote images the user chose to load. Removing an account clears that cache on Android, also
for the other accounts, which fetch their images again when a mail shows them.

Sealing ties a value to its store or row, not to a time. Someone who can write the app's files can
put back an older sealed copy of a store, such as the outbox, and it opens. Sealing does not stop
that; it stops reading and planting values. Login secrets never go in the cache; they stay in the platform's
protected login store.

The token of the user's own image relay is a credential too and is kept the same way, apart from
the cache and the stores. Android keeps it in the `otus_relay_token` preferences, sealed with
AES-256-GCM by the Keystore key `otus.relay.token`, with the relay's origin as associated data.
iOS keeps it as one Keychain item under the service `com.otusfoss.mail.relay-token`, whose account
is the relay's origin, on this device only and readable after the first unlock. Either way it
opens only for the relay it was saved for. See [settings](settings.md#load-images-through).

A release before encryption kept the cache unsealed in `otus_mail_cache.db`. The first start
deletes that file, on iOS from Caches, and sync fills the sealed cache again. A device store saved
before encryption is taken in and sealed when it is built on the first start with a key, which is
the start that makes the Keystore or Keychain key; the app builds every sealed store then. On any
later start an unsealed store reads as empty, so a store planted in the app's files is never used.

## Attachments on the device

Attachments are files on disk, not cache rows. `AttachmentCache` in `feature/read/data` streams
each one from the account's `downloadUrl` (RFC 8620, section 6.2) through Core's
`JmapConnection.downloadStream`, which hands over 64 KiB pieces as they arrive. No piece outlives
its write, so a file of any size downloads without the JMAP client's 16 MiB response limit. A
server that sends more than the size the message gives for the part, its decoded size (RFC 8621,
section 4.1.4), is stopped, and one that sends less gave a file that is not whole, which is not
stored. The size comes from the same server, so a write also stops while 128 MiB of the disk are
still free. A part whose size the server gives as 0
or leaves out is stopped at the 256 MiB budget for unkept files. The Read view skips
the thumbnail of an image without a size, so a thumbnail never downloads more than 2 MiB.

- `core/files/DownloadFolder` is the contract, and `FileDownloadFolder` keeps it on disk on both
  platforms through kotlinx-io; each platform adds only file times, its folder setup, and which
  errors mean the disk failed. A file lives in `<group>/<id>/` under its own name, so the app that opens it sees that name. The group is the SHA-256 of the login id and
  the id the SHA-256 of the blob id and file name, so names from the sender never become paths.
- While a file downloads, its bytes go to a `.partial` file that nothing else reads. A cancel, a full
  disk, or a server that sends too much deletes it and keeps any earlier copy. One file
  downloads once at a time, so a thumbnail and an Open of one file share one download.
- A thumbnail decodes from the file through Core's `decodeImageFile`, sampled down. On Android a
  large photo is never in memory whole; iOS reads it into memory first. No picture shows when the
  file is gone by then; the next visit tries again.
- When the connection breaks, `.partial` becomes `.interrupted`, and the next try in the same process
  asks only for the rest; see `downloadStream` in Core's `docs/jmap.md`. The user's tap starts that
  try, or the thumbnail load when an image's page shows again. Nothing opens, counts, or lists an
  `.interrupted` file. It continues only when the server says the rest belongs to a file of exactly
  the size the message gives, so a part without a size never does. Removing the file or the account
  deletes it.
- The Read view shows a sticky toast with the share received, such as "Downloading report.pdf ·
  42%", once bytes arrive. Its Cancel stops the download. A file that arrives after the user left the
  message does not open over what they do now: a "Downloaded report.pdf" toast offers **Open**
  instead. After a file opens, its toast offers
  **Keep offline**, or **Remove** for a kept file, and a kept file's row says "Offline" after its
  size.
- Android keeps the folder in `files/attachments`, in the app's private files, which the backup
  and data extraction rules leave out like the rest. Open lends the file itself, read-only,
  through the `FileProvider` path `attachments/`; Save streams a copy into Downloads.
- iOS keeps it in `Application Support/attachments`, which iOS does not empty when space runs low.
  The folder is marked to stay out of backups, and its files take the protection class
  `NSFileProtectionCompleteUntilFirstUserAuthentication`, the same as the login Keychain items.
- Tests, previews, and any platform without a folder use `InMemoryDownloadFolder`.

The files are not encrypted beyond the platform's own storage protection.

### Embedded pictures

The pictures a mail shows by `cid:` are kept in the same folder after their first download, so the
mail opens again without a request, also offline. A blob never changes, so nothing refreshes them.
`EmbeddedPictures` in `feature/read/data` keeps them:

- The group is the login's, like an attachment's, so removing the account deletes them and the
  Storage page counts them under **Attachments**. The id is `picture-` and the SHA-256 of the mail
  account id and the blob id. The cache saves that account id with the bodies, so an open without a
  session finds the pictures. A saved draft's own pictures are kept the same way, by the login id
  in place of the account id, once Write has drawn them.
- No other app opens them, so each is sealed with the device storage cipher and tied to its key. A
  cut, changed, or moved file does not open; it reads as missing and is downloaded again. While the
  cipher's key lasts only this process, none is saved.
- They share the attachments' budget and 7 days without use, but go before any attachment, so they
  never push one out. A picture that does not fit is downloaded at each open.
- A full disk keeps no picture and the mail still shows it. A save cut short by an account removal
  deletes its file.
- Up to four download at once, or fewer when the server's `maxConcurrentRequests` is lower. Which
  ones show does not depend on which arrives first: they count against the document's limits in the
  order of the mail's parts.

The [date model](date-model.md#the-switch-and-the-file) is one file in a `DownloadFolder` of its
own, `date-model` beside `attachments` on both platforms. It holds nothing of the user's mail and
belongs to no account, so removing an account leaves it.

## Remote images on the device

When images load through a relay (Settings › Privacy › **Load images through**), the images of
new mail are downloaded at sync and kept on the device, so the message view shows them with its
networking off. `RemoteImageCache` in `core/remoteimages/domain` is the contract and
`FileRemoteImageCache` keeps it on disk through kotlinx-io.

- An image is one file, `<group>/<id>`: the group is the SHA-256 of the login id and the id the
  SHA-256 of the image address, so no address becomes a path. Like every stored name, the hashes
  are unsalted: someone who can list the app's files and guesses an address can tell it is kept.
- Each file is sealed with the device storage cipher's byte sealing (see Encryption above): one
  byte naming the image type, then the image's bytes as they are, with no text in between, so a
  file takes only a few dozen bytes more than its image. The sealing is tied to both names, so a
  file copied over another, or into another login's folder, does not open. A file that does not
  open reads as missing and is deleted, unless the cipher's key lasts only this process; a cipher
  that throws reads as missing and deletes nothing. A file larger than any sealed image could be is
  deleted without being read.
- Writes are sealed first, then go to a temporary file and are moved into place. A temporary file
  an earlier process left goes at the next trim.
- All logins share a 500 MB budget, counted as the sealed files' size on disk. After a write that
  goes over, the least recently used images go first until they take 90% of it; a read counts as a
  use, recorded as the file's modification time. The image just written always stays.
- Removing an account must call `forget`, which deletes the login's folder, entry by entry, and
  returns false when some file stayed, so the caller can try again. From then on, for the rest of
  the process, the login reads as empty and keeps nothing, even if the same login is added again.
  A removal that stops while the login stays saved lifts this with `restore`.
  Each write also asks whether the login still exists, under the same lock as `forget`, so a
  download that finishes after the removal cannot bring the folder back, even after a restart.
  `forgetAllBut` deletes the folders of logins that no longer exist, reading the saved logins under
  the same lock as the writes, so a login saved meanwhile keeps its folder. Mail calls it at each
  start, off the main thread, without building the relay route. It deletes nothing when the saved
  logins cannot be read, or when none is saved, since an empty list may be a store that could not
  be read.
- Android keeps the folder in `files/remote-images`, which the backup and data extraction rules
  leave out like the rest, and also name, for cloud backups and device transfers alike. iOS keeps
  it in `Application Support/remote-images`. Before the first write of each process, and whenever
  the folder is gone, it is marked again to stay out of backups and given the protection class
  `NSFileProtectionCompleteUntilFirstUserAuthentication`, which its files take; a folder that
  cannot be marked, or a file where it belongs, keeps no image.
- Tests, previews, and any platform without a folder use `InMemoryRemoteImageCache`.

## Contact photos on the device

Servers such as Stalwart give a contact's photo as a blob. `ContactPhotoStore` in
`feature/contacts/data` keeps up to 1,000 of them, 128 MB in all, in a `FileAvatarStore` of their
own, `contact-photos-v1` in the app's private cache folder on both platforms. Sender avatars have
another folder and other limits, so neither pushes the other out. Backups leave cache folders out,
and the system may empty them when space runs low; the photos are then downloaded again.

- A photo is kept by login, account, and blob id. A changed photo has a new blob id, and a blob's
  bytes never change (RFC 8620, section 6), so a kept photo needs no check with the server.
- Each contact sync drops the photos of cards that changed theirs or are gone. Past a limit, the
  photos already kept stay, and only those that do not fit are downloaded again at the next start.
- A download that fails or drops keeps nothing. A disk that is full keeps nothing either, and the
  photo still shows.
- Removing an account deletes its photos, and a download that ends after that is not kept.
- While the cipher's key lasts only this process, no photo is kept.

## Following the server

Each refresh brings the cache up to date with as little as the server allows:

- `Email/changes` and `Thread/changes` name the emails and threads that changed. A cached email is
  only asked for its keywords, mailboxes and thread, a cached thread is read again.
- `Mailbox/changes` patches the cached mailboxes from the saved `Mailbox` state, and a `Mailbox/get`
  of only the created and updated ones fills them in. Without a saved state, or when the server
  cannot follow the changes, one `Mailbox/get` reads them all.
- A list whose `Email/query` said `canCalculateChanges` keeps its query state. The next refresh
  asks `Email/queryChanges` (RFC 8620, section 5.6) up to the list's last row and splices the
  removed and added ids into it. A list without a state, one whose changes the server refuses, or
  one left with less than a page while the server has more, runs `Email/query` again.
- A saved list keeps every id it ever loaded, but each process starts it with its first page
  (`ListLengths`), so a start or refresh reads only the rows on show. Mail that is new to the list is
  fetched wherever it stands in it. Scrolling adds the older ids from the device: one page, up to
  four pages, then all of them, and stops at the first row whose mail the device lacks.
- When `Email/query` ran again for fewer rows than the list holds, the older ids stay behind the new
  ones without a query state. If none of the new rows was in the saved list, or the server can follow
  the list from now on, the refresh asks once for as many ids as the device had. Otherwise the list
  asks the server for its next page first and uses the device's rows only when that fails.
- Contacts follow `AddressBook/changes` and `ContactCard/changes` (RFC 9610, sections 2.2 and 3.2)
  per account, in one request with `/get`s of what they name. Without saved states, or when the
  server refuses the changes, such as with `cannotCalculateChanges`, or has more than a page of
  them, the account's books and cards are read again. Only books and cards that differ are
  written. The Contacts page shows the cached cards before the first load ends, and a login whose
  server does not answer keeps showing them.
- A full refresh saves its time under `synced:at`. When an account cannot load, the inbox notice
  adds when its mail was last updated, such as "Last updated 14:32".

## Changes waiting for the server

Marks and moves go through `EmailChangeQueue`. Each change is saved by login and email before it
is sent, shows in the cache at once, and counts as made. A later change of the same email merges
into the waiting patch. The patches only set or remove keys, so sending one twice changes nothing
more.

- The waiting changes go to the server before each refresh, and after it they show again on top
  of what the server sent. A refresh holds the login's queue lock while it runs, so a mark made
  meanwhile waits for it and a confirmed mark never shows reverted.
- After a failure, the queue wakes the background job and asks it to retry only when the network or
  a temporary or unclear server problem was at fault. A rejected sign-in, a missing secret, or a
  read-only account (`accountReadOnly`, RFC 8620, section 3.6.2) keeps its changes waiting for the
  next refresh without retrying in the background.
- The mark a send gives the message it answers, and the moves of "Move the N already here", go
  through the queue too.
- A change the server refuses is dropped, and its email leaves the cache, so the next refresh reads
  it again. Only a missing connection, a sign-in or read-only block, or a server that asks to be
  tried later (`serverUnavailable`, HTTP 408, 429, or 502 to 504, a `maxConcurrentRequests`
  limit, `rateLimit` on one email, or a page that is not JMAP, such as a captive portal's) keeps
  the queue waiting without counting tries. When a multi-email batch fails with another refusal
  or an unclear error (`serverFail`, `serverPartialFail`, or HTTP 500), the queue retries that
  batch one email at a time so one bad email does not block the rest. An unclear failure counts
  as a try only when the server took another change in the same flush, or answers an empty
  `Email/set`; a server that fails everything counts nothing. An email with three such tries
  leaves the queue and the cache, and two unclear failures in a row end the flush.
- A refused move that no page reported, such as one made offline, is counted by login in the
  `refused_moves` store until Mail is on screen and says so. A refused mark stays silent, and so
  does a move the user just made, which the page reports itself. Removing the account drops its
  count.
- Every login's changes share one stored value, so one lock covers each read and rewrite of it,
  and changes made on two accounts at once both stay.
- Android keeps the queue in the `otus_mail_pending_changes` shared preferences file, written at
  once, and `OutboxWorker` sends it once the network is back. iOS keeps it in a file, described
  below.
- Removing an account drops its changes once its login is deleted. A removal that fails before that
  leaves the account signed in with everything that waits. One that the app closes in the middle of
  is finished at the next start, as is a clean-up that failed. Deleting, muting, and
  newsletter cleanup still need the server at once.

A draft waits too. `DeviceDrafts` wraps the server's drafts: a save the server cannot be reached
for keeps the draft in the `waiting_drafts` store and counts as made, under a device id that starts
with `device-draft:`, which no JMAP id can. Later saves replace the waiting copy; a save, a discard,
or a send made with that id acts on the server's copy the draft replaces, if it has one. A save the
server refuses after Write closed keeps the draft the same way.

- The Drafts list shows each waiting draft as a row, in place of the copy it replaces, and opens
  it from the device. Deleting it drops it. It is in no folder yet, so it cannot be moved, and
  other changes, such as a flag, do nothing on it: the change queue never takes a device id.
- A discard or delete the server cannot be reached for waits too, as a discarded entry that names
  the server's copy to destroy. The lists hide that copy meanwhile.
- Each inbox load first sends the login's waiting drafts and discards to the server, oldest first,
  and the background job that sends the outbox does the same once the network is back. When a load
  stores or discards a waiting draft, it refreshes the Drafts list in the same sync so the cached
  Drafts list shows the new copy. A draft
  the server refuses stays on the device for the next try, and does not make the job run again.
  Each login's saves and flushes take turns; lists never wait for them.
- While Write is open on a draft that waits, the page says so. Once the server has the draft, a
  page that still holds its device id replaces that server copy instead of adding another; this is
  remembered for the life of the process.
- Files attached while offline are not uploaded, so they are not part of the waiting draft; Write
  tells the user when it keeps a draft on the device without those files.
- Removing an account drops its waiting drafts in the same way, after a question that
  [counts them](compose.md#outbox).
- Each id a draft gets is told to a `DraftFollower`, so its [reminder](reminders.md) stays with it.

Folder renames, moves, and new orders wait in `JmapFolderRepository`, in the `pending_folders`
store, each as the `Mailbox/set` update it would have sent; see [folders](folders.md#folders).
A server that cannot be reached or asks to be tried later (HTTP 408, 429, 502 to 504), a page
that is not JMAP, such as a captive portal's, or a sign-in the user must fix keeps a change
waiting, as does a `maxConcurrentRequests` limit. An answer that says nothing clear, such as
HTTP 500 or `serverFail`, keeps it for three tries in a process. A refusal drops it, and so does
the third unclear failure; either way the next load reads every folder again. Removing an account drops them
once its login is deleted.

Contact changes wait in `ContactSync` the same way. A new card is kept as sent before it goes.
When that request gets no answer, the server may have stored the card anyway, so the next try
first looks in the book for a card with its uid (`ContactCard/query`, RFC 9610, section 3.3),
leaving out cards that other waiting changes are about. When it finds one, it updates that card
with any change made since instead of creating a second card.

New cards for one book that follow each other in the queue share a `ContactCard/set`, and so do
deletes in one account. A request holds at most 250 changes, the server's `maxObjectsInSet`, and
200 kB or the server's `maxSizeRequest`, so a slow connection can finish it within the 30 seconds a
request has. The queue is saved before each batch, and each card gets its own answer. When an
answer is lost, one query looks for all of the batch's cards by uid, and the missing ones go
again, one at a time. A server that cannot answer that query in full is asked for one card at a time. A
batch that fails or is refused as a whole says nothing about its cards, so they go one at a time
for the rest of that flush, and the failure counts as a try for none of them.

Only a missing connection or sign-in, a server that asks to be tried later (HTTP 408, 429,
502 to 504, or a `maxConcurrentRequests` limit), or a page that is not JMAP makes the contact
queue wait. A method error, a `SetError` such as a
`ContactCard/set` `notCreated`, or another 4xx request problem refuses that change alone: it is
set aside as not saved and the queue goes on. An answer that says neither, such as HTTP 500,
passes that card over for the rest of the flush, together with the
changes that need it, and sets it aside after three tries. Two such failures in a row, of a card
or a batch, end the flush, since then the server looks at fault. Tries and refusals live in memory,
so a restart sends set-aside changes again, and so does saving the card with other contents. A
refused change of a card that was deleted elsewhere still shows, as the only copy left of it. The
contact's page says **Not saved** with the reason. For a refused edit of a card the server has,
**Discard change** asks first, then drops the edit and shows the server's card; a refused new card
has Delete for that. Removing an account drops its waiting changes and the changes that wait for
them, so an unsaved merge never deletes the card it was to replace; deleting an unsent merged card
keeps those cards too. A contact load that runs while the accounts change is dropped and starts over.

A merge that removes the other cards first names the merged card in their groups. Each group change
waits for the one before it, and the removals for the last, so a refused change keeps the cards. A
merged card saved as a new one gets a new `uid` when its account holds the old one. A group's `uid`
names the card of the group's own account, and one of another account only when that has none.

An import keeps each card's file `UID` unless the target account already holds it in any book,
or an earlier card of the same file has it; then, or when the card has none, the card gets a new
`urn:uuid:` uid. A server may allow a uid once per account, and RFC 9610 lets one card belong to
several books, so a second card with the same uid is refused. A file card with the uid of a card
already in the target book counts as that card, like a matching address. The preview lists every
address of each card under its name, in file order; for a card that Merge adds to another, the
addresses that card lacks come first.

## Retention and removal

Mail stays on the server. Settings › Mail behavior › **Storage** sets, for each account, how long the
device keeps message bodies after the server received them: 30 days, 90 days (the default), 1 year,
or everything. The choice is saved with the other Mail behavior settings under `keep_mail`, one line
per login, and only when it differs from the default. Removing the account drops it.

At each start the app removes the cached bodies, conversation emails, and Inbox categories of mail older than its account
keeps (`trimCache` in `app/MailCacheUpkeep.kt`). Choosing a shorter time does the same when the
choice sheet closes. A longer time keeps from then on and downloads nothing. Opening a trimmed
message fetches its body again, a long conversation reads its trimmed emails again, and a list that
shows a mail sorts it again.

Records of a mail's dates have times of their own, whatever an account keeps: one that only tells
of a code goes 90 days after its mail arrived, and the others five years later. The user's changes to
dates go 90 days after the last day they named, five years later for a removal, once the record of
their mail is gone too; see [dates](dates.md#how-long). A list that finds the server no longer has a
dated mail removes its record, body, and conversation email. A conversation that finds an email gone
removes it too.

What a trim leaves:

- Every other kind: mailboxes, list rows, threads, contacts, and sync states stay until sync
  replaces or destroys them, so lists still open offline.
- Mail without a received time, and mail dated in the future, since neither is known to be old.
- The body of a mail with a file the user keeps offline, since the file opens only from its mail.
  It goes at the next trim after the file is removed.
- The bodies of an account with such files while the cipher's key lasts only this process, since
  what they hold cannot be read then.
- The bodies a list saves ahead for its first 20 rows, even when they are older. They come back
  when that list loads, and go again at the next trim.

The same start-up trim, `AttachmentRetention.trim`, deletes `.partial` and `.interrupted` files that
an earlier process left, and downloaded attachments that are not kept offline and were last used
more than 7 days ago. Opening or finding a file counts as a use. After each download, also one that
broke off, unkept files and `.interrupted` ones go, least recently used first, while together they
take more than 256 MB, and embedded pictures before any attachment; the file just downloaded always
stays. Files the user keeps offline are never trimmed: they stay through restarts until the user
removes them or removes the account.

Removing an account calls `MailCache.forget`, which deletes every object and value of that login,
`AttachmentRetention.forget`, which deletes every downloaded file of that login, kept or not, and
`ContactPhotoStore`, which deletes its contact photos, before the login itself goes. Removal also
cancels in-flight cache work for that account.
Each operation uses an account generation, so an old request cannot repopulate the cache after
removal or write into a later connection with the same login ID. Reconnecting a login only
starts a new generation and keeps its cached mail.

The sealed `removals` store names the accounts whose removal is under way, and the next start
finishes one that the app did not live to finish; see Core's
[shared features](https://github.com/otus-foss/core/blob/main/docs/shared-features.md).

If credential deletion or its preceding cleanup fails, the retained login can start new cache
operations again. Requests from before the attempted removal remain canceled and cannot write
into the restored account generation. A completed removal stays inactive.

## What Storage counts

The page shows each account's **Mail** and **Attachments**, measured off the main thread when it
opens and after a trim (`storageUse` in `app/MailStorage.kt`). A count that fails, also because the
saved logins cannot be read, keeps the sizes shown before.

- **Mail** is the bytes of the account's cached objects and values as they are stored, which is
  sealed, plus its relay images.
- **Attachments** is the size of its downloaded files, kept or not, and of its embedded pictures. How
  long mail stays does not change them; they follow the rules above.

The database file itself does not shrink when rows go: SQLite keeps the free pages and fills them
again. So the page adds up the stored rows instead, which falls as soon as they are removed. The
count leaves out keys, indexes, free pages, and the small device stores, so Android's own app size
reads higher.

## Storage failures

SQLite disk-full, I/O, corruption, permission, read-only, and lock errors become
`CacheStorageException`. Cancellation and programming errors propagate unchanged. App wiring
switches a disk cache with a permanent failure to an empty memory cache for the rest of the
process. Reads then act as cache misses, and server sync fills the memory cache. The database is
retried after restart.

`SQLITE_BUSY` and `SQLITE_LOCKED` mean another connection holds the database, so they are marked
transient. A transient error fails only that operation, and callers handle it like any other
cache error. The next operation uses the disk cache again.

A download folder that cannot write, such as on a full disk, throws `DownloadFolderException`. The
download then fails like a server failure: the file shows "Couldn't download", nothing partial
stays, and the next tap tries again. Account removal reports an account-storage error when it
cannot delete the login's files.

A failed inbox write raises the existing recoverable storage error so the loaded list stays on
screen until retry. Fresh message bodies and folder lists still open when saving their local copy
fails. Confirmed server mutations remain successful even if their cache patch fails. Account
removal always attempts disk cleanup and reports an account-storage error if that cleanup fails.
