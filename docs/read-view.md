# Read view

An open mail gives its text the screen. Everything Mail knows about the mail sits in one surface
above the text (`ReadLines`), a 48 dp line each, and scrolls away with it. Nothing but the header and
the [action bar](action-bar.md) stays in place.

## Lines

The lines come in this order, and a mail shows only the ones it has:

| Line | Says | Tap or button |
| --- | --- | --- |
| Messages | "5 of 6 messages", with the conversation's other folders, else "Latest" on the newest | Grows into the list of messages over the page |
| No reply | "No reply yet" and "Sent a week ago", on mail a [reminder](reminders.md#mail-without-a-reply) brought back | |
| Failed delivery | "Not delivered to Anna Berg and 2 others" | Opens the server's reply |
| What it is about | One of a [one-time code](codes.md), a [parcel](tracking.md), an [invitation](jmap.md#invitations), a [date](dates.md#the-line), a mailing list, or "Also in Invoices" | Copy, open, answer, **Remind me** or **Add to calendar**, Unsubscribe, or the Folders sheet |
| Attachments | One file by name and size, or the count and their total size | **Save**, or opens a row for each file and **Save all** |
| Images | "Images blocked for privacy" or "Images shown" | **Show** or **Hide** |

`pageFact` picks the one line for what the mail is about, in the order of the table. A mailing list
and other folders show only on a mail that is not part of a conversation, while the date is the
conversation's and shows on each of its pages. A notice, such as when a
scheduled mail goes out, is a caption above the surface.

A line opens its room as it comes and closes it as it goes (`LineSlot`), so the text slides. An HTML
body gets the most room its lines can take when it loads (`PageLines.room`), because a page loads
again to get more.

The messages and the invitation's day grow over the page (`GrownLineOverlay`) and dim it. Back closes
them first, then the panel, then the mail.

## Header

`HeaderShrink` shrinks the header to Back, one line of the subject, and **More actions** once the page
scrolls down past the header's room. Scrolling up brings back the full header, and in a conversation
the messages line stays pinned under it until the page is back at its top.

Pulling the header down opens the panel, at either size. The expanded stop shows the details and
Move, and the full stop adds how the mail was delivered, its file list, and its source. Files are
not on the expanded stop, since their line is on the page.
