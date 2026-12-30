package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

class EnglishMailsTest {
    @Test
    fun aUtilityBill() =
        check(
            DateCase(
                "utility bill",
                """
                Dear Sam,

                Your electricity bill for December is ready. Here is a summary of your account.

                Account number    88 1204 77
                Invoice date      12 January 2027
                Billing period    1 December 2026 - 31 December 2026
                Amount due        CHF 84.60
                Due date          29 January 2027

                Please pay by 29 January 2027 to avoid a late fee of CHF 20. If you have already paid,
                please ignore this message. You can view your bill at https://example.org/bills/881204.

                Kind regards
                Birchwood Energy

                Birchwood Energy, Lantern Road 4, 8000 Zurich. Tariffs are valid until 31 December 2027.
                Version 2.4.1 of our terms applies since 01.03.2025. Questions? Call 044 555 01 23.
                """.trimIndent(),
                "Due 2027-01-29",
                subject = "Your December electricity bill",
            ),
        )

    @Test
    fun aTrialAboutToEnd() =
        check(
            DateCase(
                "trial",
                """
                Hi Alex,

                Thanks for trying Quill Notes Plus. Your free trial ends on 1 February 2027, and your plan
                renews on 1 February 2027 at CHF 9.00 per month. You will be charged on 1 February unless
                you cancel before then. You can cancel any time in your settings.

                The Quill team

                You receive this because you started a trial on 2 January 2027.
                Quill Notes, 12 Example Street, Dublin. Privacy policy updated January 2026.
                """.trimIndent(),
                "TrialEnd 2027-02-01",
                subject = "Your trial ends soon",
            ),
        )

    @Test
    fun aNewsletterWithASale() =
        check(
            DateCase(
                "newsletter",
                """
                Hello friends,

                Our winter sale is on! Save up to 40% on coats and boots until 31 January.
                Order by 29 January for delivery before the weekend. Offer ends 31 January 2027.

                New in the shop
                Wool scarf      CHF 39.00
                Rain jacket     CHF 120.00

                Join our open evening on 12 February 2027 from 18:00.

                Unsubscribe any time. Northfield Outfitters, 3 Hill Lane, Bern.
                Prices valid while stocks last. Sale payment due on collection by 31 January.
                """.trimIndent(),
                subject = "Winter sale: 40% off",
                fromList = true,
            ),
        )
}
