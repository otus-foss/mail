# Dates in mail

Mail can name a day that matters: a bill's due date, a renewal, the end of a free trial, a ticket,
or an appointment. The device reads it from the mail. Core's [decision
0025](https://github.com/otus-foss/core/blob/main/docs/decisions/0025-dates-in-mail.md) says why,
and what counts. `core/dates/domain` holds what such a date is (`MailDate`). The device keeps the
dates it finds, and the open mail shows them. What the finder's words do not cover, above all mail
from people, an optional [model](date-model.md) can judge.

## When a date shows

A date shows only when all three hold. There is no mark for a date the app is unsure of. It shows or
it does not.

1. **Something says what the date is for.** A phrase, a label, a sentence, a statement of the whole
   mail, booking data, a calendar file, or the [date model](date-model.md) above its own limit. One
   such sign is enough, also an indirect one. A date that merely stands in a mail has none.
2. **The day reads one way.** Two possible days, such as a `10/12/2027` that nothing settles, or two
   mentions of one kind that name different days with nothing that says which holds, give none.
3. **Nothing leaves open whether it still holds.** When the same mail or a newer mail of the
   conversation says that this visit, bill or plan changes, ends or is in doubt, and nobody can tell
   what holds now, the date goes. A sentence about something else, or one that says the date stays,
   leaves it. So does a delay, which moves the hour, and small print such as a fee for cancelling.

A word the finder does not know is no doubt by itself, so a date with a clear sign stays beside an
unknown sentence.

## Reading a body

`MailDateReader` in `core/dates/data` reads a body as the device keeps it and returns `FoundDates`.
It does not check who sent the mail; its caller does.

- A forward gives nothing, unless forwards count, as they do for parcels on the Dev channel. Then
  its quoted mail is read too.
- Only what the sender wrote is read. The reader cuts harder than the Read view's fold, since a date
  from quoted mail would pass as the sender's. From the HTML it takes every blockquote, the quote
  blocks of Gmail and Yahoo, and everything from an Outlook header on. A text ends at an "Original
  Message" line, an attribution such as "On … wrote:" that names a date or an address over unmarked
  text, or Outlook's fields, in English, German, French, or Italian. Lines that start with `>` are
  left out. A block of fields is
  a header only when a line says when it was sent ("Sent:", or "Date:" beside a subject), so an
  invoice that opens with "From:", "To:" and "Subject:" is read.
- Some senders indent a whole mail with a blockquote. It is read as their own only when the mail is
  no reply, nothing in it announces a quote, and hardly a word stands outside the blockquote.
- When a text was cut and the HTML shows no quote, the booking data in the HTML is not read.
- A mail with a calendar file has no event from its words: the invite card speaks for it. The file's
  own event is read by the server, see [calendar files](#calendar-files).
- When the booking data holds a reservation, the words give no event, also when the reservation is
  cancelled, pending, or gives no date. Deadlines stay.
- A body it cannot read gives no dates. An error in the booking data, the words or the code lifetime
  loses only what that one gives.

## What is kept

`DateServices` in `app` reads each body after it is saved, both the one an open fetched and those
downloaded ahead, and new mail that is [read ahead](#reading-ahead) for its dates alone. At launch
it shows the dates kept before, and three seconds later reads the bodies on the device that have no
record of the current finder. What cannot be read at launch, such as the logins before the first
unlock or one login's records in a locked cache, is read by the next call.

- **Records.** `DateRecords` keeps one `DateRecord` per mail in the [cache](storage.md): the finder
  version, when the mail arrived, the verified sender's registrable domain, what was found, the
  blob id of its [calendar file](#calendar-files) with what the server read in it, and which
  [model](date-model.md) judged the days the finder left open. A mail that gave
  nothing has a record too, so it is not read again. Keeping records and handing them to the screens
  is one step that only removing the account cuts, so a saved date does not wait for a restart to
  show.
- **Senders.** Only a sender whose domain the user's server verified (DMARC) gives dates or calls
  them off. Any other mail keeps only how long its one-time code works, and is not searched for
  dates.
- **Only what is certain is kept.** A record is final for its finder version, so a mail gets none
  while something about its sender is not known, and a later run reads it: the server's domain while
  the Public Suffix List cannot be read, or the sender or `Authentication-Results` of a mail saved
  by an earlier version whose list row lacks them too. A server that added no such field is certain,
  and the mail gets a record without dates. A mail that gets no record is read once per run of the
  app, not at every recreation of the activity.
- **Decisions.** A date the user changes or removes is kept as a `DateDecision` in the `mail_dates`
  store, and written before the screen shows it. When it cannot be written, as on a full device,
  nothing changes. It replaces what the finder reads in that mail, also on a later read, and a later
  mail takes nothing back from it. A change made to a date that was read again meanwhile replaces
  the new reading of the same kind and booking. A decision without dates leaves them as found, and
  one that says nothing is not kept. `putAway` is the day up to which the user [put the mail's
  tickets away](inbox.md#putting-a-ticket-away), and `savedForLater` is that day when Read later did
  it. Changing a date clears both. Removing the dates leaves them, so that each of the two Undos
  gives back its own change. `takenOff` is what [a move to Trash or Spam](#the-upcoming-page) took
  with it, kept until the server answers that move.
- **Events.** A decision also holds which dates are [in the calendar](#the-calendar), as the uid of
  each event and the date it was saved with (`SavedDate`).

`MailDates` in `core/dates/presentation` is what screens read (`services.dates.kept`). It answers
with every date of a mail, past ones too. It changes on the main thread. What was read is made ready
and grouped into dates off that thread (`prepare`), which then only takes the result. A change the
user made meanwhile groups it again.

### A later mail about the same booking

`datesThatCount` takes dates back that a later mail moved or called off. The two mails must be on
the same login, from the same verified sender, and name the same booking. A date the later mail
repeats stays, such as the other leg of a round trip. A booking that is confirmed again after it was
called off shows the new date. A later mail that gives a booked day without a time, as a reminder
that prints the day alone, has the time that the newest earlier mail of the booking gave that day, so
neither mail loses it. It keeps the day alone when the earlier mail gave the day two times.

A sender is the domain it registered, by the Public Suffix List, so `info.airline.example` and
`airline.example` are one. Two shops on a platform whose domain the list names as a public suffix
stay apart. At a shared mail provider, anyone with an address there who knows a booking number could
take a date back from that provider's senders. That is accepted: such a sender sends hardly any
booking data, and the mail itself stays.

### How long

A record that only tells of a code is trimmed 90 days after its mail arrived, and one whose
[calendar file](#calendar-files) was not read yet stays. One with a date, a booking it calls off, or
a date it takes back in words stays for five years and 90 days after the mail arrived, which is as
far ahead as a date is taken. Such a mail speaks for the conversation's older mail, and mails about
one booking count against each other: if the newer one went first, a replaced or removed day would
show again. A decision goes 90 days after the last day it named, for a removal five years later than
that, and not while the device still has a record of its mail: a newer finder can read a later day
in it, which must not undo a removal. Removing an account drops its records and decisions, on the
main thread, where decisions are written, and only once the login is gone: a removal that fails
leaves the user's corrections. A mail that a list finds the server no longer has loses them too
(`DateServices.gone`), with its cached body, so it is not read again.

### The switch and a new finder

**Find dates in mail** in Settings › Mail behavior turns this off. Nothing is then read or saved, no
screen gets a date, and [Upcoming](#the-upcoming-page) leaves the sidebar. An event the invite card
adds meanwhile is still noted for a date read before. What was kept stays, and
turning it on shows it again and reads what is missing. Reading ahead goes on from the place kept in
the cache. **Find more dates** below it is the [model's](date-model.md#the-switch-and-the-file)
switch.

A newer finder version reads again the bodies still on the device. A record whose body was already
trimmed keeps what the older finder found. Mail that was read ahead has no body on the device, so a
newer finder starts the [first pass](#reading-ahead) again.

## Reading ahead

Without this, a mail gets dates only once a list or the Read view brought its body. A bill that a
rule files into a folder, or a ticket that came while the phone was off, would not be found. So
`DatesAhead` in `core/dates/data` reads the text of new mail, one login after the other. Each pass
starts with the login that has gone longest without going first. With three logins, each one has
every third pass from its start, however slow the other servers are.

- **What is read.** Mail in a folder that [counts](#which-date-shows), from a verified sender, with
  1 to 256,000 bytes of text, that has no record of the current finder. The envelope is asked for
  first, and only mail that passes has its body read. A body already on the device is read from
  there.
- **Lists and forwards.** A forward is left out unless forwards count. A mail with list headers is
  read only when its subject speaks of a bill, a payment, a subscription, or a trial, as the finder
  asks of list mail, or of something booked, since ticket shops send booking data with list headers,
  or says that something is called off or moved, which takes a date back. Any other list mail gets
  its dates once it is listed or opened.
- **The first pass.** Once per account and finder version, it reads the newest 500 mails of the last
  180 days, only on an unmetered network, whatever the setting. Mail this finder has read is
  skipped. After a wait for such a network, mail that arrived meanwhile and was not worth reading
  has its envelope asked for once more.
  The network is asked about before each page of this listing.
- **After that.** It reads what `Email/changes` names as created. A login more than 500 mails
  behind, or whose server forgot the state, is asked with `Email/query` for what arrived since the
  newest mail seen, again at most 500, newest first, of the last 180 days. Older ones beyond that
  are not read ahead. At most 2,000 new mails wait to be read per login; past that, those waiting
  longest are dropped.
- **Moved mail.** Mail first seen in Spam, Trash, or another folder that does not count is not read
  ahead when it is moved out, since `Email/changes` names it as changed, not created. It gets its
  dates once its body is on the device, as when it is opened.
- **When.** While Mail is on screen, two seconds after a list loaded and nothing the user waits for
  runs. The user waits for a list and more of it, an opened mail, a filter's count and people
  search, a notification's Reply, and an attachment download. Any of these, or leaving the screen,
  cancels a pass at once (`Foreground` in `app`), and it goes on at the next quiet moment. A request
  cut off this way is sent again, and one that had waited ten seconds or more puts its mails in
  doubt, as below, so a mail the server never answers does not stay first. An envelope that was
  answered is not asked for a second time, so passes too short for an envelope and a body still get
  on. A network that turns free after a pass ended starts nothing by itself; the next list load
  does.
- **Settings.** **Download mail ahead** decides as it does for bodies: **Always**, only on unmetered
  networks, or **Never**, which stops reading ahead too. Data Saver stops it. The network is asked
  about before each login, each page of a listing, and each batch. While **Find dates in mail** is
  off, nothing is read and no login moves on.
- **What is kept.** The date record, not the body, so reading ahead does not fill the cache. Each
  login's place is a value in the cache beside its records, and moves after each batch, so a restart
  goes on from there. Each body's record is kept as soon as its request is answered, also when it
  was asked alone, so a pass that is cut keeps it. A mail whose record could not be saved stays
  queued, and a calendar file whose reading could not be saved is asked about again. A cache that
  is lost takes both with it, and a first pass starts again. That pass skips mail that has a record
  of the current finder.
- **A mail that fails.** When a request's answer is too large, does not read, never comes, or is
  `serverFail` or an HTTP error, its mails are asked one by one. A refused sign-in (401, 403) is no
  mail's fault, and 429 asks for fewer requests: either ends that login's turn, with no mail counted
  or in doubt. One that still fails stays in the queue while the others are read. A failure counts
  against a mail only in a pass in which the server also gave that login a body, and a mail with
  three counted failures is passed over. So nothing is dropped while the device is offline, the
  server is down, or it fails every body, and a new mail that fails on its own waits until another
  one is read.
- **A mail that takes the server down.** A mail the server stopped answering at, or one that failed
  before the server gave a body in that pass, is asked for after the others from then on, and on its
  own. A request that reads nothing before then also ends that login's turn. So such a mail holds up
  no other. This lasts until the app restarts.
- **After an outage.** Before a mail in doubt is asked for, a small request checks that the server
  answers. Once a pass got a body, it stops checking and asks the envelopes of mails in doubt
  together again, so reading what an outage left costs about one request for each mail in doubt.
- **Calendar files.** A pass reads them too, for the mails it reads: a mail left out above gets its
  file's date once it is opened or listed. Each request of five bodies that hold files costs one
  more request.
- **A login that fails.** A login that cannot be reached, or whose cache or place cannot be written,
  is left for a later pass, while the others go on. Removing an account drops its cache, and so its
  place.

What a pass costs is in [network destinations](network.md#reading-mail-ahead-for-its-dates).

## Dates in the words

Which phrases and sentences give a date, which hide one, and when a later mail takes one back is in
[Dates in the words of a mail](date-words.md). When they give none, the [date
model](date-model.md) can judge the days the mail names.

## Which date shows

`counting` takes the first date of a mail that is not over, today included, by the day the mail
prints. On one day, a date without a time comes first, then the earlier time, then a due date, a
trial's end, a renewal, and an event.

An event today or tomorrow also puts its conversation [on top of the
Inbox](inbox.md#tickets-on-top).

A mail counts while it is in a mailbox other than Trash, Spam, Sent, Drafts, and Scheduled, the same
roles that raise no alert. A mail that is also in Spam counts as spam.

In a conversation, `conversationDate` goes from the newest mail that counts to the oldest and takes
the first date that is not over and that no newer mail speaks for. Every action works on the mail
that date is in.

**An event today or tomorrow comes before any later day.** When the first date found is on a later
day, the walk goes on: an event today or tomorrow in an older mail that counts, and that no newer
mail speaks for, wins over it. Today's flight stays before the bill, and before a flight home that
was booked by itself and mailed later. So a row on top for its ticket says the ticket's day, and the
line has its ticket. A deadline on an earlier day or on the same day keeps its place, as within one
mail: a bill due today shows although the ticket is for tomorrow. An event that was [put
away](inbox.md#putting-a-ticket-away) keeps its date and loses only its place on top.

Until the server has given the conversation, the list's row supplies the mails that no page holds,
and their mailboxes, so a load that fails or an offline copy loses no date. The row holds every
email of the thread (`MailConversation.emails`, newest first), in every folder, so a row and its
open mail name the same date. Offline, the device holds too little of some mails for a page, such as
an older one that was archived. Its date still shows, and the sheet can change or remove it. The
Read view cannot turn to that mail.

The rule takes two things from each mail, apart from each other: what the mail **said**
(`MailStatement`, from `MailDates.speaksFor`), and which of its dates **may show**. It said every
date it was found with and those the user made of them, also the ones that were later moved or
called off by number, removed, or put away. So narrowing what may show never changes what a mail
speaks for, or whether it repeats an older one.

A newer mail speaks for older dates of a kind:

| The newer mail | Older dates of that kind it speaks for |
| --- | --- |
| names a date of the kind in words, also one that is over | all |
| names a date of the kind from booking data, with a number or without | those without a booking number |
| had its dates of the kind removed by the user | all, until Undo |
| takes a date back in words (`Withdrawal`) | those on the day or in the month it names, or all when it names neither |

**A reminder is no replacement.** When a newer mail gives a day that an older mail also has for that
kind, it repeats the older mail, which then keeps its other dates of the kind: "Your flight is on 12
March" under a confirmation for 12 and 15 March leaves the return flight. The repeated day is the
newer mail's to show. This holds for each older mail by itself, so another one without that day is
still spoken for. It compares the days the mails name, so a day the user changed still repeats. A
day the user changed in the older mail stays when a reminder names the old one, and goes when a
newer mail names another day. It also stays when the newer mail's day comes from the [date
model](date-model.md). Removed dates speak for all.

Mails that share a booking number of one verified sender count as one older mail here, since each
says what that booking is. When the outbound flight moves to 13 March, a reminder for 13 March
repeats the booking, and the return flight of the confirmation stays.

A booked date is moved or called off by its booking number (see [Booking data](#booking-data)), so a
boarding pass for the outbound flight leaves the return flight of the older confirmation. A date the
user changed counts as what it was read from. When they moved it to another day, it also speaks for
the older mails' dates of its booking number on the day it was found with, so the old day does not
come back from the confirmation. Another booking on that day stays. A mail that does not count
speaks for nothing. Within one mail nothing changes: its soonest date ahead counts.

**A visit called off in words** (`withdrawals`, kept in `FoundDates.withdrawals`). "Ihr Termin wurde
abgesagt" names no day, but the mail it answers still shows one. A cancellation and a move both
count, in the subject or in a sentence about a visit or a booking, whatever booking data the mail
holds, and so does [a sender who calls it off](date-words.md#when-a-sender-calls-a-visit-off). A
withdrawal notes a move to a time that the mail has (`moved`), which matters for the mail's own
[calendar file](#calendar-files). A rule for every visit, a condition, one seat, ticket or passenger
of several, and a denial ("has not been moved") do not, by the check of [when a sentence hides a
date](date-words.md#when-a-sentence-hides-a-date). It takes the sender's word only when the server
verified them, and it counts within its conversation only. A mail that names a visit's new day gives
that day from its words (see [Dates in the words](date-words.md)). A line such as "Status:
Cancelled" takes the visit back when the mail names one.

A call-off takes the **day** its sentence names, so a visit on another day stays. The mail that
states a visit and a later mail ask the same (`Taken.kt`): in the first, a visit goes only when a
call-off names its day or names none. "The July day was called off" takes only a visit in July. The
day stands in the clause that calls it off, where one does. A day the sentence says stays, moves to,
or was cancelled on is not it, and two named days give two. A day without a year is read as the
finder reads it, and a day gone by is another day. Without a day it can mean, every event goes. In a
later mail, one leg of a trip goes only by its day, a cancelled order or bill takes no visit, and a
mail that ends a plan takes none by its subject.

**In doubt, the older date goes** (`InDoubt.kt`). A conversation must not show a date that may be
gone, and a sender has more ways to say so than any list holds. So in a later mail a sentence with a
word for calling off or moving takes the visit back, when it is the sender's news (first person, or
the thing done) and nothing clears it. A mail's own date does not ask here. It is cleared by:

- a condition, a rule for anybody, an offer to the reader ("you can cancel online", "it can be
  cancelled online"), a denial and a question. A possibility clears a word that is about something
  else, and one about the visit itself [leaves it open](date-words.md#left-open);
- **another thing** (`OtherThing.kt`): the word is done to something named with "the", "my", "our"
  and the like that is no visit ("I moved the sofa", "we are postponing the fence"). The reader's
  own ("your check"), a name and a pronoun are none. A bill, a payment or an order takes no visit
  with it;
- somebody else's, an extra, or one of the cases above under [when a sender calls a visit
  off](date-words.md#when-a-sender-calls-a-visit-off). A new seat or departure gate moves no visit.

A day given up for another is taken back too: "I've put you down for 18 instead of 11 February".

Many senders use no such word at all. A later mail also takes the visit back when it:

- **says no to a day** (`DayFails.kt`): "Thursday isn't going to work", "am 28. geht es nicht". Only
  small words may stand between the day and the "no", so a lift that is out of order on Thursday
  leaves the visit. "No lesson tomorrow" says it too. A sender's place that is closed on a day, or
  until further notice, counts too; a closed car park, a closed afternoon or a closed registration does
  not;
- **gives the visit up** (`GivenUp.kt`): it takes note of the reader's cancellation, took the reader
  off the list, gave the place to someone else, or says that something came up;
- **gives another day** (`AnotherDay.kt`): "as discussed, we'll see you on Thursday 4 February". The
  finder may not know the words around the new day, and the old one is wrong all the same. So every
  day but the named one goes (`Withdrawal.except`). So does a visit that is put off when the
  sentence says when the sender comes instead ("on décale … : je viendrai le 26 mai", `PutOff.kt`;
  "I'll email you on Friday" says no such thing).
  A deadline, an offer ("we could see you on …"), a question, and a second visit ("your next one")
  replace nothing. An hour beside the day counts only when the mail speaks of a visit or a move, since
  an invoice is "now online" at an hour too;
- **shows two weak signs** (`WeakSigns.kt`): an apology, somebody ill, something broken, a refund, a
  "no" near a day, talk of another day, a promise to be in touch. One alone says little. At least
  one of the two has to be of the visit itself, so "sorry, the card machine is broken" leaves it.
  Beside such a promise, "next week" says when the call comes and is no talk of another day.

A sentence that keeps the visit outweighs a call-off without a day: "yours stays as it is", "the
time is the same", "looking forward to it", "see you on Thursday" (`Standing.kt`).

A doubt with no new day takes the date back too: "we might have to move Thursday" or "I'm not sure
Thursday still works" ([Left open](date-words.md#left-open)). A sentence that none of these knows is
no doubt by itself, so the older date stays. A mail that names the new day in a form that the finder
reads is always right, since the newest date shows.

A newer mail also takes back:

- **The due date**, when it says that this bill is cancelled, credited, settled or paid, by the
  rules of [Paid](date-words.md#paid). A failed or part payment, a rest that is still open, a
  deposit and a payment in advance take nothing. "Thank you in advance" only closes a mail. Neither do thanks for another month's bill, when both
  mails name the month.
- **A bill, a renewal or a trial's end** that it [leaves open](date-words.md#left-open), as with
  "please don't pay yet" or "the date may change".
- **The renewal and the trial's end**, when it says that a plan or a trial was cancelled or has
  ended, or no longer renews ("verlängert sich nicht mehr"). "You can cancel" and a changed or
  upgraded plan do not.

## The item

The [Read view](read-view.md#the-item) shows the date as the mail's item: "Due Fri 29 Jan", "Renews
Wed 3 Feb", "Trial ends Mon 1 Feb", or for an event "Fri 12 Mar, 20:00". The time is the one the mail
prints, and the year shows when the day is in another year and six months or more ahead, so a day in
January needs none in December. The pill, Upcoming, both sheets, and reminders follow the same rule.
The detail under it counts the days: "Today", "Tomorrow", or "In 5 days". For a date in the calendar
it says "In your calendar" instead. Both follow the clock, so the item counts down at midnight and
leaves once the day is over. While the conversation of a deadline waits for a
[reminder](reminders.md), the detail names it in place of either: "Reminds you Thu 28 Jan, 8:00".

The date is never cut (`whole` of Core's `MailItem`). Where the button leaves too little room, as for
the time of a reminder on a 320 dp screen or with large text, it goes under the words, and the date and
its detail can each take a second row. The card then grows on the layout-change motion.

The item has at most one button. An event that can still be added has **Add to calendar**. From the
day before an event it can have [**Open ticket**](#the-ticket) instead. A deadline has **Remind
me**, or **Change** while a reminder waits, wherever the message menu offers Remind me. Both open
the app's one [Remind me sheet](reminders.md#what-the-user-sees), and a deadline already in the
calendar keeps them. `dateFace` chooses the detail and the button.

A date that only a mail's own [calendar file](#calendar-files) gave does not show on that mail while
its invite shows or may still come, so the two never show together. Once it is known that no invite
comes, as offline, where every calendar is read-only, or for the user's own invitation, the date
comes in like any other, with **Open ticket** on the day.

A page with a one-time code, a parcel, or an invite of its own does not show the date, also when
those are settled and only a word. While the list's row tells of one, or the invite's file is still
being read, a date that is not on screen waits, so that it does not show for a moment. The other
pages of a conversation all show its date. On a mail that was not delivered or has no reply yet, that
is the item, and the date is a word that opens the same sheet.

## The sheet

A tap on the item or the word, which screen readers hear as "Show the date", opens `DateSheet`. Under the date
it quotes the mail's words with the date marked, or says "From the booking data in this mail". The
sheet belongs to the date it was opened for. It closes and changes nothing once that day is over or
the mail no longer has that date. It does not come back when the screen is recreated.

Its rows are **Change date**, **Add to calendar** or **Remove from calendar**, and **Remove date**.
Add to calendar is left out when the item behind the sheet has that button.

`DateSheet` takes the date and callbacks and knows neither the Read view nor the list.
`MailDateSheet` connects it to the dates and the calendar, so a list row's [date
pill](inbox.md#message-rows) opens the same sheet over the list.

## The calendar

**Add to calendar** asks the calendar first, then opens a sheet with the title, the day and time,
and the calendar, and **Save** writes the event. The title is the booking's name, else the mail's
subject, at most 200 characters. The calendars are those of the mail account's own login that the
user can write to. The one that already holds the event is chosen, else the default, else the first.

- **The time.** An event starts at the time the mail prints, turned into the device's time zone when
  the mail names the place's offset. It lasts as long as the booking data says, else an hour. An
  event without a time takes its days, and a deadline takes its day and blocks no time
  (`MailDate.span`).
- **One event.** The event's uid is a hash, the same on every device, so saving twice writes one
  event. A booking is one event whichever of its sender's mails names it; any other date belongs to
  its mail. A date from a calendar file takes the file's uid. When booking data names that date too
  and nothing is under the file's uid, the booking's own uids are looked up, so a mail with a file
  finds the event an earlier mail of the booking added. A booking with two dates gets one uid per
  day, or per day and time when both are on one day. Any other booking gets one uid for its number
  alone. A date tries both kinds, so a confirmation and a reminder find each other's event
  (`DateUids`), also when only one of them has a file. When the same sender's second file for a
  booking has a uid of its own, it finds the event added at that time under the first. Two mails that
  each give one of the two dates read as one date that moved, until a mail that names both was read. A
  booking that gained or lost a session on a day changes which of the two uids of that day is new; the
  other one is looked up too and counts where its event starts at the date. No server is asked to write
  to anybody.
- **What the device knows.** A date is looked up when the open mail or a sheet shows it. An event that
  starts where the date does marks it saved, also one saved on another device, and a missing event
  unmarks it. An event someone moved elsewhere changes nothing.
- **Travelling.** The device keeps the event's time zone with it (`SavedDate.zone`). A time without
  an offset stays that zone's, so **Change date** after a trip still finds and moves the event. An
  event in UTC names no place, so its times are the device's.
- **Quick taps.** A change shows at once and is sent behind it, one at a time, and only the newest
  of several is sent (`DateEvents`). A refused one goes back, with "Couldn't add it. Try again." or
  "Couldn't remove it. Try again."
- **Offline.** A tap on Add to calendar says "Couldn't add it. Try again." and opens nothing.

**Remove from calendar** destroys the event and leaves the date. **Remove date** takes the date off
the mail and leaves the event.

**Somebody else's entry.** Under a file's uid the calendar can hold the file as the user imported
it. The app changes or removes an event under a file's uid only when this device added it, from the
sheet or the card (`SavedDate.written`), for a mail of the same sender. Any other counts as being in
the calendar: the item says `In your calendar`, nothing is written, and `Remove from calendar` is
not offered. A mail without the file remembers the uid with the date it saved, so this holds after
the mail with the file is gone. For an event added from the sheet the device also keeps the server's
id (`SavedDate.eventId`), so one the user imported after deleting it is theirs. The card keeps no
id.

**Changed meanwhile.** A change of an event names the state of the calendar it was read at
(`ifInState`). When the server answers `stateMismatch`, the event is looked up once more, so one
that another device just turned into a meeting is left alone.

**A meeting or a series.** An event that has participants or repeats is one the user made their own.
The app changes nothing about it: **Change date** leaves it, **Remove from calendar** is not
offered, and the item still says `In your calendar`, wherever the event is.

### The phone's calendar

A login without calendars, or with none it can write to, gets Add to calendar only where the phone
has a calendar app (`PhoneCalendar`). The button opens that app with the title and time filled in.
What the user does there is not known, so the item stays as it was. When the app does not open, a
toast says "Couldn't add it. Try again." and the button stays. The phone is asked about its app each
time a date opens. iOS has no such app wired, so it offers nothing for these logins.

## The ticket

From the day before an event until its day is over, a mail with exactly one PDF has **Open ticket**
on its item, other files aside. It opens the file as a tap on the mail's files does, with the same
toasts. In a conversation the ticket is in the mail that holds the date, whichever page is on
screen, so that mail is loaded if the user has not turned to it. While a mail that lists files
loads, the item has no button, so that one does not turn into another. A mail that lists none is
loaded too, because the list names files only where the server flags the mail, which it may not do
for a PDF shown inline; its item offers Add to calendar meanwhile. The sheet keeps Add to calendar.

## Changing and removing

**Change date** picks a day from today to five years ahead, or to the date itself when that is
later. A date with a time then picks a time, starting on its own, with its odd minute if it has one.
The new date keeps its kind, title, source, and length.

A mail's offset that is not the device's at that time names another place, and stays. The device's
own offset names none, so on another day the time counts as local: a concert at 20:00 stays at 20:00
past a clock change. In an hour the clocks pass twice, both offsets are the device's.
`MailDate.found` keeps the day the mail names while the user's day is another one, and `foundTime`
does so for the time. The seconds of a time stay when the user confirms it. Confirming the same day
and time saves nothing. A day picked before midnight that is past by the time the time step is
confirmed brings back the day step.

The date's event moves along when it still starts where the date did. One that someone moved in the
calendar stays there. A move that is refused keeps the new date and says "Couldn't move it. Try
again." The sheet then offers **Add to calendar**, which moves the event.

**Remove date** takes every date off the mail at once, so a return flight does not take the place of
the outbound one. The toast says "Date removed", and **Undo** puts the dates back as they were. In a
conversation, older mail's dates of the same kinds stay away too, so a reminder's removal does not
bring back the invoice's date. An older date of another kind can then show. The decision keeps the
removed kinds (`DateDecision.removed`), so this holds after a newer finder reads no date in the
mail, and the decision then lasts five years past the last day it took.

`MailDates` saves both decisions before they show, and a later read of the mail or a newer finder
does not undo them. One that cannot be saved, as on a full device, leaves the date as it was and
says "Couldn't save the change." So does an Undo that cannot be saved, which leaves the date off.

## The Upcoming page

`MailScope.Upcoming` is every conversation whose date is today or later, of every kind, from every
folder that counts. `UpcomingSource` in `feature/inbox/data` gives its rows. It takes the mails with
a date still coming from `MailDates`, reads their rows with `MailSource.rowsOf`, and keeps the date
`conversationDate` names, so a row and its open mail name the same date. The soonest comes first. On
one day a date without a time is before the times, and equal ones stand as they arrived, newest
first. A ticket [put away](inbox.md#tickets-on-top) stays until its day is over.

A load brings each of those logins up to date first, so mail that was moved, deleted or read on
another device shows as it is now. An account that is out of reach keeps its rows from the device,
with the usual notice. The device knows every row, so the list is complete after one load and has no
further pages.

A date the user changes or removes moves its row at once. Dates found while the page is open come in
once they have held still for a second, so reading mail ahead does not load the page for every mail.
A date that passes at midnight stays until the next load.

A row names its date where other lists show when the mail came, in the words of its
[pill](#which-date-shows) and without the symbol: "Due tomorrow", "Tomorrow", or "12 Mar". The words
stay in the stronger text color on a read row, TalkBack reads them in that place, and the row has no
date pill. Code and parcel pills, marks, and folders show as on every list. The page has no headings
and no count, and the date sheet opens from the open mail.

Upcoming is not a folder, so filing leaves a row where it is. Archive, Move, and Read later do their
work, and the row shows its new folder at once, so Archive is not offered again. Once the server has
saved the change the page loads again, and the row shows from wherever the mail now is. A refused
change takes back only what it did, so a Read later chosen meanwhile stays, and so does Undo. A
swipe settles back. Mail opened from the page closes when it is filed, as from any list. Lists say
whether they keep filed mail with `MailScope.keepsFiled`.

Trash, Spam, and deleting take the row off for good. The mail of its conversation that stays where
it is, such as a booking behind the reply that was deleted, loses its coming dates as with [**Remove
date**](#changing-and-removing), so the next load does not bring the row back. Undo gives the row
and the dates back, and so does a refusal by the server, also when it comes after a restart. It
takes one toast, the move's own. This is for the whole row, from a swipe, the menu, a selection, or
the open mail's bar. **Delete this message** takes one mail and leaves the conversation and its
dates. In every other list Delete and Spam keep the dates and put the tickets of the mail that stays
away from the top of the Inbox.

`ListBase.upcoming` names the page: "Upcoming", with "Search Upcoming". Of the user's filter pills
it shows Unread and Attachments. The filter panel has no sort, since the order is that of the dates
(`ListKind.Upcoming`). Its search looks through the page's own rows. Without a date still coming it
says "Nothing coming up" and "Dates from your mail will appear here." under the calendar symbol.
Rows don't tell a mail's size or its Bcc recipients, so a filter on either shows no row, as on
Reminders. A filter the rows can answer looks through them too.

## Booking data

Shops, airlines, and hotels add schema.org data to mail for apps. `schemaItems` in
`core/messages/data` reads it, from JSON-LD scripts and from microdata, in one form; parcel tracking
reads the same items. It looks at the first 200,000 characters and returns at most 50 items. It
drops JSON nested past 32 levels and microdata nested past 64 elements. In a body that is cut at the
limit, a microdata item still open there is left out.

**What counts.** Reservations of an event, flight, train, bus, boat, lodging, restaurant, rental
car, or taxi, also inside a `ReservationPackage`. A bare `Event`, `Flight`, or `Invoice` does not,
since newsletters add them to advertise.

**Stamps.** A date or a date and time such as `2027-03-12T20:00:00+01:00`, `…+01`, `T8:00`,
`20270312T200000`, or `12.03.2027 20:00`. When a reservation writes a start that nothing can read,
and no reservation of the mail says more, the words give the event instead.

**Status.** A reservation without a `reservationStatus`, or a confirmed one, counts. A cancelled
one, or one whose event is cancelled or postponed, gives no date and is listed in `calledOff`, with
the day it was for. Any other status, such as pending, gives nothing.

**Cancelled in words.** A booking the data does not call off is off all the same when the subject,
or a sentence about it, says it was cancelled (cancelled, abgesagt, storniert, annulé, annullato,
disdetto) or does not take place, or the subject confirms a cancellation
("Stornierungsbestätigung"). A sentence that names a booked day takes only that day's bookings. Any
other takes all of them when it speaks of the whole booking, or when there is only one. What is
taken gives no date and is listed in `calledOff`. Where the data marks a reservation of the mail as
cancelled, the words add nothing. These silence nothing: a moved or rebooked trip, whose data holds
the new time; a rule, as above; one passenger, seat, ticket or leg of several; and "your flight was
cancelled" when the mail books two. A "replacement" counts as rebooked only beside a word that it was
booked, and a passenger or seat named as the reason ("because a passenger is ill") leaves the
cancellation of the whole booking.

**Time.** A time with an offset such as `+01:00`, or with none, is the clock as the item writes it.
Many shops write a local time and mark it as UTC, so for `Z` and a zero offset the mail's text
decides. The instant then has two readings: the clock as written, and the clock on this device.
*Beside* a day means on a line that prints it; when that line has no clock, also on the line before
and on the two after. The line before does not count when it ends an earlier day's block, such as
the arrival of the leg before, and this day's clocks follow. A reading is confirmed when its day is
printed and its clock is the only one printed beside it, leaving aside the item's own end. A date
without a year counts when day and month fit, and one with two readings when either fits. A date in
a deadline for cancelling ("free cancellation until 11 March") confirms nothing.

Some clocks say nothing about the start and are left out first: those for a gate, boarding, the
doors, a desk, an order, cancelling, opening and closing. So is a check-in, except for a stay, and a
trip's arrival. A clock is named by the words before it on its line, or by the label above it.

| The text | Result |
| --- | --- |
| confirms one reading | that day and time; the offset is the device's, or `+00:00` where the item writes it |
| confirms neither or both, and prints one of the UTC day and the days around it | that day, without a time |
| confirms neither or both, and prints none or several of those days | nothing |

Clocks are read as the phrase finder reads them: "20:00", "8 pm", "20h", "20 Uhr". "20.00" needs a
word of time beside it, such as "um" or "at", and is no amount.

Midnight in the item means a day without a time. For a booking other than a stay, it is a time when
"0:00", "00:00", "0 Uhr", or "midnight" is printed beside the day.

**Bounds.** A start before the day the mail arrived, or more than five years after it, gives
nothing. A length of more than 60 days, or an end that is not after the start, is left out. A
flight, train, bus, or boat has a length only between two offsets other than `Z` and zero, or two
ends read on the device's clock, since its two local clocks can lie in two time zones.

**One booking.** Each entry of `reservationFor` is a reservation of its own. Those with the same
start and title, such as two passengers on a flight, make one date. It keeps the booking of each
(`alsoBooked`), and goes only once a later mail takes back all of them.

`booking` names the same booking in a later mail: the `reservationNumber`, else the `reservationId`,
with the leg of the trip. A flight's leg is the digits of its number, without the airline's code and
leading zeros. A train's or bus's leg is its number. Without a leg the title stands in, and with
neither there is no key. `calledOff` names the key and the day of the time the text confirms, else
the day the item writes, and leaves out a booking that keeps a date that day in the same mail.

## Calendar files

A ticket often comes with an `.ics` file. The open mail shows its invite card, and an event to keep
also gives the mail a date for its row, the top of the Inbox, and Upcoming.

**Which files.** The mail's first calendar file, the one the card shows, up to 128 kB, from a
verified sender, and not on a forward unless forwards count. The server reads it with
`CalendarEvent/parse`; the app has no iCalendar parser. A server without that capability, or an
account without calendars, gives nothing and is asked nothing.

**An event to keep** is one event in the file, neither repeating, by a rule or by listed
occurrences, nor a single occurrence, neither cancelled nor tentative, without a method or with
`publish`, and with no participants besides its organizer, where one without an address counts
(`FileEvents.kt` in `core/calendars/data`, which the card reads too). A meeting invitation gives no
date, whatever its answer. The card offers **Add** for some files that give no date, such as a
repeating event.

**The date** holds the event's day, time, length, and offset, its title up to 200 characters, and
its uid, with `ics:` and the uid as its booking. A named time zone keeps that place's clock. A time
in UTC names no place, so it is read on the device's clock, as on the card. A start before the mail
arrived or more than five years after it gives nothing, as do an unknown time zone and a uid over
1,000 characters.

**A file beside words that take a visit back.** A cancelled visit loses the file's date when the
words name its day or no day. A moved one keeps it, since the file has the new time, also on the day
the words name, as when only the hour changed. "Moved", "rescheduled", and "cancelled and
rescheduled" say so by themselves. "Postponed" needs the mail to say where the new time is:
something attached, or a new day. A mail that says the new date is still to come, or asks the reader
to arrange another day, loses the file's date. A booking that what is attached replaces keeps it.
The older mail of the conversation loses its day either way (see [Which date
shows](#which-date-shows)).

**Booking data and file.** When booking data names the same event, one date stays, as the data reads
it, with the file's uid. The two are the same event when they start at the same time, or up to 15
minutes apart on one day under titles that agree, or with a booking that has no title. Where only
one of them has a time, the day and the titles must agree. Titles compare without case and accents.
A file that cancels such an event contradicts the data, so the mail gives nothing for it. Data that
only calls a booking off adds no date from the file.

**Later mail.** A file of the same sender with the same uid moves the event, and one with the method
`cancel` or a cancelled status calls it off, by the rules of [a later
mail](#a-later-mail-about-the-same-booking).

**One event in the calendar.** The card and the date sheet use the file's uid, so what one saves the
other finds, on every device. The card records what it adds, at the file's day and time, and in the
file's time zone. After **Change date** the date is apart from that event, so the sheet offers **Add
to calendar**, which moves the one event. A change from the sheet makes an open card look again.

**When it is read.** After a body is saved or read ahead, up to five files a request. The record
keeps the file waiting until the server answered, so a finder that reads the body again keeps the
answer and asks nothing. A server out of reach leaves it waiting: it is asked again after a later
list load once nothing else runs, the login whose last such turn lies longest back first, and after
the next launch. A file whose answer cannot be read three times is left until the next launch, but
when the server reads none of several, that counts against none. An error for the method itself,
such as `serverFail`, says nothing about the file and counts against none, so that file is asked
about again. A file the server stopped answering at is asked for after the others too, and on its
own.

## Trying to break it

`HunchDatesTest` holds short mails and conversations on both sides of the [three
points](#when-a-date-shows), and `HunchSmallPrintDatesTest` the small print that leaves a date.
`BreakingDatesTest` holds sentences that look like a date and mean
something else, and
`HostileDatesTest` holds input made to slow or crash the finder. The four `…CorpusTest` classes hold
whole mails in each language, every bill with the footers senders put under one. When a real mail
reads wrongly, add it with made-up names to the corpus of its language, and fix the rule rather than
the sentence.
