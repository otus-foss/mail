# Dates in mail

Mail can name a day that matters: a bill's due date, a renewal, the end of a free trial, a ticket, or
an appointment. The device reads it from the mail. Core's
[decision 0023](https://github.com/otus-foss/core/blob/main/docs/decisions/0023-dates-in-mail.md)
says why, and what counts. `core/dates/domain` holds what such a date is (`MailDate`). The device
keeps the dates it finds, and no screen shows them yet.

`MailDateReader` in `core/dates/data` reads a body as the device keeps it and returns `FoundDates`.
It does not check who sent the mail; its caller does.

- A forward gives nothing, unless forwards count, as they do for parcels on the Dev channel. Then
  its quoted mail is read too.
- Only what the sender wrote is read. The reader cuts harder than the Read view's fold, since a
  date from quoted mail would pass as the sender's. From the HTML it takes every blockquote, the
  quote blocks of Gmail and Yahoo, and everything from an Outlook header on. A text ends at an
  "Original Message" line, an "On … wrote:" line over unmarked text, or Outlook's fields (a From
  line with a sent or subject line under it), in English, German, French, or Italian. Lines that
  start with `>` are left out.
- When a text was cut and the HTML shows no quote, the booking data in the HTML is not read.
- A mail with a calendar file has no event from its words: the invite card speaks for it.
- When the booking data holds a reservation, the words give no event, also when the reservation is
  cancelled, pending, or gives no date. Deadlines stay.
- A body it cannot read gives no dates.

## What is kept

`DateServices` in `app` reads each body after it is saved, both the one an open fetched and those
downloaded ahead. At launch it shows the dates kept before, and three seconds later reads the
bodies on the device that have no record of the current finder.

- **Records.** `DateRecords` keeps one `DateRecord` per mail in the [cache](storage.md): the finder
  version, when the mail arrived, the sender's verified domain, and what was found. A mail that
  gave nothing has a record too, so it is not read again.
- **Senders.** Only a sender whose domain the user's server verified (DMARC) gives dates or calls
  them off. Any other mail keeps only how long its one-time code works. While the login's server or
  the mail's sender is unknown, the mail gets no record, and a later run reads it.
- **Decisions.** A date the user changes or removes is kept as a `DateDecision` in the `mail_dates`
  store, and written before the screen shows it. It replaces what the finder reads in that mail,
  also on a later read, and a later mail takes nothing back from it.

`MailDates` in `core/dates/presentation` is what screens read (`services.dates.kept`). It answers
with every date of a mail, past ones too.

### A later mail about the same booking

`datesThatCount` takes dates back that a later mail moved or called off. The two mails must be on
the same login, from the same verified domain, and name the same booking. A date the later mail
repeats stays, such as the other leg of a round trip. A booking that is confirmed again after it
was called off shows the new date.

### How long

A record is trimmed 90 days after the end of its last date's day, or 90 days after the mail arrived
when that is later. A mail that calls a booking off stays for five years and 90 days after it
arrived, since the date it took back can be that far ahead. A decision goes 90 days after the last
day it named. Removing an account drops its records and decisions.

### The switch and a new finder

**Find dates in mail** in Settings › Mail behavior turns this off. Nothing is then read or saved,
and no screen gets a date. What was kept stays, and turning it on shows it again and reads what is
missing.

A newer finder version reads again the bodies still on the device. A record whose body was already
trimmed keeps what the older finder found.

## Dates in the words

`findWrittenDates` takes a `DateMail`: the subject, each body part as text, the day the mail
arrived, and whether a mailing list sent it. It reads English, German, French, and Italian. It
gives a date only beside a phrase that says what the date is for, soonest first and at most one of
each kind. A wrong date is worse than none, so any doubt gives nothing.

The caller passes the sender's own words. It leaves out quoted mail and forwards, and decides
whether the sender can be trusted.

1. **Reading.** Each source is read up to 64,000 characters, and a line the cut may have broken is
   dropped. Of the bodies, the first eight are read. A source with more than 100 dates is a table
   or a calendar and gives nothing. The subject of a reply or a forward is not read.
2. **Written dates.** `2027-01-29`, dotted day first (`29.01.2027`, `29.01.`), slashed or dashed
   with a four-digit year, and month names. `10/12/2027` keeps both readings until another mention
   or a weekday settles it. A date without a year is the next such day within 184 days, or 366 for
   a renewal. A date before the arrival, more than five years after it, or on the wrong weekday
   does not count.
3. **Phrases.** Each kind has its own phrases, in `DuePhrases.kt`, `RenewalPhrases.kt`,
   `TrialPhrases.kt`, and `EventPhrases.kt`. Only a colon, a dash, a weekday, an amount, and up to
   three small words may stand between a phrase and its date. Some phrases may follow the date. A
   label alone on its line may take the date on the next line, but not the first of a column of
   dates.
4. **Context.** A renewal needs mail that speaks of a subscription or contract. "by", "bis", and
   "entro" need a verb of paying or handing in. The Italian "scadenza" needs a word about a bill,
   since it also means expiry. An event's time is read from right after its date.
5. **Doubts.** These give nothing:
   - an offer in the date's sentence;
   - a due date on a paid bill, or beside money coming back, a moved deadline, or "nothing is due";
   - a renewal or trial that was cancelled or will not renew;
   - an event that was cancelled, moved, or never confirmed;
   - from a mailing list, any event, and any deadline unless the subject speaks of a bill, a
     payment, a subscription, or a trial.
6. **Agreement.** All mentions of a kind must fit one day. Two different times leave an event
   without a time. A trial and a renewal on the same day are the trial.

Each date keeps the words it was read from, at most about 120 characters, with the place of the
date in them. A body is quoted before the subject.

Raise `DATE_FINDER_VERSION` when a rule changes, so mail on the device is read again.

## Booking data

Shops, airlines, and hotels add schema.org data to mail for apps. `schemaItems` in
`core/messages/data` reads it, from JSON-LD scripts and from microdata, in one form; parcel
tracking reads the same items. It looks at the first 200,000 characters and returns at most 50
items. It drops JSON nested past 32 levels and microdata nested past 64 elements. In a body that is
cut at the limit, a microdata item still open there is left out.

**What counts.** Reservations of an event, flight, train, bus, boat, lodging, restaurant, rental
car, or taxi, also inside a `ReservationPackage`. A bare `Event`, `Flight`, or `Invoice` does not,
since newsletters add them to advertise.

**Status.** A reservation without a `reservationStatus`, or a confirmed one, counts. A cancelled
one, or one whose event is cancelled or postponed, gives no date and is listed in `calledOff`, with
the day it was for. Any other status, such as pending, gives nothing.

**Time.** A time with an offset such as `+01:00`, or with none, is the clock as the item writes
it. Many shops write a local time and mark it as UTC, so for `Z` and a zero offset the mail's text
decides. The instant then has two readings: the clock as written, and the clock on this device.
*Beside* a day means on a line that prints it, on the line before, or on the two after. A reading is
confirmed when its day is printed and its clock is the only one printed beside it, leaving aside the
item's own end. A date without a year counts when day and month fit, and one with two readings when
either fits.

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
start and title, such as two passengers on a flight, make one date.

`booking` names the same booking in a later mail: the `reservationNumber`, else the `reservationId`,
with the leg of the trip. A flight's leg is the digits of its number, without the airline's code and
leading zeros. A train's or bus's leg is its number. Without a leg the title stands in, and with
neither there is no key. `calledOff` names the key and the day the item writes, and leaves out a
booking that keeps a date that day in the same mail.

## Trying to break it

`BreakingDatesTest` holds sentences that look like a date and mean something else, and
`HostileDatesTest` holds input made to slow or crash the finder. When a real mail reads wrongly,
add its sentence, with made-up names, to the first.
