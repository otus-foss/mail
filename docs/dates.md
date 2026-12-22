# Dates in mail

Mail reads the dates that matter in a message, such as a ticket or a bill, on the device. Core's
[decision 0023](https://github.com/otus-foss/core/blob/main/docs/decisions/0023-dates-in-mail.md)
says why, and what counts.

`MailDateReader` in `core/dates/data` reads a body as the device keeps it and returns `FoundDates`.
It does not check who sent the mail; its caller does.

- A forward gives nothing, unless forwards count, as they do for parcels on the Dev channel.
- Only what the sender wrote is read. The quoted mail is cut with the splitters in
  `core/messages/domain/quotes`, and lines that start with `>` are left out.
- A mail with a calendar file has no event from its words: the invite card speaks for it.
- When booking data gives or calls off a booking, the words give no event. Deadlines stay.
- A body it cannot read gives no dates.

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
one, or one whose event is cancelled or postponed, gives no date and is listed in `calledOff`. Any
other status, such as pending, gives nothing.

**Time.** The day and time are the clock as the item prints it, with its offset. Many shops write a
local time and mark it as UTC, so for `Z` and a zero offset the mail's text decides:

| The text prints | Result |
| --- | --- |
| the clock as written | that day and time; the offset only if written as `+00:00` |
| the clock the instant has on this device | that day and time, with the device's offset |
| both or neither, on the same day | the day alone |
| both or neither, on different days | nothing |

Midnight counts as a day without a time unless the text prints `0:00` or `00:00`.

**Bounds.** A start before the day the mail arrived, or more than five years after it, gives
nothing. A length of more than 60 days, or an end that is not after the start, is left out.

**One booking.** Reservations with the same start and title, such as two passengers on a flight,
make one date. `booking` is the reservation number with the flight, train, or bus number, or else
the title, so a later cancellation names the same booking.
