package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

private const val BILL = "Please pay by 29 January."
private const val PRINTED = "Due date: 29 January 2027"
private const val DUE = "Due 2027-01-29"
private const val PLAN = "Your plan renews on 3 February."
private const val RENEWAL = "Renewal 2027-02-03"
private const val VISIT = "Your appointment on 29 January."
private const val EVENT = "Event 2027-01-29"

class DateGuardsTest {
    @Test
    fun offers() =
        check(
            DateCase("discount", "Get a discount if you pay by 29 January."),
            DateCase("percent off", "20% off: your payment is due on 29 January."),
            DateCase("Skonto", "Mit 2 % Skonto zahlbar bis 29.01."),
            DateCase("harmless words", "Our salesperson says the ideal payment date: pay by 29 January.", DUE),
            DateCase("another sentence", "Ask about discounts. $BILL", DUE),
        )

    @Test
    fun paid() =
        check(
            DateCase("has been paid", "Your invoice has been paid. $BILL"),
            DateCase("paid in full", PRINTED, subject = "Paid in full"),
            DateCase("received", PRINTED, subject = "We have received your payment"),
            DateCase("a receipt", PRINTED, subject = "Your receipt"),
            DateCase("Zahlungsbestätigung", "Zahlbar bis 29.01.", subject = "Zahlungsbestätigung"),
            DateCase("if you already paid", "If your payment has been received, ignore this. $BILL", DUE),
            DateCase("Falls", "Falls die Rechnung bereits bezahlt ist: danke. Zahlbar bis 29.01.", DUE),
            DateCase("not paid", "Your invoice has not been paid. $BILL", DUE),
            DateCase("unpaid", "This invoice is unpaid. $BILL", DUE),
            DateCase("noch kein Eingang", "Wir haben noch keinen Zahlungseingang. Zahlbar bis 29.01.", DUE),
            DateCase("leaves renewals", "Payment received. $PLAN", RENEWAL),
        )

    @Test
    fun ended() =
        check(
            DateCase("will not renew", "Your plan will not renew. Renewal date: 3 February"),
            DateCase("has been cancelled", "Your subscription has been cancelled. Next billing date: 3 February"),
            DateCase("gekündigt", "Ihr Vertrag wurde gekündigt. Nächste Abbuchung: 03.02."),
            DateCase("ends on", "Your subscription ends on 3 February. $PLAN"),
            DateCase("endet am", "Dein Abo endet am 01.03. Nächste Zahlung: 03.02."),
            DateCase("a cancelled trial", "Your trial has been cancelled. Your free trial ends on 1 February."),
            DateCase("how to cancel", "$PLAN You can cancel any time before then.", RENEWAL),
            DateCase("wie kündigen", "$PLAN Sie können jederzeit kündigen.", RENEWAL),
            DateCase("if you cancel", "If you cancel, your plan will not renew. $PLAN", RENEWAL),
            DateCase("cancel first", "Cancel before 3 February and your plan will not renew. $PLAN", RENEWAL),
        )

    @Test
    fun calledOff() =
        check(
            DateCase("subject", VISIT, subject = "Appointment cancelled"),
            DateCase("subject moved", VISIT, subject = "Your appointment has moved: rescheduled"),
            DateCase("abgesagt", VISIT, subject = "Termin abgesagt"),
            DateCase("stated", "$VISIT It has been cancelled."),
            DateCase("stated in German", "Ihr Termin am 29.01. wurde leider abgesagt."),
            DateCase("must cancel", "$VISIT We had to reschedule it."),
            DateCase("alone on its line", "CANCELLED\n$VISIT"),
            DateCase("how to change", "$VISIT If you need to cancel or reschedule, call us.", EVENT),
            DateCase("free cancellation", "$VISIT Free cancellation until 27 January.", EVENT),
            DateCase("we moved office", "We moved to a new office. $VISIT", EVENT),
            DateCase("leaves deadlines", "$BILL Your appointment has been cancelled.", DUE),
        )

    @Test
    fun listsAndReplies() =
        check(
            DateCase("a list's bill", BILL, DUE, subject = "Your invoice for January", fromList = true),
            DateCase("a German bill", "Zahlbar bis 29.01.", DUE, subject = "Stromrechnung", fromList = true),
            DateCase("a list's renewal", PLAN, RENEWAL, subject = "Your subscription", fromList = true),
            DateCase("a list's news", BILL, subject = "January news", fromList = true),
            DateCase("a list's event", VISIT, subject = "Your invoice", fromList = true),
            DateCase("a reply's subject", "See below.", subject = "Re: invoice due 29 January 2027"),
            DateCase("a forward's subject", "See below.", subject = "WG: Zahlbar bis 29.01.2027"),
            DateCase("a list's reply", BILL, subject = "Re: your invoice", fromList = true),
            DateCase("a subject", "See below.", DUE, subject = "Invoice due 29 January 2027"),
            DateCase("a reply's own text", BILL, DUE, subject = "Re: hello"),
        )

    @Test
    fun oneDayForEachKind() =
        check(
            DateCase("subject and body agree", BILL, DUE, subject = "Due 29 January"),
            DateCase("subject and body differ", BILL, subject = "Due 30 January"),
            DateCase("a due date and a visit", "$BILL $VISIT", "$DUE, $EVENT"),
            DateCase("soonest first", "$PLAN $BILL", "$DUE, $RENEWAL"),
            DateCase("a deadline has no time", "Please pay by 29 January at 14:00.", DUE),
            DateCase("too many dates", "$BILL\n" + "01.02.2027 x\n".repeat(101)),
        )
}
