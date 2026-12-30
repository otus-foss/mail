# Read view

An open mail gives its text the screen. What Mail knows about the mail sits above the text
(`ReadLines`) and scrolls away with it: one item on a card, then a quiet row of words. Nothing but
the header and the [action bar](action-bar.md) stays in place.

## Highlights

Highlighting is off by default. In **Mail behavior > Reading > Highlight key phrases**, choose
**All emails** for any length, **Medium and long emails** for 75 or more meaningful words,
**Long emails** for 150 or more, or **Very long emails** for 300 or more.

**Highlight amount** limits how many of those words Mail can mark. **Less** allows up to 8%,
**Balanced** (the default) 15% and **More** 25%. Mail keeps whole phrases and gives requests
in different paragraphs priority over extra details in one. A message can have no highlights.
Turning highlighting off preserves the amount.

Mail checks the open message on the device. It skips previews, incomplete messages, sign-in
codes and folded quotes. Only the beginning and end of a phrase have rounded corners.
Wrapped edges stay square.

A phrase is skipped when the text around it may change what it asks, such as "If you are free,"
before it or "Unless you hear from me" after it. A greeting on its own line, and an offer such as
"If you have any questions, call me", change nothing. A sign-off such as "Thanks" ends the message
unless it stands at the top with more than a name after it.

For HTML, Mail uses the visible text and preserves links and inline formatting. It skips HTML
over 262,144 UTF-16 code units or 16,384 visible characters.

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

`pageWords` gives the row its words in this order, each only where it applies:

1. The files: one file by its name with a save symbol, or "3 files", which opens a card with a row
   for each file and **Save all**.
2. The conversation: "6 messages" on the newest mail and "4 of 6" on an older one. It grows into the
   list of messages over the page.
3. What else the mail is about: "Accepted", "Delivered", a code, "Code expired", or a second thing
   that would be an item on its own, such as the date of a mail that also came back.
4. The images: **Show images** while they are blocked, and how the
   [relay](network.md#through-the-image-relay) is doing. Once the images show, the word leaves and
   **Hide images** is in More actions.

Where the row runs out of room, a file's name fades out and "4 of 6" becomes "4". Large text wraps
the row.

The mail's other folders are in the panel. Leaving a mailing list is in More actions; see
[Unsubscribe](action-bar.md). A change the server refused shows as a toast over the open mail.

A card opens its room as it comes and closes it as it goes (`LineSlot`), so the text slides. An HTML
body gets the most room they can take when it loads (`PageLines.room`), because a page loads again to
get more.

The messages and the invitation's day grow over the page (`GrownLineOverlay`) and dim it. Back closes
them first, then the panel, then the mail.

## Header

The date's pill stands beside the sender's, whose name fades where it is too long. On a narrow screen or
with large text the date goes below it. The text of the mail follows the header's full height.

`HeaderShrink` shrinks the header to Back, one line of the subject, and **More actions** once the page
scrolls down past the header's room. Scrolling up brings back the full header, and the words for the
files and the messages stay pinned under it until the page is back at its top.

Pulling the header down opens the panel, at either size. The expanded stop shows who the mail is from
and went to, its date, and its folders. Only people have a label. The add button after the folders opens
the Folders sheet. It is absent where the server allows one folder per mail, and for scheduled mail.

The full stop adds how the mail was delivered, its file list, more mail from the sender, and its source.
Files are not on the expanded stop, since their word is on the page.

## A person's sheet

Tapping a person in the panel opens `PersonContactSheet`: their avatar, name, and address over **Write**
and **Open contact**, or **Save contact** while no card has the address. If several cards have it, the sheet lists
them all. If only a card's name matches, the sheet asks whether to add the address there. It never
merges people by name.

**Recent mail** is the person's three newest conversations among the rows the app has loaded, so it sends
no request. **Show all mail** opens the search for their address. Every page the sheet opens leads back to
the mail it was opened from.
