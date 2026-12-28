# Folders and rules

Implemented in `feature/folders` (GitHub issues #5 and #7). Folders are JMAP mailboxes, so every
mail app sees them. Rules move arriving mail into folders. They run on the mail server as one Sieve
script, so they keep working while the app is closed.

## Folders

- Loaded per account through `core/mailbox/Mailboxes` (RFC 8621, section 2): hierarchy, role,
  sort order, counts, and `myRights`. Accounts load in parallel and fail alone. The first load
  reads every mailbox with `Mailbox/get`; later loads ask `Mailbox/changes` from the saved state.
- Each load saves the login's own mailboxes and their `Mailbox` state in the device's mail cache.
  One `Mailboxes`, built by `MailServices`, is the only writer of both; the inbox sync asks it for
  its mailbox calls. The inbox, rules, drafts, sending, notifications, and the other features read
  the folders there. A notification's Archive, Delete, and Spam, and "Move the N already here",
  ask the server for its folders first, since another client may have added or re-roled one.
  While no folders show, as at launch, a load first shows the cached ones with their counts, so the
  sidebar fills before the server answers. Loading stays on until the server's folders replace
  them. The cache keeps no shared mailboxes or server limits, so those arrive with the server load.
- A login whose load fails, such as offline, shows the folders the device keeps, with the reason
  the load failed, so the sidebar and Settings › Folders & rules keep their folders.
- A rename, a move into another folder, or a new order that the server cannot be reached for
  waits on the device: it shows in the kept folders at once and counts as made. The waiting
  changes go to the server first, in the order they were made, before the next load or change, and
  from the background job that sends the outbox once the network is back. One the server refuses,
  such as a name another client took meanwhile, is dropped; the load after it reads every mailbox
  again, so the folders show what the server kept. Creating and deleting a folder, and every change
  to a shared mailbox, still need the server. See
  [changes waiting for the server](storage.md#changes-waiting-for-the-server).
- A new load, such as the refresh after a move or a read mark, replaces the one running. The
  replaced load shows nothing and leaves the loading state to the newer one, so a slow load
  cannot bring back older folders or counts. A change finishes with the newest load, so a page
  that waits for a new folder sees it in the list.
- Identified by login and mailbox id, never by name, because names repeat under different parents.
- Ordering (`folderTree`): parents before children; system folders first (inbox, drafts, sent,
  archive, junk, trash), then other special uses, then the user's folders by `sortOrder` and name.
  While Read later is on, its folder sorts right after the inbox. A folder whose parent is missing
  becomes a root. A parent cycle cannot repeat or lose folders.
- The sidebar lists the built-in mailboxes once for every account, then the user's own folders,
  [shared by every account](#shared-folders), indented, with counts. Tapping a folder opens it as
  a page that reuses the inbox screen with "Search <folder>" and all of the folder's messages.
- **Settings › Folders & rules** lists the user's own folders, without system folders, as trees. See
  [Settings › Folders & rules](#settings--folders--rules). Changes go to the server with `Mailbox/set`. Only the
  user's own folders (no role) can be renamed, moved, or deleted, from the
  [folder page](#the-folder-page) and by dragging. Actions follow `myRights`,
  `mayCreateTopLevelMailbox`, `maxMailboxDepth`, and `maxSizeMailboxName`.
- Otus nests folders at most five levels deep, a top-level folder being level 1, or less when the
  server's `maxMailboxDepth` is lower (`FolderLimits.levels`). Creating, moving, and nesting a
  folder, including the subfolders it brings along, stay within that. Folders another app nested
  deeper still show and open; their indent stops growing after the fifth level so the name keeps
  room.
- New folders are created with `isSubscribed: true` so IMAP clients that list only subscribed
  folders show them.
- Names are trimmed and must be unique among siblings without regard to case, as Stalwart checks.
- Deleting sends `onDestroyRemoveEmails: false`: a folder with mail or subfolders is refused and
  nothing is lost. The user must empty it first.
- An open message offers **Move**, filing it with one `Email/set` patch of `mailboxIds` that
  leaves the folder it is shown in and joins the target. **Archive** and **Trash** use the folder
  with the `archive` or `trash` role. Archive also leaves the inbox, and Trash leaves every folder,
  so trashed mail does not stay in Read later. Other folders the message is in stay as they are.
  All three need `mayRemoveItems` on the current folder and `mayAddItems` on the target.
- The Read view's **Folders** sheet, opened from the panel, ticks every
  folder any email of the conversation is in. **Done** sends one `Email/set` that gives each email
  its whole new `mailboxIds`: its own folders without the unticked ones, plus the ticked ones. It
  stays off, with "Each mail needs a folder", while an email would be left in none. A change that
  takes the conversation out of the folder the list shows closes the Read view first. If the
  server refuses any email, the emails it changed go back and the list shows a notice.
- **Delete this message**, on an older page of a conversation, moves that one email to Trash
  with the usual Undo toast. The conversation stays on the list without it, and the page comes
  back if the server refuses or Undo runs. Mark as unread and Flag in the Read view's menu also
  change only that page's email; a conversation row then reloads to show the combined marks.
- **Move**, in the open message's bar or menu and in the selection bar, opens the Move to sheet.
  It shows the message, or a selection's count and senders with a small avatar each, a folder search, pills for Inbox, Read
  later, Archive, Spam, and Trash where every message can go, a suggested folder, and the user's
  own folders as a tree. A folder with nested folders has a chevron that collapses them for as
  long as the sheet is open; a search shows every match. The folder the messages are in shows
  filled and does not move them. The pills are `DestinationPill`s, whose small labels leave room
  for the sort button at the row's end. The sheet is as tall as its content, and a suggestion that
  arrives late unfolds in place. Tapping any other folder or pill moves the
  messages at once and closes the sheet. The suggestion
  comes from one `Email/query` filtered by `from` (newest 50 of the sender's messages) and one
  `Email/get` of their `mailboxIds`: the own folder holding most of them, never the current one.
  Mail keeps the answer in memory, since the bar, the menu, and the sheet all ask. After five
  minutes it still answers while a new one loads. Nothing is stored, and the section stays hidden when the query fails or no folder qualifies.
  A selection from several senders gets no suggestion and no sort switch.
- Where the account runs rules, the sheet's **Also sort future mail** switch also adds a rule for
  the tapped folder. The rule matches the sender, the sender's domain, the first To address, or a
  word from the subject, chosen in **Sort mail that**. For a selection, the first message supplies
  them. The switch hides while the search field has focus and the keyboard is open, so the
  folders keep the room. A refused save is reported on the page. Rules edited in another app are left alone, with a
  notice to change them on the folder's page first.
  Read later never gets a rule, because it is a reading list rather than a destination.

## Settings › Folders & rules

The header has the back chevron and "Folders". With several accounts, its chip row holds a
`PickerChip` with the avatars and name of whoever is shown, "All accounts" or one account, and a
down chevron, in the same place as a draft's From chip. It opens a sheet with All accounts first, then each account. The hint
"Tap a folder to edit it, drag to reorder." follows.

- In All accounts, each account's folders sit under a row with its avatar, name, and a plain
  plus that creates a folder there. Tapping the row folds them away. With one account, or one account chosen, there are no account
  rows.
- A folder row has the folder icon in the folder's color, the name, and its first rule as a
  compact chip, with "+1" and so on for the others. Rows show no message or folder counts. A
  parent's icon is a toggle: it shows `folder_open` while its subfolders show and `folder` once
  they fold. The folded rows are kept in saved state.
- Tapping a folder opens its page (`MailPage.FolderDetail`), which holds its name, color, rules,
  and delete. A plus button, labelled New folder for screen readers, opens a sheet that creates
  a folder at the top level. It is a plain icon (`BarIconButton`) that shows its label on a long
  press. In All accounts it sits on each account's row, and with one account it follows the hint.
  It does nothing while another change saves.
- Thin `bgLight` lines run down under each parent's folder icon beside its subfolders, so the
  nesting reads as a tree.
- Nothing hides a folder: every folder always shows in the sidebar.

### Reorder and nest

Dragging the handle at a row's end drags it. Holding a row instead opens a `QuickActionBar` at
the finger with **Rename**, **Move into**, **Color**, and **Delete**, each as far as the server
and the folder allow: Delete waits until the folder is empty, and a shared mailbox has none. Each
opens the same popup as the folder's page. The dragged row
follows the finger with a `bgLight` fill, and the other rows stay where they are. An accent line
shows where the folder will land. The page uses the design system's `ReorderableTree`, which
judges the target by the dragged row's center.

- Over the upper or lower quarter of a row, the line sits in the gap above or below that row,
  indented to the depth of the row below the gap. Releasing puts the folder in that row's parent,
  right before it. In the gap after the last row, the line takes the last row's depth, and the
  folder goes right after that row in the same parent.
- Over the middle half of a row, the line sits under that row, one level deeper. Releasing puts
  the folder inside it as its first subfolder. This works on a collapsed folder too, and on a
  folder without subfolders.
- No line shows over the dragged row itself or the gaps right beside it. No line shows where the
  server would refuse the drop, so releasing there does nothing. A haptic marks each new line.
- Screen readers get Move up and Move down on each row. They move the folder into the gap above
  the previous row or below the next one, and only appear where that drop is allowed.

- `FolderPlacement` turns a drop into one `Mailbox/set` (RFC 8621, section 2). It sets the new
  `parentId` when the parent changes, and the `sortOrder` of each folder that needs a new number.
  The moved folder gets a number between its new neighbors while a whole number fits there.
  Otherwise the siblings are numbered again in steps of 10, and only the numbers that change are
  sent. `sortOrder` is an UnsignedInt, so numbers stay between 0 and 2^32 - 1. Each folder's
  number is always strictly between its neighbors', so names never decide the order.
- System folders and Read later never move. A folder needs `mayRename`, which RFC 8621 also
  requires to change its parent. Nesting checks the same rules as **Move**: the new parent needs
  `mayCreateChild`, the result must fit `FolderLimits.levels`, a folder cannot go inside itself, and no
  sibling may have the same name in any case. A drop the server would refuse does nothing.
- The list shows the new order at once. A load that started before the drop cannot bring the old
  order back. If the server refuses, the list goes back and the page says why. The next load
  replaces both.
- Drops stay inside one account. A shared mailbox moves only among the mailboxes of the account
  it comes from.

### Shared mailboxes

JMAP shares a mailbox by giving the login another account in its session with
`isPersonal: false` (RFC 8620, section 2). Each login loads its own mailboxes, then the mailboxes
of every such account that has mail. Their `myRights` say what the login may do. A shared account
that fails to load is left out. The code calls these `SharedMailboxes`, to keep them apart from
[shared folders](#shared-folders), which merge the user's own folders by path.

- They stay out of `AccountFolders.folders`, so the sidebar, folder pages, move sheet, and pills
  don't list them yet. Settings › Folders & rules lists them after the login's own folders.
- A shared mailbox's row reads "Shared by <owner> · can read", or "· can edit" when it has
  `mayAddItems`. The owner is the name the server gives the shared account, usually an address.
- In All accounts, a shared mailbox shows once. When its owner is another connected account (the
  same server, and the shared account is its mail account) and that account has a mailbox with the
  same id, it shows there as the owner's own folder, with the same "Shared by <owner> · can read" line. It
  reads "can edit" when any login it is shared with has `mayAddItems`. Otherwise it shows under the
  login that sees it.
- Changes to a shared mailbox go to the account it comes from. It has no color, because colors
  are keyed by login and mailbox id, and a shared mailbox's id can repeat one of the login's own.
  It has no rules either, because Sieve files mail only into the login's own mailboxes.

### The folder page

Tapping a folder in Settings › Folders & rules opens its page (`MailPage.FolderDetail`,
`FolderDetailScreen`). The header has the back chevron and the folder's name. The page shows no
message or subfolder counts. It has these rows:

- **Name** shows the name in a value button and opens the rename sheet, an `InputSheet`,
  the same one Rename opens from a held folder. It does nothing for a
  folder without `mayRename`.
- **Move into** shows the parent folder, or "Top level", and opens a `ChoiceSheet` of the places
  the folder can go: the top level and each folder by its path, such as "Clients / Acme". It
  leaves out system folders and Read later, the folder itself, its subfolders, folders that don't
  take subfolders, places deeper than five levels, and folders that already hold one with its name. Choosing one moves the
  folder at once with the same `Mailbox/set` as dragging. This is how a folder goes into one that
  has no subfolders yet.
- **Color** shows the folder's color with a swatch, or "Default", and opens the color sheet. The
  color stays on this device (see [Folder colors](#folder-colors)).
- **Notifications** shows how new mail in the folder alerts and opens a sheet of levels. See
  [Rules page and v3 rules](#rules-page-and-v3-rules).
- **Rules**, "New mail that matches goes here", lists the rules that file into the folder and ends
  with **Add rule**, which opens the rule editor with "File into" this folder set. See
  [Rules page and v3 rules](#rules-page-and-v3-rules).
- **Delete folder** asks first and then deletes the folder and its rules. It stays off, with
  "Empty its messages and subfolders first", until the folder has no messages and no subfolders.
  Once the folder is gone, the page leads back to Settings › Folders & rules.

A mailbox shared with the login shows only the Name and Delete folder rows. The Notifications and
Rules rows also hide when the account's server has no Sieve. System folders don't open this page,
and the page shows them no Color or Rules row either.

## Combined folders

The sidebar's Mailboxes section always lists Drafts, Sent, Archive, Spam, and Trash once for all
accounts, after Inbox and Read later. Each appears once any account has a folder with its role.
The **Combined folders** switch that turned this on is gone; a saved value is ignored.

- Each entry stands for one role (RFC 8621, section 2): `drafts`, `sent`, `archive`, `junk`, and
  `trash`. The app names them itself, because servers name them differently. Stalwart, for one,
  calls three of them "Sent Items", "Junk Mail", and "Deleted Items".
- Spam and Trash are separate folders. The `junk` role marks mail the server or the user judged to
  be spam, and `trash` marks deleted mail (RFC 6154, section 2). The app shows `junk` as Spam so
  it is not mistaken for deleted mail. The sidebar spec calls it Junk; the app keeps Spam.
- Tapping an entry opens a folder page that loads every account's folder with that role
  (`MailScope.Role`) and files its messages under the app's name, so search treats them as one
  folder. Moves, marks, and Read later act on each message's own account, as on any folder page.
- Settings › Folders & rules still lists every account's folders in full, and the move picker still names
  the server's folders, because a move stays inside one account.

## Shared folders

JMAP has no folder that spans accounts: each mailbox belongs to one account (RFC 8621, section 2).
The sidebar merges the user's own folders by path instead, without a new stored model.
`sharedFolders` treats folders whose names match from the top level down, ignoring case, as one
folder. Clients › Acme in two accounts is one row, and tapping it loads both accounts' folders
through `MailScope.Folders`. Its count adds up the accounts' folders, or counts one account's
while that account is chosen in the rail.

- Folders keep the order of the first account that has them; another account's extra folders
  follow.
- System folders and Read later are left out, and their subfolders move up a level. Folders inside
  Trash or Junk are left out entirely.
- Creating, renaming, moving, and deleting still act on one account's folder in Settings › Folders & rules.
  Renaming a folder in one account splits it from the others until their names match again.
- `MailPage.Shared` saves the lower-case path. If no account has that path once every account's
  folders load, the page returns to the Inbox. While an account fails to load, the page stays.

## Folder colors

The user can give any of their own folders one of eight colors: Red, Orange, Yellow, Green, Teal,
Blue, Purple, or Pink. The color tints only the `folder` and `folder_open` icon. The name, count,
row background, and selected state keep their usual look. Default keeps the plain icon.

- Long-pressing a folder in the sidebar offers **Color**, which opens a `ChoiceSheet` with Default
  first in its own group, then the eight colors, each with a `FolderColorSwatch`. A choice applies
  at once. The folder's page in Settings › Folders & rules offers the same sheet.
- Only folders without a role can have a color. Inbox, Drafts, Sent, Archive, Spam, Trash, and
  Read later never offer **Color** and never show a tint.
- `FolderColors` keys each color by login and mailbox id (`FolderKey`), never by name or path.
  A rename or move keeps the color. A folder deleted and made again gets a new id and starts
  without one.
- RFC 8621, section 2 gives a Mailbox no color property, so the app does not write one to the
  server. Colors stay on the device in the `FolderColorStore` (SharedPreferences on Android, a
  [file](storage.md) left out of backups on iOS) and do not sync. The store keeps the color's name, such
  as `Teal`. The design system's `FolderColor.named` turns it into a tint for the current theme,
  and an unknown or missing name reads as Default.
- A [shared folder](#shared-folders) row has one color. Setting it writes the same name for every
  account's folder in the group. If the accounts disagree, the row shows the first account's
  color and keeps the others stored, so a rename that splits the group gives each folder back its
  own color.
- Deleting a folder forgets its color once the server confirms the delete. Removing an account
  forgets all of that account's colors.
- The **Folder colors** switch on the Sidebar settings page, on by default, hides every tint. It
  does not delete the stored colors, and **Color** still shows the saved choice while it is off.
- Tints show in the sidebar's folder rows, Settings › Folders & rules, the Move to sheet's folder list and
  suggestion, and the action bar's **Move to** picker and its folder sheet. A disabled row keeps its disabled icon color.
- The color is decoration. It never appears in a row's content description, and the color sheet
  reads each option by its name.

## Read later

Off by default. The **Read later** switch in Settings › Mail behavior › Inbox gives each account a folder named
"Read later", adds a **Read later** button to an open message and to the swipe choices, and adds a
Read later pill to the inbox row that shows every account's saved mail. See
[inbox pills](inbox.md#inbox-pills).

- **Read later** adds the folder to the message's `mailboxIds` and leaves its other folders as
  they are, so a saved message stays in the inbox and its row shows a Read later label. Archiving
  it later keeps it in Read later. A saved message offers **Remove from Read later** instead,
  which takes only that folder away. On the Read later page, the message then leaves the list.
- A message must stay in at least one folder (RFC 8621, section 4.1.1), so **Remove from Read
  later** is offered only while the message is in another folder too. Otherwise Archive, Move,
  or Trash files it.
- When the account's `maxMailboxesPerEmail` (RFC 8621, section 1.3.1) leaves no room for another
  folder, **Read later** moves the message there instead, like Move.

### The folder

- The folder has no role. RFC 8621 allows only roles from the IANA "IMAP Mailbox Name Attributes"
  registry, which has none for it. The nearest one, `snoozed` (RFC 9979), is for mail the server
  brings back at a set time. Other mail apps show the folder as one of the user's own.
- Otus saves the folder's id per login in app-private storage (`ReadLaterStore`:
  `SharedPreferences` on Android, a [file](storage.md) on iOS), so renaming or moving the folder
  keeps it. The saved folder stops counting once it has a role or sits inside Trash or Junk,
  where its mail can be purged. Thunderbird, for one, deletes a folder by moving it into Trash.
- Without a usable saved id, as on a new device, Otus uses a top-level folder named "Read later"
  in any case, or creates one at the top level with the same `Mailbox/set` as **New folder**. A
  device without the saved id cannot recognize a renamed folder, so it creates a new one.
- `ReadLaterFolders` runs on every folder load while the switch is on. Turning it on, adding an
  account, and a folder deleted elsewhere all go through the same step. `MailServices` keeps one
  per process, and its lock keeps overlapping loads, even those of a recreated activity, from
  creating two folders.
- A create the server may already have applied always finishes, and its id is saved at once, even
  when a newer load replaces the one that sent it. The replaced load shows nothing. A load still
  running when the switch turns off shows no Read later folder.
- Otus creates no folder for accounts that fail to load or whose server refuses top-level folders
  (`mayCreateTopLevelMailbox`). Such an account still uses a Read later folder it already has.
- Read later is one list for every account. JMAP keeps each message in its own account, so each
  account still has its own folder on the server, but the app shows them together: one sidebar
  tile, one page, one pill, and one Move to choice. Settings › Folders & rules leaves these folders out,
  because the Read later switch manages them.
- The folder sorts right after the inbox and has the bookmark symbol. The sidebar shows it as the
  Read later mailbox, after Inbox, which loads every account's Read later folder. Once every
  account's folders load without one, as after the switch turns off, its page returns to the Inbox. Its subfolders
  join the user's [shared folders](#shared-folders).
- Saving needs `mayAddItems` on Read later; removing needs `mayRemoveItems` on it. A move also
  needs `mayRemoveItems` on the folder the message is shown in. `readLaterStep` decides which
  of these a message gets, and IMAP apps see a saved message in both folders.
- Turning the switch off hides the action, the swipe choice, and the pill, and returns a swipe set
  to Read later to its default. The folders and their mail stay on the server, but the app hides
  every Read later folder this device saved: none shows in the sidebar, Settings › Folders & rules, or
  the move sheet, so Read later never turns into one folder per account. A folder the user named
  Read later before ever turning the switch on was never saved and still shows. Subfolders of a
  hidden Read later folder show at the top level. While the switch is on, a deleted Read later
  folder is created again on the next load.

## Rules

Rules move arriving mail into folders. They run on the mail server as Sieve (RFC 5228), managed
over JMAP for Sieve (RFC 9661), so they work while the app is closed. JMAP has no rules object.

From here to [Rules page and v3 rules](#rules-page-and-v3-rules), the model and the block are those
of v2. Mail still reads v2 blocks, shows each folder's rules as chips, and writes v3.

### The model

A folder's rules are "any of": new mail that matches one of them goes into the folder. Each rule
is one chip, either a single condition or an "All of" group of several. A condition tests:

| Kind | Chip | Needs |
| --- | --- | --- |
| From, To, Cc | One address, a whole domain ("@example.org"), or the part before the @ at any domain ("billing@ any domain") | `fileinto` |
| Subject | Contains, starts with, or matches a wildcard pattern (`*`, `?`) | `fileinto` |
| Header | Any header, "is" or "contains" | `fileinto` |
| List | The `List-Id` of a mailing list (RFC 2919) | `fileinto` |
| Body | Contains | `body` |
| Size | Over or under a size | `fileinto` |
| When | Days, and a time range or outside it | `date` and `relational` |
| Spam | The server's spam score from a number on | `spamtest` or `spamtestplus`, and `relational` |

Address, text, header, and list conditions can be negated ("isn't from", "doesn't contain").
Chips follow the "Every kind of rule" board: dim words say how a condition matches, bright text
what it matches, and plain "contains" or "is" adds no word.

### Capability gating

- The account needs `urn:ietf:params:jmap:sieve` with `fileinto` in its `sieveExtensions`.
  Without them, the folder page hides its Rules row and an open message offers no
  **Rule for sender**.
- Body, When, and Spam conditions need the extensions in the table. The Add rule sheet offers only
  From, To, Subject, and Mailing list, which every Sieve server with `fileinto` runs.
- With `mailboxid` (RFC 9042), a rule files by mailbox id, so renaming or moving the folder keeps
  it working. Stalwart also needs `mailbox` (RFC 5490) declared for `:mailboxid`, so the block
  requires both.

### The Otus block

Otus owns only a marked block at the end of the account's active script and one marked `require`
line, and never changes a byte outside them:

```sieve
require ["vacation"];
require ["fileinto", "mailbox", "mailboxid"]; # otus-rules
# The script's own rules
# BEGIN otus-rules
# Otus Mail writes this block. Change these rules in Otus Mail; edits here are replaced.
# otus-rules-v2 {...}
if address :is "from" "jana@website-agency.example" {
    fileinto :mailboxid "M7" "Projects";
    stop;
}
# END otus-rules
```

- The block goes at the end of the script, so the script's own commands, such as a forward, a
  vacation reply, or a spam rule, run first for every message. Its `stop` (RFC 5228, section 3.3)
  then ends only the processing the app adds. A rule of the script that files a message without
  `stop` and an Otus rule that matches it too both file it; a script that stops first keeps the
  Otus rules from running for that message.
- The block's `require` line, marked with `# otus-rules`, goes right after the script's leading
  `require` commands, because RFC 5228 (section 3.2) allows a `require` only before every other
  command; a script without them gets it at the top. Rules that need no extension, as when none
  is left, leave the line out.
- Older versions put the whole block, with its `require` inside, at the top. The next save moves
  it to the end and its `require` to the marked line. Reading such a block back ignores the
  `require` inside it, so it does not count as edited elsewhere.
- The block uses CRLF line ends. The app finds it by its begin and end lines in any line ending.
- Each folder's rules become one `if anyof (...)` that files the message and stops, in the
  account's folder order, so the first folder that matches wins. A parent comes before its
  subfolders, so mail its rules match lands in the parent and never reaches a subfolder. Rules
  are not inherited: a parent's rules file only into the parent.
- Filing uses `fileinto :mailboxid "<id>" "<path>"`. The path is the folder's names from the top
  joined with "/", which a server uses when the id no longer exists. Without `mailboxid`, the
  rule files into the path alone. Whether Stalwart resolves a "/" path to a nested folder is not
  verified.
- With no script at all, saving creates "Otus Mail" holding just the block and activates it.
- A rule for a folder the account no longer has falls back to the inbox. Deleting a folder from
  its page also deletes its rules.

### Reading back and hand edits

- A v3 block's `# otus-rules-v3` comment holds the rules as JSON, with a hash of its Sieve. On load
  the app compares that hash with the Sieve in the script, ignoring line ends, trailing spaces, and
  blank lines. For a v2 block it regenerates the block from the `# otus-rules-v2` JSON and compares
  the two.
- A difference means someone edited the block in another app. The folder page then asks
  "Replace edits made elsewhere?" before any change saves. A block without a readable JSON line
  counts as edited too, and so does one whose rules hold `${` (see Saving), because the app cannot
  write it again.
- A block whose JSON line says `otus-rules-v4` or later comes from a newer Otus Mail. This
  version cannot read it and would drop its rules by saving, so the folder page says "A newer Otus
  Mail saved these rules. Update Otus Mail to see and change them." and nothing saves, even from a
  cached copy of the rules. See Core decision 0021.
- The repository enforces this: a save reads the block again and, when it was edited elsewhere,
  saves nothing and answers `RuleOutcome.EditedElsewhere`, unless the caller passes
  `replaceEdits`. Only "Replace edits made elsewhere?" on the folder and Rules pages passes it.
- The move sheet's **Also sort future mail** and the Read view's **Block sender** never replace
  such edits. They report that the rules changed elsewhere and ask the user to change them on the
  folder's page; Block sender then does not say "Sender blocked".

### Saving

- A save reads the scripts again, splices the new block into the target script, and checks the
  size against `maxSizeScript`.
- Sieve expands `${…}` inside a string (RFC 5228 encoded characters, RFC 5229 variables), and
  Stalwart does so even when the script requires neither extension, so `boss${1}@corp.example`
  would match `boss@corp.example` and `${hex:2a}` a `*`. Sieve has no escape for it, so the writer
  refuses any rule value or folder path that holds `$` and `{` with only backslashes or control
  characters between them (`isRuleText`). Such a save fails with "A rule or folder name holds
  “${”…" and changes nothing. A stored rule like that is shown as it is and is never rewritten
  into something else; deleting it lets the rules save again.
- It uploads the script as a blob (RFC 8620, section 6.1) and calls `SieveScript/validate` first.
  When the server refuses the script, the page shows its explanation and the old script keeps
  running.
- `SieveScript/set` then updates the script with `ifInState` from the last load, so a change made
  on another device is refused (`stateMismatch`) instead of overwritten. The app reloads and the
  user saves again. A script that is not running yet is activated in the same call with
  `onSuccessActivateScript`.
- Rules load like folders: only the newest load shows its rules. A save stays busy until the next
  load ends, so the next change starts from the saved rules and their state.

### The vacation reply

Stalwart 1.2 and later build the vacation reply and their own `x:MailRule`s into a reserved,
read-only script named `managed`, which becomes the active one when the reply is turned on.
`SieveScript/set` cannot edit it. On a server with `include` (RFC 6609), a save then writes the
block into "Otus Mail" and activates it. The block's first line is
`include :personal :once :optional "managed";`, so the vacation reply runs before the rules.
Stalwart treats an included `managed` script as running: the reply stays on, and turning it off
and on again does not take the active slot back. Later saves keep the include. Without
`include`, the Rules page says "Your vacation reply is on. Turn it off to use rules" and saves
nothing.

Older Stalwart versions name the script `vacation` and always get that message.

When Mail itself turns the reply on ([Out of office](out-of-office.md)), a running script gets the
include first, even without any rules in it. `SieveRulesBesideReply` does this through
`RuleScripts`, the same path as a save: it validates the script, names the state it was read in,
and never replaces a block from a newer Mail or one edited elsewhere. A block that already has the
include is not written again. After the reply is on, Mail reads the scripts once more. If the rules
stopped, it starts them again, and if it can't, it turns the reply off and starts them without it.
It never starts them over a script with rules that another app started meanwhile, and each
activation names the state the scripts were read in.

### Migration from the old Rules page

Accounts that still run the old separate "Otus Mail" script, with its `# otus-rules-v1 {...}`
line, get those rules converted on the first load. The first save writes them into the block.

- When the old script kept another script running with `include`, the block goes to the end of
  that kept script, its `require` line after that script's `require` lines, and that script
  becomes the active one. Otherwise
  "Otus Mail" becomes just the block.
- An old script that was not running held rules that were off, so it stays as it is.
- The new model has no place for these, so the migration drops them: "mark as read", paused rules,
  regular expressions, attachment type and name conditions, and rule names. A condition that cannot
  be converted drops its whole rule when every condition had to match, and only itself when any
  was enough.
- "To or Cc" becomes one rule for To and one for Cc. "Is" keeps the address, "ends with @domain"
  becomes the domain, and "starts with name@" the part before the @. Other address comparisons
  become header conditions.

### Rule for sender

An open message's **Rule for sender** and the New folder sheet use the "Sort into <folder>" sheet
(`AddRuleSheet`).

- Kind chips choose From, To, Subject, or Mailing list. For From and To, the search field suggests
  addresses from the account's loaded mail, each with its avatar, name, and message count, and
  "Anyone at @domain" for their domains, most messages first. A typed address, "@domain", or
  "name@" is offered too. Subject takes the typed text as "contains", and Mailing list takes it as
  the list's id.
- A preview reads "New mail that matches goes to <folder>" over the chip the rule adds. **Add**
  stays off until there is a choice.
- **Rule for sender** lists the account's own folders, then opens that folder's
  sheet with a From rule for the sender selected.
- Suggestions, typed text, **Rule for sender**, **Block sender**, and **Also sort future mail**
  leave out any address, domain, or text that holds `${` (see Saving), as they leave out an
  unusable address. Block sender then says "This sender's address can't be blocked."

### Move the mail already here

Sieve sees mail only as it arrives. Once typing pauses, the sheet asks how much mail in the Inbox
and Archive the rule matches, with `Email/query` and `calculateTotal`. When there is some, the
switch "Move the N that are already here", "From Inbox and Archive", appears. It starts on, as in
the design. While it is on, a saved rule moves that mail with `Email/set` patches of `mailboxIds`
through the waiting-changes queue, in batches within `maxObjectsInSet`, so the lists show the
moves at once. It reads the Inbox and Archive from the server's folders at that moment.

The query maps conditions to `Email/query` filters (RFC 8621, section 4.4.1): addresses to `from`,
`to`, or `cc` text, subject and body "contains" to `subject` and `body`, headers "contains" and
lists to `header`, sizes to `minSize` and `maxSize`, and negation to `NOT`. JMAP searches text, so
"jana@x" also finds "ojana@x". The switch stays hidden when the rule has a condition without a
filter (the part before the @, "starts with", wildcards, header "is", a header or list the rule
excludes, When, Spam), when the server can't be read, or when nothing matches. An excluded header
has no filter because a server can fail to find mail by a header it holds, as Stalwart can, and
`NOT` would then match the excluded mail. The move sheet's **Also sort future mail** offers the same
move for older mail after it saves its rule.

## Rules page and v3 rules

Core decision 0021 replaces the per-folder model with one rule list per account. Since v3, the
block's JSON line is `# otus-rules-v3 {...}`, and a v2 block or old script turns into v3 rules on
load. Each folder's rules on the folder page are one v3 rule, `folder-<id>`, that files into the
folder; the folder page still shows and edits it as chips.

- **Settings › Rules** lists each account's rules in one list; with several accounts, each has
  its own section. The user never picks where a rule runs. The editor offers mail actions (File into,
  Also file into, Mark read, Flag, Label, Forward), which run in Sieve on the server. Alerts are
  set per folder with its Notifications row, a phone rule the list shows too. One
  rule can hold both, such as "File into CI, Notify: Never". A row that needs the
  phone ends with where it runs: On this phone, or Server and phone.
- When a rule's alert depends on a test the phone cannot check, such as the body or Someone I
  know, the server adds the keyword `$otus-<rule id>` to matching mail, and the phone alerts by
  that keyword. Other mail apps may show the keyword as a tag.
- A mail action whose test the server cannot run, such as In folder, does not fall back to the
  phone: mail would show in the Inbox and jump once the phone syncs. The editor says "Your server
  can't check In folder. Pick another condition." instead.
- **Add rule** opens the rule sheet: conditions (From, To, Cc, Subject, any header, mailing list,
  body, file name, size, someone I know), and All match or Any matches; then the actions. Text
  matches as contains, is, starts with, a `*` pattern, or a regex in the portable subset, and each
  of these has its opposite next to it, such as Doesn't contain. Addresses and lists have Is and
  Isn't. A tap on a folder, Mark read, or Flag adds that action at once; the folders are the Move to
  sheet's list, without Drafts and Sent. A rule with a mail action and a
  test the server cannot run says why and does not save.
- The address field suggests people and, nearest the field, "Anyone at @domain": the domain most of
  the people found are at, or the typed one.
- When a rule files into a folder, the editor offers "Move the N that are already here" for the
  Inbox and Archive mail it matches, on for a new rule and off for a changed one. A rule that
  matches any of several conditions does not offer it, since the count takes one chip's conditions.
- The editor closes as it saves or deletes. A refused save, or keeping edits made in another app,
  opens it again with the draft and the reason. `RuleEditorState` holds the open rule, and pages
  `retain` it, so the draft also survives a recreated activity. The system ending the app loses it.
- Deleting a rule shows "Rule deleted" with Undo. Undo saves the rule two revs higher, past the
  delete's tombstone. `FolderRulesState` belongs to the process, so saves and Undo outlive the page.
- **Someone I know** is a mail rule condition: `address :list "from" "urn:ietf:params:sieve:addrbook:default"`
  with `extlists` (RFC 6134). Stalwart answers it from every JMAP address book of the account, so
  it matches a sender who is a card in any of them. A server without `extlists` refuses the save.
  Named address books are not offered: Stalwart matches them by the address book's DAV path,
  which JMAP does not give the app.
- A folder's own rule opens its folder page from the Rules page. A rule with nested groups shows
  but does not open.
- The server rules compile in two passes: marks, flags, and labels first, then everything else in
  order, where filing and Spam stop. A rule the server cannot run refuses the save.
- **Notifications** on a folder's page sets that folder's level: Default, Normal, Quietly, Never,
  or With priority. It saves the phone rule `notify-<id>`, "In folder → Notify". See
  [notifications](notifications.md).

## Stalwart notes

Checked in Stalwart's source (`main`, October 2026), not yet against a live server:

- Deleting an active script fails with `scriptIsActive`, not RFC 9661's `sieveIsActive`. The app
  never deletes its script; it only deactivates it.
- The name `vacation` is reserved; that script cannot be edited through `SieveScript/set`.
- `:mailboxid` takes the JMAP mailbox id. An unknown id falls back to the name, then the inbox.
- Mailbox names are unique among siblings regardless of case (`alreadyExists`).

## Boundaries

Folders and rules share one feature because rules target folders. `domain` holds the folder tree,
name and move checks, and the rule model (`FolderRule`, `RuleCondition`, `RuleSupport`). `data`
holds the JMAP repositories, the block writer and reader, the v1 migration, and the `Email/query`
filters. Presentation state lives in `FoldersState`, `FolderColorsState`, and `FolderRulesState`;
chip text is plain data in `RuleChipText`. The inbox feature does not import folders: app wiring
supplies move targets and the rule shortcut as `MessageActions`, and `SenderRules` hosts the
Rule for sender flow. Chips, the Add rule chip, and the sheet come from the design system.

## Checks

- Domain: `FolderTreeTest`, `FolderChangesTest`, `RuleSendersTest`, `SortConditionsTest`,
  `RuleSenderBlocksTest` (Block sender adds a Junk rule, never replaces edits made elsewhere, and
  refuses an address holding `${`),
  `ReadLaterFoldersTest` (saved, adopted, and created folders; saved folders moved into Trash or
  given a role; overlapping and replaced loads; the switch turning off during a load),
  `MessageFoldersTest` (saving, removing, or moving into Read later; which folders label a row),
  `MailboxRoleTest` (one entry per role any account has, with every account's folder, in sidebar
  order; roles read in any case), `FolderPlacementTest` (numbers between neighbors, renumbering only what changes, nesting,
  refused drops), `SharedMailboxesTest` (a shared mailbox shows once, under a connected owner, as
  shared by that owner), `SharedFolderTest` (folders merged by path in any case, system folders
  and Read later lifted, Trash left out).
- Data: `JmapMailSourceTest` (a role loads that folder of every account under one name),
  `JmapFolderRepositoryTest`, `JmapSharedMailboxTest` (shared accounts load beside the login's
  own folders, and a drop sends one `Mailbox/set`), `RuleBlockTest` (the block's Sieve and JSON,
  read-back, hand edits), `BlockSpliceTest` (the block at the end and its `require` after the
  leading ones, a block at the top moved, other bytes kept, CRLF), `LegacyRulesTest` (what the v1 migration converts and drops),
  `JmapFolderRuleRepositoryTest` (validate before save, `ifInState`, activation, the vacation
  script, migration, edits made elsewhere kept unless replaced, `${` refused),
  `OutOfOfficeRulesTest` (the include written before the reply turns on, stopped rules started
  again, or else the reply turned off),
  `ExpandingRuleTextTest` (no `${` written in any condition or folder path, stored ones not
  rewritten), `ExistingMailTest` (the `Email/query` filters and batched moves),
  `EmailMovesTest`.
- Folder colors: `FolderColorsTest` (keys, shared-folder groups, defaults for unknown names),
  `FolderColorsStateTest` (the switch hides colors without forgetting them, role folders and Read
  later stay plain, deletes and account removal forget colors), `FolderColorRemovalTest`,
  `FolderColorStoreTest` (Android storage round trip), `MoveTargetPathTest` (move targets carry
  their color), and the UI test `FolderColorsUiTest` (from the sidebar, the sheet lists Default
  first and reads names, a choice is saved at once, system folders offer no **Color**, the switch
  keeps colors).
- Presentation: `FolderRulesStateTest` (saving, edits made elsewhere, refusals),
  `RuleEditorStateTest` (drafts that open again, Undo, moving the mail already here),
  `RuleDraftRecreationTest` (an open rule through a recreated activity, on both pages),
  `RuleChipTextTest` (every example on the "Every kind of rule" board), `RuleSuggestionsTest`
  (suggestion order and counts, typed addresses, which rules the sheet can edit),
  `FolderPlacementStateTest` (a drop shows at once, a refusal puts the list back, an older load
  cannot undo it).
- UI: `FolderListUiTest` (the account picker, folding a parent, a shared mailbox's line shown
  once, dragging and nesting sending `Mailbox/set`).
- UI: `FolderDetailUiTest` (the rows and summary, Delete off while the folder has mail, deleting an
  empty folder and leading back, choosing a color, Rules hidden without Sieve and for a shared
  mailbox). `FolderRulesUiTest` (Add rule starting with the folder, the saved rule in the list,
  deleting it from the editor, and Rule for sender moving the mail already there).
- UI: `FoldersAndRulesTest` drives the app against a stateful fake server: sidebar folders and
  folder pages, creating a folder, a migrated rule shown on its folder row, and moving a message.
  It also turns on Read later and checks that its mailbox follows Inbox and that its subfolder
  joins the user's folders, and that rows name a message's other folders. It checks that Spam and
  Trash replace the server's folders above the user's own, that Spam opens its folder, and that a
  collapsed folder counts its subfolders' mail. `MessageActionsTest` and `SwipeActionsTest` save a
  message in place, remove it, and trash it out of every folder.
- `ServerIntegrationTest` creates and deletes a mailbox and uploads a blob on a real server when
  configured. It has not been run against Stalwart yet.

Not verified yet: delivery through a live Stalwart (Sieve runs on delivery, so this needs a real
message, not `Email/import`), filing by path on a server without `mailboxid`, Pixel device
checks, and iOS runtime. The folder page and the Add rule sheet follow the supplied screenshots,
not Figma frames.

## Open

- Creating a rule from a whole search, not only from a sender.
- Editing When and Spam conditions, and "All of" groups, in the app.
- ManageSieve (RFC 5804) for IMAP servers; the Sieve writer is protocol-independent.
- Creating, renaming, or deleting a shared folder in every account at once.
