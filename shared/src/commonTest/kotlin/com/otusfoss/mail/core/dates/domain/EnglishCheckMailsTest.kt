package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

/** English mails that an outside check read wrongly or missed. */
class EnglishCheckMailsTest {
    @Test
    fun mailsThatWereMissed() =
        check(
            tuesday(
                "offer trial",
                """
                Hi Robin,

                Big news: sign up by January 31, 2027 and get 30 days of Planwise Business for free.

                No credit card needed. Cancel anytime.

                Start your free trial

                Planwise, 12 Example Ave, Springfield. Unsubscribe.
                """.trimIndent(),
                subject = "Try Planwise Business free for 30 days",
            ),
            tuesday(
                "invoice void",
                """
                Hi Priya,

                Harbor Studio has voided invoice INV-0042 for ${'$'}640.00, which was due on Jan 26, 2027. You don't need to pay it.

                Harbor Studio
                """.trimIndent(),
                subject = "Invoice INV-0042 has been voided",
            ),
            tuesday(
                "renewal",
                """
                Dear Mr Patel,

                Thank you for insuring your car with Rookery Insurance.

                Your policy RK-558120 is due for renewal on 20 February 2027. Your renewal price for the year is £412.60. Last year you paid £398.10.

                As you've chosen automatic renewal, you don't need to do anything. If you'd rather not renew, call us before that date.

                Rookery Insurance is a trading name of Example Underwriting Ltd.
                """.trimIndent(),
                "Renewal 2027-02-20",
                subject = "Your car insurance is due for renewal",
            ),
            tuesday(
                "appointment",
                """
                Dear Ms Novak,

                This is a reminder that you have an appointment with Dr. Ellis on Thursday, 21 January 2027 at 10:40 AM.

                Location: Riverside Medical Centre, 2nd floor
                Please arrive 10 minutes early and bring your insurance card.

                If you can't make it, please let us know at least 24 hours in advance, otherwise we may charge a fee.

                Riverside Medical Centre
                """.trimIndent(),
                "Event 2027-01-21 10:40",
                subject = "Appointment reminder",
            ),
            tuesday(
                "appointment",
                """
                Hi Dana,

                You're all set! Here are your appointment details:

                Cut & blow-dry with Mika
                Wednesday, January 27, 2027 at 3:30 PM
                75 min, ${'$'}68

                Fern Hair Studio
                18 Example Street

                Need to change something? Manage your appointment online.
                """.trimIndent(),
                "Event 2027-01-27 15:30",
                subject = "You're booked at Fern Hair Studio",
            ),
            tuesday(
                "train",
                """
                Hi Charlotte,

                Thanks for booking with Railhop. Your tickets are ready.

                Booking reference: 7TR9KL2B

                Outward journey
                Saturday 6 February 2027
                09:12 London Kings Cross to 11:04 Exampleton
                Coach C, seat 41

                Single, Advance Standard, £26.40

                Collect your tickets from any ticket machine, or show the e-ticket in the app.

                Railhop Ltd
                """.trimIndent(),
                "Event 2027-02-06",
                subject = "Your train tickets to Exampleton",
            ),
            tuesday(
                "event registration",
                """
                Hi Yusuf,

                You're registered for Compiler Evening #12.

                When: Thursday, February 4, 2027 at 6:30 PM
                Where: Example Labs, 3rd floor, Main Street 1

                Agenda
                6:30 PM Doors
                7:00 PM Talks
                8:30 PM Snacks

                Can't make it? Please cancel your registration so someone else can take your place.
                """.trimIndent(),
                "Event 2027-02-04 18:30",
                subject = "You're registered for Compiler Evening #12",
            ),
            tuesday(
                "car service",
                """
                Hello Mrs Hale,

                Thank you for booking with Exampleton Autos.

                Your vehicle AB12 CDE is booked in for its MOT on Tuesday 2 February 2027 at 8:30am.

                Please bring your locking wheel nut key. We'll call you when the car is ready.

                Exampleton Autos, Unit 4, Station Road
                """.trimIndent(),
                "Event 2027-02-02 08:30",
                subject = "Your MOT booking",
            ),
            tuesday(
                "technician",
                """
                Hi Bea,

                Good news, your broadband installation is booked.

                Our engineer will visit on Tuesday 26 January 2027 between 8am and 12pm.

                Someone over 18 needs to be at home. The visit usually takes about two hours.

                If you need to change your appointment, visit our website by midday the day before.

                Fibreway Customer Care
                """.trimIndent(),
                "Event 2027-01-26 08:00 240m",
                subject = "Your engineer visit",
            ),
            tuesday(
                "rental car",
                """
                Hi Greta,

                Your booking is confirmed. Here's a summary.

                Pick-up: Friday 9 April 2027, 10:00, Faro Airport
                Drop-off: Friday 16 April 2027, 10:00, Faro Airport
                Car: Small hatchback or similar

                At the counter you'll need your voucher, driving licence and a credit card in the main driver's name.

                Wheelaway
                """.trimIndent(),
                "Event 2027-04-09 10:00",
                subject = "Your car hire booking is confirmed - 88120034",
            ),
            tuesday(
                "vet",
                """
                Hi Olga,

                Biscuit is due for a booster! We've booked an appointment for Biscuit on Saturday 23 January 2027 at 11:20.

                Please bring the vaccination card.

                See you both soon,
                Exampleton Vets
                """.trimIndent(),
                "Event 2027-01-23 11:20",
                subject = "Biscuit's appointment",
            ),
            tuesday(
                "cinema",
                """
                Hi Pia,

                Thanks for your booking!

                The Lighthouse Keeper (12A)
                Saturday 16 January 2027, 20:15
                Screen 3, seats F7, F8

                Booking number: 4410298

                Show this email at the entrance. No need to print it.

                Luxor Cinema Exampleton
                """.trimIndent(),
                "Event 2027-01-16 20:15",
                subject = "Your booking at Luxor Cinema",
            ),
            tuesday(
                "deadline",
                """
                Hi team member,

                Open enrollment for your benefits is here.

                What you need to do: choose your medical, dental and vision plans in the benefits portal.

                The deadline to enroll is January 31, 2027. If you don't enroll by then, you'll have no coverage this year.

                HR Operations
                """.trimIndent(),
                "Due 2027-01-31",
                subject = "Enroll in your 2027 benefits",
            ),
        )
}
