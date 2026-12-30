# Compose

The compose page writes a new message, a reply, a reply to all, or a forward. It saves drafts to
the account's Drafts folder and sends them through JMAP `EmailSubmission/set`.

## Implemented

### Starting a draft

`ComposeRequest` names what the draft starts from, and `startDraft` builds it:

- **New message** starts blank, in the account the request names or else the first account.
- **A `mailto:` link** starts a new message filled in from the link (RFC 6068): `mailtoRequest`
  puts the addresses before `?` and in `to` fields in To, reads `cc`, `bcc`, `subject`, and
  `body`, and decodes percent-escaped UTF-8. A `+` stays a plus sign, as the RFC says, and the
  body's CRLF line breaks become plain ones. Repeated address fields add up; the first subject and
  body count. Other fields, such as `from` or `in-reply-to`, are left out, as section 6 advises.
  On Android, Mail handles `mailto:` VIEW and SENDTO intents. Apps often send a bare `mailto:` with
  the addresses, subject, and text in `EXTRA_EMAIL`, `EXTRA_CC`, `EXTRA_BCC`, `EXTRA_SUBJECT`, and
  `EXTRA_TEXT`; those fill in what the link leaves out. The draft opens over the inbox in Mail's
  own task, so Back returns to the inbox, not to the app that sent the link.
- **Reply** goes to the original's Reply-To addresses when present, otherwise its sender. A
  Reply-To that uses the sender's name with another address is named by that address. The subject gets "Re: " unless it already starts with
  "Re:" in any case. `inReplyTo` holds the original's Message-ID, and `references` holds its
  References followed by its Message-ID, so the reply stays in the thread. Most pages of a
  [long conversation](jmap.md#a-conversation) do not know their References. `unreadReferences` then
  names the original, and `OriginalReferences` adds them when the reply is saved or sent, from the
  original's body on the device or else from the server. While neither answers, the reply waits on
  the device or in the outbox, and nothing is stored with short References. The body starts
  empty. The quote, kept apart from it in `Draft.quote`, is "On <date>, <name> wrote:" and the
  original with each line quoted by "> ". The original is the text the reader sees: of a mail with
  HTML that HTML's [visible text](jmap.md), of another its plain text. A forward and **Whole thread**
  quote the same. When only the start of the original was loaded, the
  quote ends with "> [The rest of the original message is not included.]".
- **Resume** opens a draft again as it was, such as after Undo on a discarded one, and counts as
  written, so it saves. Two kinds of Resume behave differently. A saved draft opened from a list
  (see [Opening a saved draft](#opening-a-saved-draft)) is its stored copy, so leaving Write
  without a change saves nothing. An edit of a scheduled mail (see
  [Scheduled folder](#scheduled-folder)) never saves.
- **Reply all** also adds the original's To recipients to To and its Cc recipients to Cc. It
  leaves out the account's sign-in address and the sending addresses from `Identity/get`, and the
  addresses the mail [reached you by](#aliases-and-forwards), and lists each address once. A reply
  to mail the account sent goes to that mail's recipients. A
  draft opened before the sending addresses are known is addressed again once they are, unless the
  recipients changed.
- **Forward** gets "Fwd: " unless the subject already starts with "Fwd:" or "Fw:". The quote
  holds a "Forwarded message" block with From, Date, Subject, To, and Cc when present, then the
  original text, which ends with the same note when only its start was loaded. It carries the
  original's files; see [Forwarded files](#forwarded-files).

### Sending from

The From pill offers the identities of every account (RFC 8621, `Identity/get`). Once every account
has identities kept on the device, Write shows those at once and the server's when they come. An
identity the server renamed takes its new name, and an address the user chose stays, also when the
server gave its identity a new id. When that address is gone, another one of the same account takes
its place, never one of another account. An answer that comes after the page closed changes
nothing, except that the first one still gives a draft without a From address one of its own
account. A reply or
forward is sent from the address the original went to, and a follow-up from the one that sent it.
While the original's account has addresses, only those count, since another account that lists the
address would take the reply to its own server. A new message from one account's inbox comes from
that account. A new message from all accounts comes from the address used last, which Mail keeps in
its behavior settings as `recentFrom`, unless two accounts list it. Otherwise the account's first
identity is used. When the account's server gives no answer and none of its addresses are kept, a
draft that belongs to it waits without a From address rather than taking another account's.

A catch-all identity, such as `*@example.org`, is not offered as it is. It sends as the addresses
under it that the original went to, that the account signs in with, or that were used last.
Choosing
an identity of another account moves the draft: the next save stores it in that account's
Drafts before deleting the old account's copy. A file only the server holds can be named by the
copy it is in, so the old copy stays until a stored copy in the new account has the draft's files.
Another client may send that copy meanwhile, so Mail deletes or replaces it only while the server
says it is still a draft. If it cannot say, the next save adds a copy beside it. If the destination
save fails, the old copy remains. A save already running finishes before the move, so
the latest saved copy is retained. Undo can reopen unsaved edits with an older saved copy ID. The
first save after reopening persists those edits; later saves skip content already saved by that
compose session.

### Aliases and forwards

Mail can reach you by an address that is not one of your identities. Inbox rows ask for the headers
that say so, and only the topmost of each counts, which your server wrote.

- `Delivered-To` is your own mailbox. A reply or forward is sent from it when no identity is in To
  or Cc, and Reply all leaves it out.
- `X-Original-To` is the address the sender wrote before your server expanded it. It can pick the
  From address, but it stays on Reply all, since it can be a list.
- A forwarding alias is one of another service's, such as SimpleLogin, addy.io or DuckDuckGo,
  which sends the mail on with a reverse alias as the sender and keeps the alias in To. Reply all
  leaves the alias out, so the reply goes to the reverse alias alone, and the alias never sends
  it, since the service accepts a reply from your mailbox only. A forward keeps its reply even when
  it has `List-Unsubscribe`, which a service can add to every mail.

A forwarding alias is recognized in two ways, and only when your server passed DMARC for the
sender's domain, since any sender can write either:

- The reverse alias in From or Reply-To spells an address in To or Cc on the sender's domain,
  as `shop+ann=example.com@alias.example` (addy.io) or `ann_at_example.com_shop@duck.com`
  (DuckDuckGo) do.
- `X-SimpleLogin-Envelope-To` on a `X-SimpleLogin-Type: Forward` mail names it, for a sender on
  `simplelogin.co` or on the alias's own domain.

A service that does neither is not recognized, nor is a self-hosted SimpleLogin that puts reverse
aliases on a third domain. A service that puts your mailbox in To, as Firefox Relay does, needs no
recognition.

An identity can carry a Bcc (RFC 8621, section 6). A new message, reply, reply all, follow-up, or
forward starts with it in the Bcc line, which is open so it shows before Send. Another From address
takes out what the last one filled in and puts in its own, and keeps what the user added. An address
the user removed does not come back while From stays the same. The filled-in Bcc is not something the
user wrote: leaving the page saves no draft for it, and it alone does not enable Send. A saved draft,
a scheduled mail, and a page brought back, such as by Undo, keep their own Bcc.

### The page

`ComposeScreen` follows the "Write" boards. It opens over the page it came from, and Back or the
chevron returns there. The floating panel shows the title, **New message**, **Reply**,
**Reply all**, **Follow up**, or **Forward**. Below it are the Send-from pill, **+** until the Cc line shows,
and ⋯. A long address fades out, so that both buttons stay in view.

Dragging the panel down, or tapping the line above the bar, grows it over the mail (`ComposeDetails`).
It then names everyone the mail goes to, and shows its files, send time, and reminder. A row shows only
when the mail has something for it. A person leads back to their line, the files to where they are
under the text, and the two times open their sheets. The mail stays where it is, dimmed, and Back or a
tap on it brings the panel back. The bar stays bright, so the user can send from there.

- The Send-from pill, while there is an address other than the current one, opens a dropdown with
  **Recent**, the last two addresses used, and then one section per account. An address that two
  accounts list is not under Recent, which names no account. It has a search field once there are
  eight or more addresses. The current address has a `bgRegular` fill without a checkmark.
- **To**, then **Cc** and **Bcc** while shown, hold recipient chips. A comma, a semicolon, Next,
  or leaving the line turns typed addresses into chips. Text that is not an address turns red once
  the user leaves the line, with "Finish this address to send" below it, and Send is disabled until
  it is an address or gone, so no message goes without a person the user meant. Send turns the text
  of a line that still has the cursor into chips too. Tapping a chip puts it back
  into the text to edit, with the cursor behind it, and Backspace in an empty line removes the
  last chip. A save counts an address that is still text, so a draft closed while one is being
  edited keeps it. Typing two or more characters suggests people from JMAP contacts and from the From
  and To of the account's newest matching mail outside Trash and Spam (`JmapAddressBook`). Write loads both lists when it
  opens, so the first letters find people at once. Lists older than five minutes still answer
  while new ones load. The suggestions end above the formatting bar and scroll. With a hardware
  keyboard, the arrow keys mark one, Enter or Tab adds it, and Escape closes the list. The people
  lines of the inbox filter take the same keys.
- **Subject** shows a "Subject" placeholder.
- The body is formatted text (`RichTextBody`), with "Write your message" while it is empty.
- A forward ends with the original behind a "Forwarded message" chip. Tapping it shows the
  quoted text.
- A reply, follow-up, or reply all shows its thread above the bar while the keyboard is down.
  `JmapThreadHistory` loads it in one request: the original's `threadId` (`Email/get`), the
  thread's mail (`Thread/get`), and each message's sender, date, and preview (`Email/get`), all
  by result reference. Drafts and anything newer than the original are left out, newest first.
  Up to three messages show as rows with avatar, name, and date, such as "11 Oct". A longer
  thread folds into one row: stacked avatars, "5 earlier messages", and "Latest: Grace Hopper,
  11 Oct". Until the thread loads, or if it fails, the original alone shows.
- Tapping the thread opens **Earlier in this thread**: each message with its sender, date, and
  preview, then **Quote in your reply** with **Whole thread**, **Latest only**, and **None**.
  Whole thread, the default, quotes all the text the original shows. Latest only quotes its text up
  to the first quoted line or "On … wrote:" or "Original message" marker. None sends no quote.
- To, Cc, and Bcc fold into one line while the cursor is elsewhere, such as "Grace, Ada and 3
  others" with "1 in Bcc" after it. Tapping it shows every line, and going on to the subject or the
  text folds them again. A draft without people, or with an unfinished address, keeps its lines.

The ⋯ menu holds **Add Bcc**, which turns into **Remove Bcc** and then clears Bcc, **Templates**,
which opens the [Templates](#templates) sheet, and **Discard draft**. Once something is written it
also holds **Remind me**; see [Reminders](reminders.md). A new message or forward starts with the
cursor in To; a reply starts with nothing focused.

### Bottom bar

With the keyboard down, the bar uses the **Compose** layout: Attach and Discard, with Send as the
main button. In Fixed mode it shows the shared layout, and every action except Send and Discard
is disabled there. Attach picks files; it is disabled where the platform has no picker, which
is iOS for now. Send is enabled once the draft has a From address, at least one recipient, also one
still typed in its line, and every attached file uploaded to its account. A chosen send time that
the From account cannot hold, as after switching accounts, disables Send until it is changed, from
the line above the bar or the panel's **Send later** row. The main button reads "Send" over the recipient's first
name, with their avatar at the start. For several it shows the first two avatars and a count, such as
"4 people". Accessibility services read it as "Send, to Grace Hopper".

With the keyboard up, the formatting row replaces the bar: Attach, then Bold, Italic, Bulleted
list, Numbered list, Link, and Clear formatting, with a round Send beside the row. Attach stays in
place. When the formats do not fit after it, they scroll sideways and fade out at both ends. Link asks for a web address, or removes the link the cursor
is in.

The row needs the on-screen keyboard. A hardware keyboard formats with Ctrl or Cmd and B (bold), I
(italic), K (link), Shift+8 (bulleted list), Shift+7 (numbered list), or backslash (clear formatting).
The signature and template editors take the same keys.

While text is selected, the row shows only Bold, Italic, Link, and Clear formatting, next to Send.
Attach and the two list buttons shrink away, and the formats scroll back to their
start. They return once the selection ends. Clear formatting removes bold, italic, and links from
the whole selection, even where only part of it has them, and the list from its line.

`BarMorph` turns one bar into the other as the keyboard starts to move: the parts take the other
bar's height, then its width, with the content blurred while the width changes.

One line can stand above the bar while the keyboard is down (`ComposeBarLines`). While there is no
address to send from because an account could not be asked for its addresses, it says "Couldn't load
your addresses" with **Retry**, which asks every account again; the line leaves while that runs.
Otherwise, while the chosen send time is further ahead than the From account holds mail, it says
"This account can't send that late" with **Change time**, which opens the Send later sheet, or with
**Remove time** where the account cannot schedule at all. There is no line while that limit loads,
nor when the account could not be asked for it, as offline: Send stays on, and the send says "Will
schedule when online" with **Retry**.
Otherwise it names the first file that keeps the mail from going out, "Budget.xlsx couldn't upload" with **Retry** or "Video.mov is too
large" with **Remove**. Otherwise it shows once a reminder is set, "3 files, reminds Fri Nov 6" or
"Reminds Fri Nov 6 if no reply", and opens the panel. While the keyboard hides the line, screen
readers still hear why a file keeps the mail from going out.

Send without a subject asks first: **Send** or **Add subject**, which puts the cursor in Subject.

Send also asks when the text promises a file and the draft has none: "You wrote “anbei”, but no file
is attached." **Attach file** opens the picker, and the next Send goes through once the file is
uploaded. **Send anyway** sends the mail as it is. Back or a tap outside returns to the draft.
Without a file picker, as on iOS for now, the dialog offers **Send anyway** and **Cancel**. When the
subject is missing too, Write asks about that first.

`missingAttachmentMention` looks for the promise on the device, in the body and in the subject. It
skips the quote, the signature, and the subject of a reply or forward, which the user did not write.
Any attached file or inline image counts as the promised one. The phrases are regular expressions,
one `AttachmentPhrases` per language: English, German, Dutch, French, Italian, Spanish, Portuguese,
Russian, Arabic, Hindi, Chinese, and Japanese. Every mail is checked against all of them, whatever
the app's language. Each language also lists lookalikes that are skipped, such as "your attachment",
"kein Anhang", or "can you attach". To add a language, write its phrases, list them in
`attachmentPhrases`, and add sentences that should and should not ask to the tests by language.

**Discard** stops saving and closes the page with a "Draft discarded" toast. Undo opens the
draft again as it was, with the text a recipient line still held and the copies it left in other
accounts. The saved copy is deleted once the toast leaves without Undo. Discard cancels attachment
work. Undo retains the picked-file handles and previews for this session,
restarts pending uploads, and can upload the files again if the account changes.

### Attachments

Attach opens the system document picker for any number of files of any type. Each file uploads
at once to the draft's account (RFC 8620, section 6.1) and shows as a chip under the body with
its name and "Uploading…", then its size. Reads and uploads run one file at a time. The reader
stops at the smaller of 20 MiB and the session's `maxSizeUpload`, including when the picker reports
an incorrect size. Settings › Privacy & security › **Photos you attach** decides whether JPEG, PNG, WebP, HEIF,
and AVIF photos attach as `PickedFile.cleaned()`: without their metadata (`withoutImageMetadata` drops
EXIF, with GPS position, capture time, and camera model, plus XMP, IPTC, comments, and trailing
data, while pixels, color profiles, and a JPEG's orientation stay; in HEIF and AVIF the EXIF and
XMP items are overwritten with zeros, so offsets and the image's rotation stay as they were) and under a random name such as
`photo-3f9a2c41.jpg`. A photo cut off part way, as by an interrupted write, loses its metadata
too and ends where its data does. So do content credentials and JFXX thumbnails. A photo the picker
names no type for is known by its first bytes. One too damaged to tell its metadata apart, an animated HEIF or AVIF, or a HEIF motion photo, says
"Couldn't upload" rather than going with it. **Ask each time**, the default, shows a sheet when photos are picked, with
**Remove details** checked; closing it removes them too. **Always remove details** and **Keep
details** attach without asking. Other files, such as GIF, attach unchanged. A file larger than this limit
says "File is too large"; any other failure says "Couldn't upload", and tapping the chip
tries again. Both turn the chip's mark and its second line red. ✕ removes a file. Choosing an identity of another account uploads every file again there,
because a blob belongs to one account. A file only the server holds, such as one of a forward or
of a reopened draft, downloads first.

A save or send puts each file uploaded to the draft's account after the body in
`multipart/mixed`, by its `blobId`, with its name and `disposition: attachment`. A file still
uploading waits for a later save. The body no longer fills the page while files follow it, so
the chips stay in view.

A picked image starts inline: it goes into the body at the cursor as `<img src="cid:…">` and
shows there as a preview, as wide as the text, without a chip. "Uploading…" shows over its corner,
and an upload failure takes the picture's place. Tapping it gives it an outline and a corner handle, and the
bottom bar morphs into the image bar: Small, Medium, Large, and Full, ⋯, and ✓ to finish.
Dragging the handle shows guides at each size, named under the image, and snaps to them with a
haptic tick. ⋯ opens the options above the bar: **Send as file**, which takes the image out of the body and gives it a chip,
**Description**, its `alt` text, **Replace**, which picks another image for the same spot and
size, **Remove image**, and Retry after a failed upload. A file image's chip offers **Show in
message**, which puts it back at the cursor. When that image's upload failed, a tap on the chip retries and a long
press opens **Retry upload** and **Show in message**. The width and description go into the `<img>`
tag. Deleting the image with Backspace right after it removes the file too.

The signature editor uses the same image bar, with Small, Medium, and Large and Remove image. A save or send puts each inline image beside the HTML in
`multipart/related` with its `cid` and `disposition: inline`, so the mail shows it where it
sits; the plain-text part leaves it out.

### Forwarded files

A forward starts with the original's files as chips that ✕ removes; a reply and a reply to all
start without them. The images the original shows in its body attach too, after the files, since
the quote is text and cannot show them.

The draft names the blobs the account already holds, so nothing downloads or uploads while it
stays in that account (RFC 8621, section 4.6). The upload limit counts only when the draft moves
to another account. When the account has no address to send from, Write picks one of another account,
and the files stay where they are until the user picks an address or writes something. So opening
and closing a forward copies no mail to another account. Moving back uses the first blobs again, unless a save deleted the copy in that
account; then the files upload there again. A file without a name shows as "Attachment" and is sent
without one.

Read opens a forward once the message's body has loaded. When the body cannot load, as offline
for a message never opened, the forward quotes the preview, ends with the note that the rest is
missing, and carries no files.

### Signatures

Each identity has one signature, stored on the server identity as `htmlSignature` and
`textSignature` (RFC 8621, section 6). A new message always gets the signature of its From
address; replies, reply-all, follow-ups, and forwards get it only while **Add to replies** is
on. Choosing another From address switches to that address's signature. The ⋯ menu's
**Signature** switch removes it from this draft only. The page does not show the signature; the
sent message has it after the body: in the text part after a `-- ` line, in the HTML part as its
own block.

Settings › **Signatures** lists every address by account with the start of its signature, or
"No signature". Tapping one opens the editor. Its address pill switches to another address in
place, and its header holds **Copy**, **Add image** (Android only), and **Remove signature**, which asks
first. Edits save a second after the last one and when the page closes, with `Identity/set`. A
failed save restores that identity's last acknowledged signature and says so. Saves run in order
for each identity. Copying to several identities preserves successful saves if another fails.
An editor acknowledges a change only after the server accepts it, so closing retries a failed save.

An added image is sampled during decoding, then shrunk to at most 600 px on either side. Its
encoded size must fit 50 KB: PNG when small enough, JPEG at falling quality otherwise. Mail
rejects an image that cannot fit the limit. It is stored in the signature as a `data:` URI. A selected
image has an accent outline and one corner handle that keeps its aspect ratio between 48
and 300 px and snaps to Small (96), Medium (132), or Large (200) within 6 px. A pill under
it names the preset or the pixel size while the handle moves. When a draft is saved or sent, each image is uploaded and
the HTML points at it by `cid:`, inside `multipart/related`, so the message carries it. Only the
`src` of an `<img>` element changes: text that looks like a `data:` URI, as in a quote, and an
image whose data is not valid base64 stay as written. Saving and sending each remember an image's upload for 30 minutes,
up to 16 images, and reuse it, so typing does not upload the signature's images at every save.
The server keeps an upload that nothing uses yet for at least an hour (RFC 8620, section 6.1).

**Copy signature** copies from one other address, which needs a signature, to this one, or from
this one to several others, and shows "Signature copied". It copies what the editor shows, which is
saved as the sheet opens. A signature saved while the list loads stays, even if the answer is older.

### Templates

A template is a named piece of formatted text, such as a reply the user sends often. It has no
subject, attachments, inline images, or placeholders.

The ⋯ menu's **Templates** opens a sheet with each template's name and the start of its text.
Choosing one inserts it at the cursor and leaves the cursor after it. Nothing is replaced: with a
selection, the template goes after it. At the end of a line that holds text, it starts its own
paragraph, so a template inserted after "Hi Ruby," sits below the greeting. In the middle of a
line or on an empty line it goes in as is. If the body never had focus, it goes after the last
text. One undo removes it.

**Save this text as a template** shows once the body has text. It asks for a name and saves the
body without the quote, the signature, and images. A name is taken when another template has it,
ignoring case and outer spaces.

Settings › Mail behavior › **Templates** lists the templates. The plus button and each row open
the editor, with **Name** and **Text**. Like the signature editor, it saves a second after the
last change and when the page closes. A blank or taken name is not saved: the template keeps the
name it had. Emptied text is not saved either: the template keeps the text it had. On a new template without a usable name, the first Back stays and focuses **Name**,
and the next one discards it. **Delete template** acts at once, returns to the list, and shows
"Template deleted" with Undo, which puts the template back in its place, with what the editor
showed. A save that fails says
"Couldn't save the template." under the name and keeps what was typed.

Templates are kept on the device, for every account, and stay when an account is removed.
`TemplateStore` ("templates") holds them in saved order as one value, sealed like the other
[device stores](storage.md#encryption) and left out of backups. `TemplatesState` reads and writes
it. A value that no longer reads moves to the store's `unreadable` value before anything is saved
over it.

### Saving

`ComposeState` saves the draft two seconds after the last change, and again when the page closes or
Mail pauses, as when the user leaves it. A draft nobody changed is never saved. A whole address
still being typed counts as a change, so it is saved without a comma too. Opening a saved draft from
a list while a file of it still uploads carries on in the page that attached it, so the upload
reaches that copy. Each save replaces the previous copy in Drafts and remembers the new Email id.
Saves run one at a time, so each save knows the copy it replaces. A change, closing the page, or a
discard during a save lets that save finish and keep its new id, so the next save replaces that copy
and a discard deletes it. A failed save keeps the previous copy and its id, so the next save
replaces it, and shows a notice under the panel until a later save succeeds. The notice opens and
closes its own room, so the page slides. It says why, such as no Drafts folder or no permission.
When the page has closed and the server refuses the save, the draft is kept on the device like one
written offline, so it shows in Drafts, and a "Draft saved only on this device" toast offers to
**Open** it. **Open** loads the draft as it is at that moment, as its row in Drafts does, and says
"Couldn't open draft" once it is sent or discarded. The toast leaves as soon as Write opens any
saved draft. No list shows a draft of an account without a Drafts folder, so a "Draft not saved.
This account has no Drafts folder." toast stays until **Open** brings Write back with everything
written, or it is swiped away. Each closed page says this once. When the server cannot be reached,
the draft is kept on the device instead and the save counts as made; the notice says "You're
offline. The draft is kept on this device and saves to Drafts when you're back online." When the
device cannot store that draft, the save fails and the notice says the server cannot be reached; a
closing page still hands it over to wait while Mail runs. See [changes waiting for the
server](storage.md#changes-waiting-for-the-server). Each copy gets its own Message-ID. A save that
gets no answer may still have stored its copy, so while the app runs it remembers that Message-ID,
and the next save in that account looks for it in Drafts with the `header` filter and destroys what
it finds, other than the copy it just stored. A server such as Stalwart finds nothing by a header,
so when the search is empty Mail compares the Message-ID of the newest drafts instead. A save
replaces its earlier copy only while that copy is a draft, or has only canceled submissions, so a
draft that another client sent stays. The delete names the state Mail read the copy in
(`ifInState`), so a send that happens meanwhile keeps it too.

A server may name a file by the message that holds it, as Stalwart does, so the ids Write opened a
draft with stop working once a save destroys that copy. After each save `DraftFiles` reads the ids
the files have in the new copy, and the next save, send, or download uses those. They are kept by
account while the app runs. When the server does not say them all, the older ids stay in use and the
old copy stays in Drafts beside the new one. After a restart the ids are gone, so a save or send the
server refuses with `blobNotFound` reads them from the copy it replaces: an inline image by its
Content-ID, a file by its name, type, and size. A send the server holds asks for no ids, and removes
the earlier copy only after it returned, since Undo waits for it. The ids are read once the send is
canceled and its copy is a draft again.

### Sending

Send closes the page at once and hands the draft to `OutgoingMail`. A "Sending…" toast with Undo
stays for the **Undo send** delay in Settings › Mail behavior › Writing: 5, 10, 15, or 30 seconds,
15 by default, with the toast's ring draining over that time. The toast leaves then, even where a
screen reader would get longer or the toasts are fanned out, since the mail goes. With Undo send
off, the message goes at once. The draft goes into the outbox at once, so closing Mail loses
nothing. The send then waits for any save in progress, so it knows the draft's saved copy, and
sends it through `JmapDraftSender`. The toast turns into "Sent", or into "Couldn't send" with Retry,
which stays until it is handled. Offline, it says "Will send when online" with Retry instead, since
the outbox sends it once the network is back. A send or schedule that nobody can confirm offers Open
instead of Retry.

### Outbox

`MailOutbox` keeps each message handed over for sending until its send is final on the server, so
closing the app or losing the network loses no mail. Android keeps it in the `otus_mail_outbox` shared
preferences file and writes it before the send starts; iOS keeps it in a file out of backups, as
`docs/storage.md` describes. Each message
gets its own Message-ID, `<id>@otus.mail`, which every try reuses.

- A send that got no answer may have reached the server. The sender stores the copy first and
  submits it in a second request, and the outbox keeps the copy's id and the time it was stored
  before the submission starts. Before the message goes again, `JmapSendChecker` looks that copy
  up by its id, so no search index that may lag behind decides: a submission of it that nobody
  canceled (`EmailSubmission/query` with `emailIds`, RFC 8621, section 7.3) means it went, and
  so does a copy without `$draft` whose submission the server no longer keeps. A copy that kept
  `$draft` without a submission is destroyed and the message goes again. A copy whose submissions
  were all canceled, when this device did not withdraw it, was canceled from another client: it stays
  where it is and the message leaves the outbox. With neither a copy nor
  a submission, only the user can tell. The lookup waits until 2 minutes after the copy was
  stored, so a submission the server is still working on is not taken for a missing one.
- When no copy was stored, the submission never started. A copy whose storing lost its answer is
  found with the `header` filter of `Email/query` (section 4.4.1) and destroyed, and the message
  goes again. Messages saved by an older version, which stored and submitted in one request, are
  still looked up this way: a copy without `$draft` went, so nothing goes twice. A copy that went
  is tidied up as after a send: the saved draft is deleted and the message it answered gets its
  mark.
- A server that cannot run that lookup, or refuses it with HTTP 403, leaves the message to the user: a "Couldn't confirm
  sending" toast offers to open it, at once or after the next start. A server down for now is
  asked again later.
- A failed send that may hide a lost answer, such as a gateway error, is looked up before Retry
  sends it. Only a clear refusal, such as an unknown recipient, lets Retry skip the lookup. After
  a restart the same lookup runs before the message is offered. One that went leaves the outbox,
  and "Couldn't send" shows only once the server says it did not go.
- A message the server holds for Undo stays until the hold is over, with the ids of its copy and
  its submission. Undo and the swipe that sends it at once are written to it before their request
  goes out, and Undo before anything else waits for the server. When the app closes or the server
  cannot be reached first, the next start or `OutboxWorker` finishes them from that record. A
  message taken back that the server never got, and that no page opened yet, stays in Drafts.
  When the device cannot store an Undo, such as with full storage, a "Couldn't cancel" toast with
  Retry says so and the message still goes.
- A refused message stays too. An error the server gives for this one message counts as a refusal
  whatever its type, unless it names trouble of the server itself, such as `serverFail`. After a restart a "Couldn't send" toast offers to open it, and
  opening it keeps it on the device as a draft and takes it out of the outbox once its page shows.
  A scheduled time still ahead stays with it. A message that an app start or the
  background job tried and the server refused had no toast of its own, so it is offered the same
  way the next time Mail opens, also in the process that job left running. A send or lookup that fails in an
  unexpected way, rather than with an answer from the server, counts as a server problem or an
  unconfirmed send, so the message waits for the user instead of stopping the app at every start.
- On Android, `OutboxWorker` runs the outbox 30 seconds after a message is due, and again once the
  network is back after a lost connection. So a message the device held for Undo still goes if
  the app closed during the window. The app sends due messages when it starts too.
- Removing an account drops its messages, with the toasts about them, also one handed over while
  the removal ran. The question before it says how
  many messages only this device holds: those still to be sent, and drafts written offline.
- Toasts and their work belong to the process, so Undo and Open still work after the activity is
  recreated, as on rotation or a theme, language, or window size change. The draft they open goes
  through `PageRequests` to the activity on screen, and waits for one while none is.
- Messages saved in a form the app no longer reads, as after a change of their format, move to the
  store's `unreadable` value before anything is saved over them, so they are kept for recovery
  rather than lost.

The server holds the message for the Undo window wherever it can: when the account's
`maxDelayedSend` covers the delay plus 2 seconds, the message goes to the server at once with a
`HOLDUNTIL` envelope set to the end of the window plus those 2 seconds, so the request's trip and
the server's clock cannot cut the window short. The message then goes even if the app closes
during the window. Its copy files in Sent at once. Undo sets the submission's `undoStatus` to
`canceled`, moves the copy back to Drafts as a draft, and opens it, as for a scheduled message.
It also removes the `$answered` or `$forwarded` mark the send gave the original, unless the
original had that mark before, which the sender reads before it marks a held or scheduled send.
Where the server cannot hold mail that long, the device holds it instead, and Undo opens the
draft again as it was. If the hold request got no answer, the device takes over the hold, since
the server may or may not have it. Undo then asks the server at once: `JmapSendChecker` looks the
message up, cancels a hold the server has, and destroys its copy, and the draft opens as it was.
The draft opens after half a second at most, also while the server is slow or out of reach. The message stays in the outbox
as withdrawn, never goes from the device, and Mail asks again after 5 seconds, doubling the wait
up to a minute, and from the background job. If the server sent it before a cancel arrived,
nothing can bring it back, and a toast says "Already sent" while the app runs. Undo of a hold the
server confirmed shows "Couldn't cancel" with Retry when the server cannot be reached, and the
outbox keeps trying in the background. Undo after the message went says "Already sent".

Swiping the "Sending…" toast away sends the message at once; screen readers offer the swipe as
Send. JMAP cannot move a held submission's send time forward, so Mail cancels the held submission
and, once the server confirms that, submits the same stored copy again without a hold. That
submission files the copy as sent like a first send, since an earlier try may have made it a draft
again. If the server keeps the held submission, the message still goes at its time. With 3 seconds or less of the
window left, Mail lets the server send on time instead. If the new submission is refused, the copy
becomes a draft again and a "Couldn't send" toast offers to open it, at once or after the next
start. Offline, a "Will send when online" toast shows and Mail tries again after 5 seconds,
doubling the wait up to a minute, while the app runs. The outbox keeps the request, so the next
start or the background job sends the message if the app closes first. Trying again is safe: when the server did not confirm a cancel, Mail reads
every submission of the copy. If one that nobody canceled is left, the server sends it at its
time. If only canceled ones are left, the cancel arrived and the copy is submitted again. If the
server keeps none, the message may have gone, since a server may destroy a submission once it is
sent (RFC 8621, section 7), so Mail submits nothing and a "Couldn't confirm sending" toast offers
to open the message as a new draft. On the device hold, the swipe ends the wait. The sender makes four requests (RFC 8621, section 7.5):

1. `Identity/get` and two `Mailbox/query` calls find the identity for the From address and the
   Drafts and Sent folders. An identity matches by exact address, or by a wildcard such as
   `*@example.org` for any address in its domain.
2. One request stores the draft as written with `Email/set`, and a second submits that copy by
   its id with `EmailSubmission/set`. It sends no envelope, so the server takes the recipients from To, Cc,
   and Bcc, and removes the Bcc header. `onSuccessUpdateEmail` moves the copy from Drafts to Sent
   and clears `$draft`. Without a Sent folder the copy stays where it was stored, without `$draft`.
3. Once the server accepts the message, one `Email/set` destroys the draft's earlier copy and sets
   `$answered` on the original of a reply or `$forwarded` on the original of a forward. A failure
   here is ignored, because the message is already sent.

The stored Email has a `text/plain` part: the body, a blank line, and the quote. Once the body
has text it also has a `text/html` part, so the server builds `multipart/alternative`: the
formatted body, then the quote with its quoted lines in a `blockquote`.

The sent copy carries the identity's `replyTo`, when the server has one. Nothing is saved after
Send, and the From address goes first in `recentFrom`. A refused
submission destroys the copy the request stored and keeps the earlier one in Drafts.

### Schedule send

The ⋯ menu's **Schedule send**, and the same button on the [Writing bar](action-bar.md) where the
user put it there, open the Send later sheet. Both work only where the account's submission
capability has a `maxDelayedSend` above 0 and lists `FUTURERELEASE` in its `submissionExtensions` (RFC 8621,
sections 1.3.2 and 7), since the send carries an RFC 4865 `HOLDUNTIL` parameter. The Undo hold on
the server needs the same. The **Send later** sheet offers This evening at
18:00 before 17:00, Tomorrow morning at 8:00, Monday morning at 8:00 from Friday to Sunday, and
Pick date and time, within the server's limit. Choosing one only picks the time: the sheet closes,
and the page stays open. The main button then shows the day in place of the avatars, "Send" over
"8:00, 4 people" or "8:00, Grace", and the schedule-send symbol. It shows the time before anyone is in
To, too. The panel's **Send later** row and the ⋯ menu open the sheet again, which then also offers
Send now. Accessibility services read the whole date, the time, and the people. Send sends with an explicit envelope whose `mailFrom`
carries `HOLDUNTIL` (RFC 4865), closes the page, and shows "Scheduled for Mon 19 Oct, 8:00" with Undo.
The scheduled copy waits in the Scheduled folder without `$draft`. Undo sets the submission's
`undoStatus` to `canceled`. Only after the server confirms cancellation does Mail mark the copy
`$draft` again, take back the original's mark as for a held send, and open it. If restoring the
draft fails, Mail reports that the send was canceled but the draft could not be restored. If the
cancel fails, a sticky "Couldn't cancel" toast offers Retry.

A server refuses a hold in the past. So a message whose time has passed before it reaches the
server, or is less than 2 seconds ahead, goes at once, and its toast says "Sent". That happens on
a device that was offline over the time, and when Write stays open past it.

### Remind if no reply

The ⋯ menu's **Remind if no reply** picks when the mail comes back if nobody answered it: **In 3
days**, **In a week**, **In two weeks**, each at 8:00, or **Pick date and time** within a year. The
line above the bar then says "Reminds Fri Nov 6 if no reply" and opens the panel, whose **Reminder** row
opens the sheet again. There the time in use has a check, and **Don't remind** takes it off.

`ReplyWait` keeps the choice as days after sending or as a picked time, so `DraftReminder` counts
again when the schedule changes. A picked time that a later schedule passes becomes three days after
the new time. Undo, Edit of a scheduled mail, and an offer to open an unsent mail bring the choice
back in Write. Drafts do not store it, as they do not store a scheduled time.

`OutboxEntry.replyWait` carries the choice to the send, and `OutboxReminders` sets a `Reminder` whose
reason is `ReminderReason.NoReply` in the device's `Reminders`:

- A message that went sets it before the outbox forgets the message. One whose answer was lost sets
  it once the lookup finds that it went, counted from the try that sent it.
- A message the server holds, for Undo or for its scheduled time, sets it as soon as the server has
  it, since the message then goes without the app. It counts from when the hold for Undo ends, or
  from the early send. A scheduled mail waits from its scheduled time.
- A send that Undo, Edit, Send now, or Cancel send stopped drops it. `RemindedSends` does that for
  scheduled mail. Send now and Edit set it again with the next send. A cancel that came too late
  leaves it, since the mail went. A reminder the user asked for on the same mail stays.
- When it cannot be set, the message stays in the outbox with only its reminder left and never goes
  again. A "Sent, but couldn't set the reminder" toast offers Retry, which sets only the reminder. For
  a scheduled mail, which has not gone, the toast says "Couldn't set the reminder" beside the one
  with Undo. The outbox tries again when Mail starts, and the toast shows again if that fails.

When the time comes, `ReminderRules` asks `JmapReplyLookup` whether anyone answered. A reply, or a
mail that is a draft again or was deleted, drops the reminder without a word. No reply brings the mail
back, and an answer that could not be read is asked for again. `RepliedReminders` asks the same when new
mail arrives, in the background or while Mail is open, for mail with such a reminder only. A reply then
ends the reminder while it waits and after the mail came back.

Another person's message counts as a reply when it arrived in the thread after the mail went out, or
when its `In-Reply-To` or `References` names the mail. Mail from any of the user's own addresses,
automatic replies (RFC 3834), and delivery and read reports do not count. A lookup that fails is
`Unknown`, never "no reply", and so is a possible reply while the user's own addresses cannot be read. A
server that cannot search headers leaves the answer to the thread.

A lookup of many mails shares one request, or a few on a server with low limits, and keeps only what
that request tells for certain. Each other mail is then looked up alone: one the answer lacks, since it
may only be missing from it, and one without a reply when the server refused the shared search or cut
its matches short, since one mail's replies may hide another's.

Once the mail came back, its page in the Read view shows "No reply yet" and how long ago it went out
above its text. The card stays after the mail was opened and folds away when somebody replies.

### Scheduled folder

Mail finds the Scheduled folder by the `scheduled` role only (IANA IMAP Mailbox Name Attributes).
A folder that is only named Scheduled does not count. When the account has no such folder, the
first scheduled send creates one named Scheduled with that role, and so does filing, below, when
it finds mail scheduled from another client. An empty folder named Scheduled without a role gets
the role instead of a second folder being made. If creating it fails, a scheduled send stores its
copy in Drafts, or in Sent without Drafts, and the copy waits there without `$draft` until the
account has a Scheduled folder. After a refused create, filing does not try again until the app
restarts.

When the accounts load or change, on pull to refresh, and on a push, or when Mail returns after
one, Mail files scheduled mail by its submissions (RFC 8621, section 7). Only one filing runs at a
time. It reads every submission of each copy without `$draft`, taking pending over sent over
canceled, and queries every pending submission with its `sendAt`, which finds copies another
client filed. All of this but the states of single copies fits one request, which is the only one
when nothing waits to be filed:

- A copy whose send is pending further ahead than an Undo hold can be moves from Drafts or Sent
  to Scheduled. Other clients often file scheduled mail in Sent. That limit is the longest Undo
  delay, plus the server's spare, plus 30 seconds of slack for other devices' clocks. A nearer
  send is an Undo hold and stays put.
- A copy in Scheduled whose send went, or whose submission the server no longer keeps, moves to
  Sent. Some servers send held mail but leave its copy where it was. A copy without a submission
  counts as gone only when the server's answer was not cut short at its limit.
- A copy in Scheduled whose every send was canceled, in Mail or another client, goes back to
  Drafts as a draft.
- A copy that still has `$draft` stays, since Mail may not have submitted it yet, also when
  another client's submission of it is pending.

Scheduled lists each email on its own row, not one per conversation, and the filter panel counts
it the same way. Rows in Scheduled cannot be selected. Tapping one opens it in Read, where the bar
offers **Send now**, **Cancel send**, and **Edit**. The quick view offers no **Move to**, since the message
would still go from another folder. Each loads the copy first and checks that its
send still waits.

When a cancel is refused or its answer is lost, Mail reads the copy's submissions again before it
acts. A canceled send stops, and its copy becomes a draft again; if that fails, the action still
goes ahead and filing turns the copy back into a draft later. A pending send still waits. A sent
one already went.

- **Edit** opens the copy in Write with its scheduled time, and the send keeps waiting unchanged.
  Write never saves this draft. Only Send replaces the old send: it cancels it first, then sends
  the edit now or at the time the page shows. If the old send still waits, a sticky "Couldn't
  change scheduled mail" toast offers Open, which shows the edit again. If it already went, Send
  saves the edit as a new draft and says "Already sent. Edit saved as draft" with Open; when the
  server cannot say, the toast starts "Couldn't confirm the send". Send never sends that edit by
  itself. Until the server has answered the cancel, the device also keeps the edit as a draft of
  its own, so it survives the app ending. Discard throws away only the edit: the scheduled mail
  and its send stay as they were, and an "Edit discarded" toast offers Undo, which opens the edit
  again. Leaving Write any other way also drops the changes and keeps the send.
- **Send now** cancels the send and sends the copy as it is, dated now, through the usual send
  with its "Sending…" toast and Undo. If loading or the cancel fails, a sticky "Couldn't change
  scheduled mail" toast offers Retry and nothing is sent.
- **Cancel send** cancels the send, which makes the copy a draft in Drafts again, and leaves the
  Read view. Open lists refresh, so the mail leaves Scheduled. A "Send canceled" toast offers
  Undo, which schedules the copy again for the time it had. A send that already went or still
  waits gets the same toasts as Send now.

### Opening a saved draft

Tapping a draft's row in a list, such as in Drafts, opens it in Write instead of Read. Rows carry
only a preview, so Mail first loads the whole copy, then opens Write over the list. If the copy
does not load, Write stays shut and a "Couldn't open draft" toast shows, since a save would
replace the copy with less than it had.

Loading splits the saved copy into what Write edits. The quote and the signature come off the
body, and Write adds the identity's signature again. Mail finds the quote first, by Write's own
intro and forward header, then looks for the `-- ` signature line only before it, so a
forwarded message's own signature is not taken for yours. The images of the saved signature stay
with it and are not listed as attachments; attached files always stay. Only drafts that Mail wrote are split, since Mail
finds the parts by its own `otus-signature` and `otus-quote` marks. An HTML draft from another app
loads whole, so with the reply-signature setting on it gets a second signature.

Whether Write signs the draft again follows the saved copy, for a reply too and whatever the reply
setting says. A copy that had a signature gets one. A copy saved without one stays unsigned when
its identity has a signature, since the user turned it off. When nothing tells, for example the
identity has no signature or the copy has no From address, a copy without a quote is signed like
a new message and one with a quote follows the reply setting. The same applies to a scheduled
mail opened with Edit, and to Undo after Send. Formatted mail from an identity with only a
plain-text signature carries that signature in its HTML too, so it comes back on reopen.

While Mail does not know the draft's From identity, because identities are still loading, failed to
load, or do not include the address, a save or send uses the signature of the saved copy, with its
image parts. Once the identity is known, its current signature replaces the saved one, and the old
images are not sent along. An image that both the text and the signature show is stored once.

The draft opens as its stored copy, so leaving Write without a change saves nothing. Once edited,
it saves over that copy like any other draft.

## Limits

- Attaching files works on Android only; iOS has no file picker yet.
- A file that cannot upload, such as one too large, keeps Send disabled until it is removed.
- The total size is not checked against the server's `maxSizeAttachmentsPerEmail`; the server
  refuses such a message when it is sent.
- A draft moved to another account stays in the old account's Drafts too while one of its files
  has not arrived in the new one. Closing Write after a failed upload leaves both copies.
- Crop and rotate, shown on the image options board, is not built.
- Some keyboards send no Backspace key at the start of a line, so deleting an image that way may
  not work; its chip's ✕ always does.
- Photos larger than 4096 px on a side show no preview, though they still send.
- Picked files are read again for each upload while the app runs; a draft reopened after the app
  closed downloads them from its saved copy instead.
- iOS does not open `mailto:` links yet; it would need Mail registered for the `mailto` URL
  scheme and the link handed to `MailRequests.compose`.
- iOS has no background job for the outbox, so a message the device held, or one waiting for
  the network, goes only when the app runs again.
- Sending from the outbox after a restart cannot clean up a copy saved in another account before
  the From address changed, or record the address in `recentFrom`.
- When the system ends the app, Mail opens again on the page that opened the draft. The saved copy
  is kept in Drafts, but the page does not reopen it, and edits made in the last two seconds can be
  lost. A recreated activity, as on rotation or a theme, language, or window size change, keeps
  Write open: `rememberPage` retains the page and `ComposePage` its `ComposeState`.
- iOS has no image picker for signatures yet, so Add image is hidden there.
- Mark as important, shown on the "⋯ more options" board, is out of scope.
- The disabled Send keeps the bar's layout, its label then the icon, in `text3`; the board puts
  the icon first.
- A failed discard is not reported, because the page has already closed.
- When a save stores the new copy but deleting the old one fails, the old one stays in Drafts as
  a duplicate.

## Validation

`DraftStartTest` and `RecipientTextTest` cover starting drafts and the recipient text format.
`MailtoLinkTest` covers reading `mailto:` links, and `AlertActionsTest` the Android intent's extras.
`ComposeAccessTest` covers picking a suggestion by keyboard, the spoken upload failure, replacing a
From address that is gone, and a Send later sheet left open over midnight.
`JmapDraftSenderTest` checks the send requests against a mock server: the stored copy, reported
before its submission by id, filing in Sent, wildcard identities, the marks on the original, and
cleanup after a refusal. `ComposeSendTest` covers when Send is enabled, waiting for a save in
progress, committing a typed address on Send, stopping at text that is not one, and failure notices.
`RemovedAccountMailTest` covers what a removed account's waiting messages leave behind, and
`WrittenDraftRecreationTest` a draft on a recreated activity. `ComposeStateTest` covers
delayed saves, saving on close, discard and its later delete, failure notices, keeping the stored
copy after a failed save, a change or discard during a save, the sending identity, resumed
drafts, and moving a draft to another account.
`DraftEmailTest` checks the text and HTML parts with the quote, and uploaded files in `multipart/mixed`.
`SavedDraftTest` and `SavedDraftEmailTest` cover splitting a saved copy for Write, and
`SavedSignatureTest` and `SavedSignatureEmailTest` whether a reopened draft is signed. `HeldEditTest`
covers Send and Edit on a scheduled mail, and `FolderBarsTest` the Scheduled bar.
`ScheduledCancellationTest` covers canceling a held or scheduled send, restoring its draft, and
reading the submissions after a refused or lost cancel. `ScheduledChangesTest` covers Send now and Cancel send,
and `ScheduledFilingTest` filing scheduled mail between Drafts, Sent, and Scheduled.
`ComposeAttachmentsTest` covers uploading a picked file, retrying a failed upload, uploading again
after a move to another account, and removing a file. `ComposeAttachmentScreenTest` renders the
chips under the body. `ForwardTest`, `MessageExtrasTest`, and `ReadForwardTest` cover what a
forward takes from the message, `ComposeForwardedFilesTest` its files as the draft changes account,
`ComposeMovedFilesTest` a reopened draft's files as it is saved in one account after another,
and `ComposeForwardScreenTest` renders them. `ComposeRecipientsTest` covers
chips, editing a chip, and suggestions. `ComposeScreenTest` types a draft into chips, checks that
Send names its recipients, sends a draft, asks about a missing subject, saves on Back, chooses an
identity of another account from the dropdown, adds Bcc and discards from the ⋯ menu, and opens
a forward's quote. `ReplyThreadScreenTest` covers the thread rows, the folded thread, the folded
To line, and the quote choice in the sheet; `JmapThreadHistoryTest` the thread request and
`ReplyQuoteTest` the quote modes. `SignatureTest`, `SignaturesStateTest`, and `SignatureScreensTest` cover the
signature HTML and images, copying and failed saves, `PresetTimeTest` the Send later times,
`ReplyWaitTest` and `DraftReminderTest` when a mail without a reply comes back, `OutboxRemindersTest`
setting and dropping its reminder on each way a send can end, `ReminderToastsTest` the toasts,
`JmapReplyLookupTest` finding a reply, `JmapReplyLookupAllTest` finding the replies to many mails at once, `RemindIfNoReplyScreenTest` the menu row, sheet, and line above the bar,
`ComposePanelTest` the grown panel, its rows, and the line that opens it,
`OutgoingMailTest` the Undo window on the server and on the device, sending early with a swipe, and turning it off, `OfflineUndoTest` Undo and the swipe without a network, `HeldOutboxTest` Undo and the swipe finished after a restart, `SendNowAgainTest` sending a held message early a second time, `UndoSendSettingTest` the delay setting, Retry, and undoing a scheduled message, the list, the editor with its size list,
and the copy sheet. Their screenshots of each state are compared with
`androidApp/src/test/screenshots/compose/`.
