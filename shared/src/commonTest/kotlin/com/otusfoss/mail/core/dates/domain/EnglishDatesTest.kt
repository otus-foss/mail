package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

private const val DUE = "Due 2027-01-29"
private const val RENEWAL = "Renewal 2027-02-03"
private const val TRIAL = "TrialEnd 2027-02-01"

class EnglishDatesTest {
    @Test
    fun dueDates() =
        check(
            DateCase("due", "Due 29 Jan 2027", DUE),
            DateCase("due on", "Your invoice is due on 29 January 2027.", DUE),
            DateCase("due date with colon", "Due date: January 29, 2027", DUE),
            DateCase("payment due", "Payment due: Friday, 29 January", DUE),
            DateCase("payment due date", "Payment due date: 29.01.2027", DUE),
            DateCase("amount due with money", "Amount due: CHF 84.60 by 29/01/2027", DUE),
            DateCase("balance due", "Balance due by the 29th of January", DUE),
            DateCase("pay by", "Please pay by 2027-01-29.", DUE),
            DateCase("pay before", "Pay before Jan 29th.", DUE),
            DateCase("a verb and by", "Please pay CHF 84.60 by 29 January 2027.", DUE),
            DateCase("a verb after by", "By 29 January 2027 please settle the account.", DUE),
            DateCase("submit by", "Submit by 29-Jan-2027", DUE),
            DateCase("respond by", "Please respond by Friday 29 January.", DUE),
            DateCase("rsvp by", "RSVP by 29 January", DUE),
            DateCase("deadline", "Reply deadline: 29 January 2027.", DUE),
            DateCase("date before is due", "29 January 2027 is due for the second instalment.", DUE),
            DateCase("US order, only way", "Due on 01/29/2027", DUE),
            DateCase("an abbreviation between sentences", "Dear Dr. Frei, payment is due on 29 Jan.", DUE),
            DateCase("a label over its date", "Due date\n29 January 2027\nThank you.", DUE),
            DateCase("a past date drops out", "It was due on 5 January, please pay by 29 January.", DUE),
            DateCase("two readings, one weekday", "Due date: Tue 02/03/2027", "Due 2027-03-02"),
            DateCase("two readings agree elsewhere", "Due 02/03/2027. Pay by 2 March 2027.", "Due 2027-03-02"),
            DateCase("equal numbers", "Due date: 02/02/2027", "Due 2027-02-02"),
        )

    @Test
    fun renewalsAndTrials() =
        check(
            DateCase("renews on", "Your subscription renews on 3 February 2027.", RENEWAL),
            DateCase("will automatically renew", "Your plan will automatically renew on 3 Feb.", RENEWAL),
            DateCase("auto-renews", "Membership auto-renews on 3 February.", RENEWAL),
            DateCase("next billing date", "Plan: Plus\nNext billing date: 3 February 2027", RENEWAL, "Your plan"),
            DateCase("next charge", "Your plan is Plus.\nNext charge: 3 February", RENEWAL, "Your plan"),
            DateCase("money before on", "You will be charged CHF 9.90 on 3 February for your plan.", RENEWAL),
            DateCase("date first", "On 3 February your subscription will renew.", RENEWAL),
            DateCase("within a year", "Your licence renews on 5 December.", "Renewal 2027-12-05"),
            DateCase("passed lately", "Your licence renews on 5 January."),
            DateCase("free trial ends", "Your free trial ends on 1 February.", TRIAL),
            DateCase("trial expires", "The trial period expires 1 February 2027.", TRIAL),
            DateCase("trial end date", "Trial end date: 1 February 2027", TRIAL),
            DateCase("date before trial", "On 1 February your free trial ends.", TRIAL),
            DateCase(
                "a trial and its renewal on one day",
                "Your free trial ends on 1 February. Your plan renews on 1 February.",
                TRIAL,
            ),
        )

    @Test
    fun events() =
        check(
            DateCase("your appointment on", "Your appointment on 29 January at 14:30.", "Event 2027-01-29 14:30"),
            DateCase("appointment colon", "Appointment: Friday 29 January, 2:30 PM", "Event 2027-01-29 14:30"),
            DateCase("scheduled for", "The inspection is scheduled for 29 January.", "Event 2027-01-29"),
            DateCase(
                "reservation for people",
                "Your reservation for 4 people on Friday 29 January at 7pm.",
                "Event 2027-01-29 19:00",
            ),
            DateCase(
                "a range",
                "Your booking is confirmed for 29 January, 14:30-15:30.",
                "Event 2027-01-29 14:30 60m",
            ),
            DateCase("travel date", "Travel date: 12 March 2027", "Event 2027-03-12"),
            DateCase(
                "two times keep the day",
                "Appointment date: 29 January at 14:00. Your appointment is on 29 January at 15:00.",
                "Event 2027-01-29",
            ),
        )

    @Test
    fun nothingForDates() =
        check(
            DateCase("no phrase", "See you on 29 January 2027."),
            DateCase("valid until", "Your ticket is valid until 29 January 2027."),
            DateCase("expires on", "Your domain expires on 29 January 2027."),
            DateCase("offer ends", "Offer ends 29 January."),
            DateCase("order by", "Order by 29 January for free returns."),
            DateCase("book by", "Book by 29 January and pay later."),
            DateCase("until alone", "Our office is closed until 29 January."),
            DateCase("by without a verb", "We are away by 29 January."),
            DateCase("due to", "Due to 29 January being a holiday, we are closed."),
            DateCase("two readings", "Due date: 02/03/2027"),
            DateCase("two readings, one in the past", "Due 10/12/2027", arrived = "2027-11-01"),
            DateCase("short year with slashes", "Due 29/01/27"),
            DateCase("two different days", "Due 29 January 2027. Payment due: 5 February 2027."),
            DateCase("wrong weekday", "Due on Monday 29 January 2027."),
            DateCase("yearless and last week", "Payment due 5 January."),
            DateCase("before the mail", "Due 5 January 2027."),
            DateCase("more than five years", "Due 29 January 2035."),
            DateCase("over six months without a year", "Due 29 October."),
            DateCase("no such day", "Due 31 February 2027."),
            DateCase("relative", "Payment is due in 30 days."),
            DateCase("a sentence between", "Please see the amount due. 29 January 2027 we met."),
            DateCase("too many words", "The deadline to hand over all keys is 29 January."),
        )

    @Test
    fun nothingForPartsAndTables() =
        check(
            DateCase("a version", "Due: 1.2.2027.4"),
            DateCase("a longer path", "Due 12/01/2027/8"),
            DateCase("a file name", "Due: invoice_2027-01-29.pdf"),
            DateCase("an invoice number", "Deadline INV-2027-01-29"),
            DateCase("two columns", "Invoice date Due date\n15.01.2027 29.01.2027", "Due 2027-01-29"),
            DateCase("stacked columns", "Invoice date\nDue date\n15.01.2027\n29.01.2027"),
            DateCase("two dates after one label", "Due date: 29.01.2027 15.02.2027"),
            DateCase("a choice of two", "Please pay by 29 January or 5 February."),
            DateCase("a label over a sentence", "Due date\n29 January is when we meet"),
            DateCase("a delivery", "Your parcel is due on 29 January."),
            DateCase("a delivery booked", "Delivery is scheduled for 29 January."),
            DateCase("a payment booked", "The payment is scheduled for 29 January."),
            DateCase("a booking date", "Booking date: 29 January"),
            DateCase("when someone booked", "Your booking was made on 29 January."),
            DateCase("a plan that ends", "Your plan ends on 3 February."),
            DateCase("a renewal of nothing", "Next payment: 3 February"),
        )
}
