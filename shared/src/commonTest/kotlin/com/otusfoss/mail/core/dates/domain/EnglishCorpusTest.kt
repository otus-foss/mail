package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

/** What stands under a bill, none of which may hide its due date or give another. */
private val STOCK =
    listOf(
        "Please ignore this reminder if you have paid in the last few days.",
        "Thank you for your recent payment. It is included in the balance above.",
        "A late payment charge of £12 may be applied to overdue accounts.",
        "If your payment is not received by the due date, your service may be suspended.",
        "Goods remain our property until payment has been received in full.",
        "Queries about this bill must be raised within 14 days.",
        "If you cancel your Direct Debit, you may lose your discount.",
        "Payments made after 5pm are processed the next working day.",
        "Prices change from 1 April 2027. We have moved to 4 Mill Lane.",
        "You can pay online, by phone or at any bank.",
        "This email was sent on 20 January 2027.",
    ).joinToString("\n")

private fun bill(
    subject: String,
    body: String,
    expected: String,
): DateCase = mail(subject, "$body\n$STOCK", expected)

/** Whole short mails as English senders write them, all arriving on Wednesday 20 January 2027. */
class EnglishCorpusTest {
    @Test
    fun billsGiveTheirDueDate() =
        check(
            bill(
                "Your electricity bill",
                "Hello Robin,\nYour bill for December is ready.\nAmount: £84.60\nPlease pay by 12 February 2027.\n" +
                    "If you have already paid, thank you.",
                "Due 2027-02-12",
            ),
            bill(
                "Invoice INV-2041 from Harbour Design",
                "Invoice number\nINV-2041\nInvoice date\n20 January 2027\nDue date\n19 February 2027\nTotal\n£1,200.00",
                "Due 2027-02-19",
            ),
            bill(
                "Your statement is ready",
                "Statement date: 20 January 2027\nNew balance: \$412.08\nMinimum payment: \$25.00\n" +
                    "Payment due date: 15 February 2027",
                "Due 2027-02-15",
            ),
            bill(
                "Council tax instalment",
                "Your next instalment of £142.00 is due on 1 February 2027. Thank you for your payment of last month.",
                "Due 2027-02-01",
            ),
            bill(
                "Reminder: invoice 7781 is still open",
                "Our records show that invoice 7781 dated 5 December 2026 has not been settled.\n" +
                    "Please transfer the amount no later than 29 January 2027.",
                "Due 2027-01-29",
            ),
            bill(
                "Membership fee 2027",
                "Dear member,\nThe annual fee of CHF 90 is payable by 28 February 2027.\n" +
                    "Payments received after that date incur a CHF 10 charge.",
                "Due 2027-02-28",
            ),
            bill(
                "Action needed: school trip consent",
                "Please sign and return the attached form by Friday 29 January.\nMany thanks, the school office",
                "Due 2027-01-29",
            ),
            bill(
                "Your water bill",
                "Amount due\n£36.20\nDue by\n3 February 2027\nPay online at example.org/pay",
                "Due 2027-02-03",
            ),
            bill(
                "Deposit received, balance outstanding",
                "Your deposit of €200 was paid on 18 January. The balance is due on 10 February 2027.",
                "Due 2027-02-10",
            ),
            bill(
                "Rent for February",
                "Hi both, just a reminder that the rent is due by 1 February 2027. Cheers, Sam",
                "Due 2027-02-01",
            ),
        )

    @Test
    fun plansAndTrialsGiveTheirDay() =
        check(
            mail(
                "Your Cloudbox plan renews soon",
                "Your Cloudbox Plus subscription will automatically renew on 3 February 2027 for \$99.00.\n" +
                    "To avoid being charged, cancel before then.",
                "Renewal 2027-02-03",
            ),
            mail(
                "Upcoming renewal",
                "On 3 February 2027 your plan renews. You will be charged £12.99.",
                "Renewal 2027-02-03",
            ),
            mail(
                "Your domain example.org",
                "Your domain subscription auto-renews on 12 March 2027. No action is needed.",
                "Renewal 2027-03-12",
            ),
            mail(
                "Your free trial",
                "Your free trial of Boardly Pro ends on 29 January 2027. After that your subscription is £8 a month.",
                "TrialEnd 2027-01-29",
            ),
            mail(
                "Welcome to Fitly",
                "Thanks for joining. Your 14-day free trial ends on 3 February 2027. We will remind you before.",
                "TrialEnd 2027-02-03",
            ),
            mail(
                "Membership renewal notice",
                "Cancel by 31 January 2027, otherwise your membership will renew on 1 February 2027.",
                "Renewal 2027-02-01",
            ),
        )

    @Test
    fun visitsGiveTheirDay() =
        check(
            mail(
                "Appointment confirmation",
                "Dear Robin,\nYour appointment with Dr Hill is on 29 January 2027 at 2:30 pm.\n" +
                    "If you need to cancel, please give 24 hours notice.",
                "Event 2027-01-29 14:30",
            ),
            mail(
                "Your table is booked",
                "Good news: your reservation for 4 on Friday 29 January at 19:30 is confirmed.\nSee you soon.",
                "Event 2027-01-29 19:30",
            ),
            mail(
                "Booking confirmation - Lakeside Hotel",
                "Thank you for choosing us.\nCheck-in: 12 February 2027 from 15:00\nCheck-out: 14 February 2027\n" +
                    "Free cancellation until 10 February 2027.",
                "Event 2027-02-12 15:00",
            ),
            mail(
                "Your dental check-up",
                "You have an appointment on 5 February 2027 at 09:15. Please arrive five minutes early.",
                "Event 2027-02-05 09:15",
            ),
            mail(
                "Car service",
                "Your appointment has been scheduled for 3 February 2027 at 8:00 am.\nBring your service book.",
                "Event 2027-02-03 08:00",
            ),
            mail(
                "See you next week",
                "Your appointment\n27 January 2027, 11:00\n12 Example Street",
                "Event 2027-01-27 11:00",
            ),
        )

    @Test
    fun ordersDeliveriesAndOffersGiveNothing() =
        check(
            mail(
                "Order confirmation 55812",
                "Thank you for your order of 20 January 2027.\nEstimated delivery: 26 January 2027.\n" +
                    "You can return your items by 25 February 2027.",
            ),
            mail(
                "Your parcel is on its way",
                "Your order is scheduled for delivery on 22 January between 9 and 12.",
            ),
            mail(
                "Your sofa order",
                "Your sofa is scheduled for 5 February 2027. We will call you the day before.",
            ),
            mail(
                "Last chance: 30% off",
                "Order by 25 January 2027 and save 30% on everything. Offer ends 31 January.",
            ),
            mail(
                "This week at the cinema",
                "New on 29 January: three premieres. Book your seats now.",
                fromList = true,
            ),
            mail(
                "Your reward points",
                "You have 1,250 points. They expire on 31 March 2027.",
            ),
            mail(
                "Tell us what you think",
                "Our survey closes on 29 January 2027. It takes two minutes.",
            ),
        )

    @Test
    fun noticesAndReceiptsGiveNothing() =
        check(
            mail(
                "We are updating our privacy policy",
                "The new policy applies from 1 March 2027. You do not need to do anything.\n" +
                    "If you disagree, you can close your account before 1 March 2027.",
            ),
            mail(
                "Scheduled maintenance",
                "Maintenance is scheduled for 24 January 2027 from 02:00 to 04:00 UTC.",
            ),
            mail(
                "Your application",
                "Thank you for applying. We will reply by 29 January 2027.",
            ),
            mail(
                "Your cancellation",
                "We confirm that your membership will end on 28 February 2027. You keep access until then.",
            ),
            mail(
                "Receipt for your payment",
                "Paid on 19 January 2027. Amount: £12.99. Payment due date: 25 January 2027.",
            ),
            mail(
                "Invoice #1021",
                "Invoice #1021 (January 20, 2027) is due in 30 days.\nTotal: \$500.00",
            ),
            mail(
                "Your invoice",
                "Your invoice was issued on January 20, 2027 and is due upon receipt.",
            ),
            mail(
                "Appointment cancelled",
                "Unfortunately we have to cancel your appointment on 29 January 2027.",
            ),
            mail(
                "Your AutoPay",
                "AutoPay is on. Your payment is scheduled for 1 February 2027. No action is needed.",
            ),
            mail(
                "Account deletion",
                "Your account is scheduled for deletion. You don't need to pay anything before 1 March 2027.",
            ),
        )
}
