# Read view

**Mail behavior > Reading > Highlight key phrases** starts off.
All emails has no minimum. Medium and long emails starts at 75 meaningful words, Long emails
at 150 and Very long emails at 300. The reader may find no phrase even above the minimum.
When enabled, **Highlight amount** sets a ceiling of 8% (Less), 15% (Balanced, the default) or
25% (More) of those words. Whole phrases must fit. Raising the ceiling keeps earlier phrases.
The reader gives distinct requests in different paragraphs priority over extra details in one.
For some English requests it can mark a shorter action or a condition with its deadline.
It can also highlight the time range in a booking confirmation.
Turning highlights off remembers the amount.

The reader checks the open plain-text or HTML page. It skips previews, incomplete mail, sign-in codes,
and folded quotes. HTML uses the visible body, even when the plain-text alternative differs.
Highlights round only the start and end of the phrase. Wrapped edges stay square.
HTML preserves links and inline formatting. HTML over 262,144 UTF-16 code units or more than
16,384 visible characters stays unmarked. Closing the page drops the
result. A phrase overlapping a crossed-out value stays unhighlighted.

An open mail gives its text the screen. The top is for reading: the header and the text. What there
is to do with the mail is in one card right above the [action bar](action-bar.md), where the thumb is
(`ReadDock`): one item, then a few quiet words. The card has the same place for every kind of mail,
and a mail that only says something has none.

## The card above the bar

- **It opens upward.** What was tapped stays under the thumb, and what it opens comes above it. One
  thing is open at a time (`ReadState.open`).
- **A swipe up opens too.** See [Swipe up to open](#swipe-up-to-open).
- **It makes way for reading.** Once the page scrolls down past the header's room, the card sinks
  behind the bar with the header. Scrolling up a little brings both back, and so does the end of the
  mail for the card (`HeaderShrink`). A part left open is folded when the card comes back.
- **It never covers the text's end.** The page's last line scrolls up to right above it
  (`DockRoom`). What is open in the card does not count, so the text holds still while it opens.
- **It stays under the header.** What needs more room scrolls inside the card. A short screen gives it
  240 dp, more than the header leaves.
- **A drag on it moves the page**, down or to the next mail of the conversation, except an upward
  drag on something that opens. The box around the card holds the drag, so it goes on once the card has
  sunk away (`ReadDock`).

The messages and the invitation's day are looked at alone, so the page and the bar dim behind them. A
tap outside or Back folds them first. Back then closes the panel, then the mail. The card sinks away
while the control panel is open.

## Swipe up to open

An upward drag that starts on something that opens does what its tap does: a word for several files, the
messages, an invitation, a parcel, or a date, anywhere in its cell, and an item with a chevron, an
invitation, or a date.

- **It follows the finger.** The card's top edge goes up as far as the finger does, and the text behind a
  list or a day that is looked at alone dims with it. The words change once the finger lets go.
- **Letting go opens it** 56 dp up, halfway up a part shorter than 112 dp, or after a flick up. Short of
  that, or after a flick back down, the card returns and nothing changes.
- **A date's sheet opens on release**, since it has nothing on the card to pull up.
- **A swipe never runs a button.** Copy, Show images, Save, the answers to an invitation, and an item's
  button need a tap. A swipe that starts on a button of an entry opens the entry instead.
- **Everything else stays the page's.** A sideways drag turns the page, and a drag down or one that starts
  on something that does not open scrolls it. So does a drag on what is already open.

The card is drawn as it will be once open, and its transitions stand at the finger's share of the way
(`DockPull`, `DockSlot`, and `Modifier.pullsOpen` in Core).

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

## The words

The words are the card's last lines. `pageWords` gives them in this order, each only where it applies:

1. The files: one file by its name with a save symbol, or "3 files", which opens a row for each file
   and **Save all**.
2. The conversation: "6 messages" on the newest mail and "4 of 6" on an older one. It opens the list
   of messages.
3. What else the mail is about: an [invitation](#invitations-and-parcels-among-the-words), a
   [parcel](#invitations-and-parcels-among-the-words), a code, "Code expired", or a second thing that
   would be an item on its own, such as the date of a mail that also came back.
4. The images: **Show images** while they are blocked, and how the
   [relay](network.md#through-the-image-relay) is doing. Once the images show, the word leaves and
   **Hide images** is in More actions.

Each word has a cell of equal width, one line tall, and the whole cell takes a tap or a swipe up. One
word spans the card, two or three share it, and four stand two by two. A card 560 dp wide or wider sets
four in a row. Where a word's shortest form does not fit, as with large text, fewer stand in each row. A
file's name fades out, and "4 of 6" becomes "4".

### Invitations and parcels among the words

An invitation says when it is, and where its organizer asks for an answer, where that stands: "6 Jan,
14:00 · Accepted", with "Declined", "Maybe", or "Pending" in the same place. A narrower cell drops the
time, then the day, so the answer stays longest. An event to add, a cancelled one, and a past one have
no answer and show only the time. Screen readers hear what it is, the full time, and the answer.

A parcel says when it should arrive: "Tmrw, 9:00–11:30", or "Tmrw" in a narrow cell, and "Today" or
the date for other days. Without an estimate, once it is delivered, or after the day has passed, it says
the stage. A date without a year cannot be known to have passed. Screen readers hear the stage and the
full estimate.

The mail's other folders are in the panel. Leaving a mailing list is in More actions; see
[Unsubscribe](action-bar.md). A change the server refused shows as a toast over the open mail.

What comes or goes in the card opens or closes its room upward (Core's `DockSlot`), so nothing in the
page moves.

## The file viewer

A tap on a PDF or image opens it in Mail, from **Open ticket**, the files word, a file's row, or the
panel's list. Other files open in another app. The file downloads first, as
[on the device](storage.md#attachments-on-the-device).

The viewer slides in over the mail: the file's name beside Back, then its pages, over the bar with
**Open in app** and **Download**. A PDF's pages scroll in one column, and an image shows whole. Pinch,
double tap, and drag zoom and pan (Core's `ZoomablePages`). A file Mail cannot read, such as a
damaged or password-locked one, says "Can't show this file", and both buttons still work.

Back, the chevron, and the system gesture close the viewer and return to the mail where it was.
Screen readers find only the viewer while it is open, and a sideways drag on it neither opens the
sidebar nor turns the mail's page. What is viewed is part of `ReadState`, so it survives a rotation
and a restart of the app's process, at the same place and zoom. A file that is gone by then says it
cannot be shown.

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
