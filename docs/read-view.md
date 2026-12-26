# Read view

An open mail gives its text the screen. The top is for reading: the header and the text. What there
is to do with the mail is in one card right above the [action bar](action-bar.md), where the thumb is
(`ReadDock`): one item, then a quiet row of words. The card has the same place for every kind of mail,
and a mail that only says something has none.

## The card above the bar

- **It opens upward.** What was tapped stays under the thumb, and what it opens comes above it. One
  thing is open at a time (`ReadState.open`).
- **It makes way for reading.** Once the page scrolls down past the header's room, the card sinks
  behind the bar with the header. Scrolling up a little brings both back, and so does the end of the
  mail for the card (`HeaderShrink`). A part left open is folded when the card comes back.
- **It never covers the text's end.** The page's last line scrolls up to right above it
  (`DockRoom`). What is open in the card does not count, so the text holds still while it opens.
- **It stays under the header.** What needs more room scrolls inside the card. A short screen gives it
  240 dp, more than the header leaves.
- **A drag on it moves the page**, down or to the next mail of the conversation. The box around the
  card holds the drag, so it goes on once the card has sunk away (`ReadDock`).

The messages and the invitation's day are looked at alone, so the page and the bar dim behind them. A
tap outside or Back folds them first. Back then closes the panel, then the mail. The card sinks away
while the control panel is open.

## The item

The item is the one thing the mail is opened for. `pageFacts` lists what the page has in this order,
and the first that still needs the user is the item (`arranged`):

| Item | Says | Tap or button |
| --- | --- | --- |
| Failed delivery | "Not delivered to Martin Keller" over the server's reason, or "Not delivered to Martin and 2 others" | Opens the server's reply |
| [One-time code](codes.md) | The code and "One-time code" | **Copy**, then **Delete** |
| [Invitation](jmap.md#invitations) | The time, whether the user is free, and the answers | Opens the day |
| [Parcel](tracking.md) | The stage and the estimated arrival | Opens the number, **Open tracking**, and earlier updates |
| No reply | "No reply yet" and "Sent a week ago", on mail a [reminder](reminders.md#mail-without-a-reply) brought back | |
| [Date](dates.md#the-item) | "Due Fri 29 Jan" and "In 5 days", on a page without a code, an invitation, or a parcel | Opens the date's sheet; **Remind me**, **Add to calendar**, or **Open ticket** |

An answered invitation, a delivered parcel, and a code that was copied or had expired before the mail
was opened are settled, so they are words. A parcel's word opens it as the item, and closing it makes
it a word again. An item that gives way to another cross-fades with it (`PageItem`).

## The row of words

The row is the card's last line. `pageWords` gives it its words in this order, each only where it
applies:

1. The files: one file by its name with a save symbol, or "3 files", which opens a row for each file
   and **Save all**.
2. The conversation: "6 messages" on the newest mail and "4 of 6" on an older one. It opens the list
   of messages.
3. What else the mail is about: "Accepted", "Delivered", a code, "Code expired", or a second thing
   that would be an item on its own, such as the date of a mail that also came back.
4. The images: **Show images** while they are blocked, and how the
   [relay](network.md#through-the-image-relay) is doing. Once the images show, the word leaves and
   **Hide images** is in More actions.

Where the row runs out of room, a file's name fades out and "4 of 6" becomes "4". Large text wraps
the row.

The mail's other folders are in the panel. Leaving a mailing list is in More actions; see
[Unsubscribe](action-bar.md). A change the server refused shows as a toast over the open mail.

What comes or goes in the card opens or closes its room upward (`DockSlot`), so nothing in the page
moves.

## Header

The date's pill stands beside the sender's, whose name fades where it is too long. On a narrow screen or
with large text the date goes below it. The text of the mail follows the header's full height.

`HeaderShrink` shrinks the header to Back, one line of the subject, and **More actions** once the page
scrolls down past the header's room. Scrolling up brings back the full header.

Pulling the header down opens the panel, at either size. The expanded stop shows who the mail is from
and went to, its date, and its folders. Only people have a label. The add button after the folders opens
the Folders sheet. It is absent where the server allows one folder per mail, and for scheduled mail.

The full stop adds how the mail was delivered, its file list, more mail from the sender, and its source.
Files are not on the expanded stop, since their word is in the card.

## A person's sheet

Tapping a person in the panel opens `PersonContactSheet`: their avatar, name, and address over **Write**
and **Open contact**, or **Save contact** while no card has the address. If several cards have it, the sheet lists
them all. If only a card's name matches, the sheet asks whether to add the address there. It never
merges people by name.

**Recent mail** is the person's three newest conversations among the rows the app has loaded, so it sends
no request. **Show all mail** opens the search for their address. Every page the sheet opens leads back to
the mail it was opened from.
