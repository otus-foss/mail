# Reminders

**Remind me** brings a mail or a draft back to the top of the Inbox at a time the user picks. The
reminders live on this device. The server knows nothing of them: no folder, no keyword, and another
device shows the mail as always.

## What the user sees

- **Remind me** is a [message action](action-bar.md) like Read later: the open mail's menu, bars,
  swipes, and the selection bar can offer it. No default bar holds it, and mail in Trash or Spam,
  or in a folder below either, does not offer it. It opens a sheet with the ready-made times of
  [Send later](compose.md#schedule-send), or a date and time within a year.
  When the mail already waits, its time is checked and **Remove reminder** takes the reminder back.
  A sent mail that waits for a reply in a conversation that also waits shows and removes its own
  reply check first. Choosing a time ends the alerts still up for the mail it puts away.
  An open sheet follows the clock: a time that passes leaves it, the times of the next day come,
  and the first time the picker offers moves on.
- A mail with a due date, renewal, or trial's end also has **Remind me** on its
  [item](dates.md#the-item), or **Change** once it waits. All of them act on the same reminder.
- When the sheet opens for one such mail, **The day before** leads the ready-made times: 8:00 on the
  day before the date the open mail names, or from a list the date the row names, while that is still
  ahead. A list reads the row as it stands, so a mail that arrives while the sheet is open and moves
  or settles the date changes the offer too. A code, parcel, or invite in the date's
  place keeps the offer, since the date still counts and the row names its day. A mail with no
  deadline that counts gets none. Another ready-made time at the same moment is left out. Several
  mails, a ticket, a draft, and Send later get none. Changing the date moves this offer and leaves a
  reminder already set as it is, also while the sheet is open. A date that goes takes the row with
  it, and the rows under it slide up.
- Once the reminder is saved, a toast says when the mail comes back, such as "Reminds you today,
  18:00". Undo takes the reminder back, or brings back the one it replaced.
- A reminder's day reads the same in the toast, the sheet, the open mail, and the Reminders page:
  weekday, day, and month, as in "Thu 28 Jan". It names the year only when the day is in another
  year and six months or more ahead.
- While a mail waits, the Inbox list leaves its conversation out. Its folder's page, filters, and
  search still show it, and unread counts still count it. A new reply in the conversation shows it
  again at once, and the reminder stays.
- When the time comes, the conversation is back at the top of the Inbox. Its place and the date it
  shows are the time it came back, so newer mail comes above it. Its second line starts with
  "Reminder" until the mail is opened, which keeps the place. Whether the mail is read does not change.
- Mail outside the inbox, such as archived or sent mail, comes back to the same place without a move
  on the server. **Archive** takes it out of the list again and changes nothing on the server either.
- A notification tells of it at that time; see [Notifications](#notifications).
- **Reminders** in the [sidebar](sidebar.md) lists every waiting mail and draft, whatever its folder,
  the one that comes back first on top, with the time it does.

A draft gets its reminder from **Remind me** in Write's ⋯ menu, once something is written. Mail
saves the draft first and the page stays open. A draft that was saved offline and reached the server
since gets the reminder on the server's copy. A draft that cannot be saved gets no reminder and no
toast. The draft stays in Drafts; at the time it is also at the top of the Inbox, and tapping the row
or the notification opens it in Write.

## Mail without a reply

**Remind if no reply** in Write's ⋯ menu brings sent mail back when nobody answers it in time; see
[Remind if no reply](compose.md#remind-if-no-reply) for how it is set and what counts as a reply. The
sent mail then has a reminder like any other, with its own reason. It differs in this:

- It takes the place of a reminder set on the draft. Undo of the send, or **Cancel send**, brings
  that one back.
- While it waits, nothing is hidden. The conversation stays in the Inbox and new mail in it behaves as
  always.
- **Remind me** set on the conversation afterwards hides it as usual, but not past the check: once the
  check brings the sent mail back, the conversation shows again, and the later reminder still comes.
- When it comes back and its conversation is in the Inbox, the conversation moves up as its one row.
  Otherwise the sent mail has a row of its own.
- At the time, the mail comes back only if nobody replied. A reply before then drops the reminder.
- The row shows the avatar of who did not reply and, in place of the people, "No reply from Ruby
  König", or "No reply from Ruby Stein +2" for several. Once opened, it reads like any sent mail and
  keeps its place and the avatar.
- The opened mail says "No reply yet" and when it was sent on a card above its text, also when it is
  opened again.
- A reply after the mail came back takes away the reminder, its place in the list, the card, and the
  notification.
- The notification has the subject as its title and the row's line as its text.
- The Reminders page lists it like any other sent mail, with the time it is checked. **Remind me** there
  offers **Remove reminder**. Choosing another time makes it an ordinary reminder, which comes back
  with or without a reply.
- The reminder belongs to the sent mail alone, so **Remind me** on another mail of the conversation
  neither shows nor replaces it.

## When a reminder ends

- Deleting the mail, or moving it to Trash or Spam, drops its reminder without a word. Undo brings it
  back, as does a change the server refuses. Delete forever keeps the reply check of a sent mail that
  stays outside Trash and Spam.
- Mail that came back drops it once it leaves the Inbox, here or on another device.
- Archive on mail that came back and lies outside the Inbox only takes it off the list and drops
  it, with **Undo**. When its [ticket holds it on top](inbox.md#putting-a-ticket-away), the same
  Archive puts that away too.
- A draft that was sent, scheduled, or discarded drops it. Undo of a send or a discard keeps it, as
  does a discard the server refuses.
- Removing an account drops all of its reminders.
- Setting a reminder again replaces the earlier one. A conversation has one reminder, and one more for
  each sent mail that waits for a reply.
- A reply ends the reminder of mail that waits for one.
- A reminder the device cannot store is not set, and a toast says so.
- The next check drops the reminders of a login that is no longer saved, as after an older version
  removed the account.

## How it works

`core/reminders` holds everything lists, the open mail, and Write share:

- `Reminder` is the record: the login, the email id, the time as a moment, when it was set, and,
  once the mail came back, when and whether it was opened. A new time zone changes the hour a
  reminder shows, not the moment. `DeviceReminders` keeps the records in the `reminders`
  [device store](storage.md), written at once, and asks the platform to check the next due one after
  every change.
- `ReminderRules` is the one place that decides what a due reminder does, by its `ReminderReason`,
  and `returnedLine` what its row says. A new kind of reminder adds a reason there. `Asked` brings mail
  back in any case, and `NoReply` asks `ReplyLookup` first.
- `RepliedReminders` asks `ReplyLookup` again when new mail arrives, only for reminders with the
  `NoReply` reason. It asks once per login, and `JmapReplyLookup` puts those mails in one request. An
  answer nobody can give, as offline, changes nothing.
- `DueReminders.check` brings back what is due. It looks the mail up on the server, or else on the
  device. Mail neither knows yet, as offline, stays waiting and is looked up again 15 minutes later.
  It posts the notification before it saves the return, so a process that ends in between repeats a
  notification instead of losing it.
- `ReminderChoice` is what the app's one sheet asks. Its caller may add a `ReadyTime` to the
  ready-made ones, which is how the day before gets there while the sheet knows nothing of dates.
  The sheet asks for it while it composes, so the row follows what it is worked out from.
  For a list, `MailDates.dayBefore` reads it off the row. The open mail passes the day before the
  date that counts for its conversation, which includes mail that came after the list loaded. Its
  item reads its conversation's time through `ReminderTime`.
- `ReminderEdits` observes the user's changes to mail and drops or restores reminders with them.
- `DraftFollower` keeps a reminder on its draft. Every save stores a draft as a new Email, so
  `DeviceDrafts`, Write, and the sender tell the reminders each new id.

Two `MailSource` decorators in `feature/inbox/data` change the lists. `RemindedMailSource` hides and
places mail in the Inbox's own list only, and `RemindersSource` is the Reminders page, which shares
`DevicePageSource` with [the Upcoming page](dates.md#the-upcoming-page).
`RemindedMailSource` works on the rows of `DatedMailSource`, which puts
[tickets on top](inbox.md#tickets-on-top), so a waiting ticket is hidden too. Both read single rows
with `MailSource.rowsOf`, from the device's cache first and then from the server. A reply check, and
the test whether mail that came back has left the Inbox, ask for the mail's own row rather than its
conversation's. Both sources place rows with `MailMessage.placedBy`, which `SearchableMail` sorts by.
The Reminders page brings each login's mail up to date for them. The Inbox's own load has just done
that, so there only mail the device lacks is asked for. A conversation's row shows from the Inbox,
else the Archive, else another folder outside Trash and Spam, with Sent, Drafts, and Scheduled last.

## Notifications

An alarm starts the check at the next due time, also with Mail closed. `ReminderAlarmReceiver` hears it
and hands over to `ReminderWorker` as expedited work, since a receiver has only seconds and the check
may ask the server. WorkManager also holds a run for the same time, for when a restart or an app update
cleared the alarm. It needs no network, and Android may hold such a run back for half an hour, until
it can run several at once. Two checks that meet bring each mail back once. The check runs as well when Mail comes on
screen and with each [background check for new mail](notifications.md#background-check), which covers
a phone that was off and a changed clock.

Mail asks for no exact alarm permission, so the alarm has a window of ten minutes, the shortest
Android 12 and later allow. A notification can come that much late on a phone in use. In Doze and
battery saver Android holds the alarm longer, at worst for hours on a phone that lies unused. The mail
then comes back, with its notification, at the next run.

A reminder's notification uses the "New mail" channel, look, preview settings, and buttons. The
preview settings of the addresses the mail went to count, and a mail whose recipients Mail does not
know shows only "New mail" while any address of its account has that choice. Tapping the notification
of a sent mail opens its conversation in the Inbox, and Reply answers the mail it names. Mail
outside the inbox offers no Archive button, and a draft no buttons at all. A
[one-time code](codes.md) is offered as on new mail and [ends](notifications.md#buttons) as in a
list, so mail that comes back days later offers no dead code. It
[stays while the mail is only read](notifications.md#removing-alerts), and goes once the mail is opened
here, moved out of the inbox, or deleted.

## Limits

- Reminders do not sync. Mail set aside on one device stays in the inbox on the others.
- iOS keeps reminders and brings mail back only when Mail comes on screen. It has no background check
  or notification for them yet.
- While offline, the Reminders page leaves out mail the device holds no copy of.
