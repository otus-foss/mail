package com.otusfoss.mail.core.dates.data

import com.otusfoss.mail.core.dates.domain.DateKind
import com.otusfoss.mail.core.dates.domain.DateSource
import com.otusfoss.mail.core.dates.domain.FoundDates
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.mail.EmailBodyPart
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes

class MailDateReaderTest {
    private var seenTexts: List<String> = emptyList()
    private var seenArrival: LocalDate? = null
    private var seenFromList = false

    private fun reader(
        vararg phrased: MailDate,
        trackForwards: Boolean = false,
    ) = MailDateReader(
        zone = { TimeZone.of("Europe/Zurich") },
        trackForwards = trackForwards,
    ) { mail ->
        seenTexts = mail.texts
        seenArrival = mail.arrived
        seenFromList = mail.fromList
        phrased.toList()
    }

    private fun words(
        kind: DateKind,
        day: String,
        time: LocalTime? = null,
    ) = MailDate(kind, LocalDate.parse(day), time, source = DateSource.Words("on $day", 0, 1))

    private val booking = concert("2027-03-12T20:00:00+01:00")

    private fun FoundDates.kinds() = dates.map { "${it.kind} ${it.day}" }

    @Test
    fun noDirectionMarkReachesAQuote() {
        val reader = MailDateReader(zone = { TimeZone.of("Europe/Zurich") })
        val marked = "Zahlbar \u202Ebis \u200F29. Januar \u20662027"
        val clean = DateSource.Words("Zahlbar bis 29. Januar 2027", 12, 27)
        val mails =
            listOf(dateMail(plain = marked), dateMail(html = "<p>$marked</p>"), dateMail("Guten Tag", subject = marked))

        mails.forEach {
            assertEquals(
                clean,
                reader
                    .read(it)
                    .dates
                    .single()
                    .source,
            )
        }
    }

    @Test
    fun aMailWithBothPartsGivesBothAsText() {
        reader().read(dateMail(plain = "Due on 29.01.2027", html = "<p>Due on <b>29.01.2027</b></p>"))
        assertEquals(listOf("Due on 29.01.2027", "Due on 29.01.2027"), seenTexts)
        assertEquals(LocalDate(2027, 1, 4), seenArrival)
    }

    @Test
    fun aMailWithOnlyHtmlIsReadAsTextAndForItsBooking() {
        val found = reader().read(dateMail(html = booking))
        assertEquals(listOf("Thank you for your booking."), seenTexts)
        assertEquals(listOf("Event 2027-03-12"), found.kinds())
    }

    @Test
    fun aReplyIsReadWithoutWhatItQuotes() {
        val plain =
            """
            Thanks, I will pay it tomorrow.

            On 3 January 2027, Billing <billing@example.org> wrote:
            > Invoice 4411
            > Due on 29.01.2027
            """.trimIndent()
        val html =
            """<p>Thanks, I will pay it tomorrow.</p><div class="gmail_quote">On 3 January 2027 wrote:
            <blockquote>Due on 29.01.2027 $booking</blockquote></div>"""
        val found = reader().read(dateMail(plain = plain, html = html, subject = "Re: Invoice 4411"))
        assertEquals(List(2) { "Thanks, I will pay it tomorrow." }, seenTexts.map { it.trim() })
        assertEquals(FoundDates(), found)
    }

    @Test
    fun linesQuotedBetweenTheAnswersAreLeftOut() {
        reader().read(dateMail(plain = "> Due on 29.01.2027\nDone already.\n> Anything else?\nNo."))
        assertEquals(listOf("Done already.\nNo."), seenTexts)
    }

    @Test
    fun aForwardGivesNothingUnlessForwardsCount() {
        listOf("Fwd: Your ticket", "WG: Ihr Ticket", "Re: Fwd: Your ticket", "I: Il tuo biglietto").forEach {
            val mail = dateMail(html = booking, subject = it)
            assertEquals(FoundDates(), reader(words(DateKind.Due, "2027-01-29")).read(mail), it)
            assertEquals(1, reader(trackForwards = true).read(mail).dates.size, it)
        }
        listOf("Re: Your ticket", "AW: Ihr Ticket", "Ticket for Friday").forEach {
            assertEquals(1, reader().read(dateMail(html = booking, subject = it)).dates.size, it)
        }
    }

    @Test
    fun aCalendarFileKeepsBookingsAndDeadlinesButNoPhrasedEvent() {
        val invite = listOf(EmailBodyPart("2", name = "invite.ics", type = "text/calendar"))
        val phrased = arrayOf(words(DateKind.Event, "2027-02-01"), words(DateKind.Due, "2027-01-29"))
        assertEquals(
            listOf("Due 2027-01-29"),
            reader(*phrased).read(dateMail(plain = "Hello", attachments = invite)).kinds(),
        )
        assertEquals(
            listOf("Due 2027-01-29", "Event 2027-03-12"),
            reader(*phrased).read(dateMail(html = booking, attachments = invite)).kinds(),
        )
    }

    @Test
    fun bookingDataSpeaksForTheEventAndDeadlinesStay() {
        val phrased = arrayOf(words(DateKind.Event, "2027-02-01"), words(DateKind.Renewal, "2027-04-01"))
        assertEquals(
            listOf("Event 2027-03-12", "Renewal 2027-04-01"),
            reader(*phrased).read(dateMail(html = booking)).kinds(),
        )
        val cancelled = concert("2027-03-12", ""","reservationNumber":"A1","reservationStatus":"Cancelled"""")
        val found = reader(*phrased).read(dateMail(html = cancelled))
        assertEquals(listOf("Renewal 2027-04-01"), found.kinds())
        assertEquals(listOf("A1|the paper lanterns"), found.calledOff.map { it.booking })
        // A bare event is no booking, so the mail's words still speak.
        val bare = jsonLdMail("""{"@type":"MusicEvent","name":"The Paper Lanterns","startDate":"2027-03-12"}""")
        assertEquals(
            listOf("Event 2027-02-01", "Renewal 2027-04-01"),
            reader(*phrased).read(dateMail(html = bare)).kinds(),
        )
    }

    @Test
    fun aReservationThatGivesNothingStillSilencesAPhrasedEvent() {
        val words = "Your booking for 12 March 2027. Due date: 29.01.2027"
        val real = MailDateReader(zone = { TimeZone.of("Europe/Zurich") })

        fun read(reservation: String) =
            real.read(dateMail(plain = words, html = "<p>$words</p>${jsonLdMail(reservation)}")).kinds()

        // Without booking data the words give both.
        assertEquals(listOf("Due 2027-01-29", "Event 2027-03-12"), real.read(dateMail(plain = words)).kinds())
        listOf("Cancelled", "ReservationPending").forEach {
            val reservation =
                """{"@type":"EventReservation","reservationStatus":"$it","reservationFor":{"startDate":"2027-03-12"}}"""
            assertEquals(listOf("Due 2027-01-29"), read(reservation), it)
        }
        assertEquals(listOf("Due 2027-01-29"), read("""{"@type":"FlightReservation"}"""))
    }

    @Test
    fun datesComeSoonestFirstWithADayBeforeItsTimes() {
        val found =
            reader(
                words(DateKind.Due, "2027-03-12", LocalTime(9, 0)),
                words(DateKind.TrialEnd, "2027-03-12"),
                words(DateKind.Due, "2027-02-01"),
            ).read(dateMail(plain = "Hello"))
        assertEquals(
            listOf("2027-02-01 null", "2027-03-12 null", "2027-03-12 09:00"),
            found.dates.map {
                "${it.day} ${it.time}"
            },
        )
    }

    @Test
    fun aMailFromAListSaysSo() {
        reader().read(dateMail(plain = "News").copy(listId = "News <news.example.org>"))
        assertTrue(seenFromList)
    }

    @Test
    fun nothingItCannotReadMakesItThrow() {
        val due = words(DateKind.Due, "2027-01-29")
        assertEquals(FoundDates(), reader(due).read(dateMail(plain = "Hi", receivedAt = "yesterday")))
    }

    @Test
    fun wordsThatCannotBeReadLoseNeitherTheBookingNorTheCode() {
        val reader = MailDateReader(zone = { TimeZone.of("Europe/Zurich") }, written = { error("broken") })
        val code = "Your sign-in code is 482913. It is valid for 10 minutes."
        val found = reader.read(dateMail(plain = code, html = "<p>$code</p>$booking", subject = "Sign in"))

        assertEquals(listOf("Event 2027-03-12"), found.kinds())
        assertEquals(10.minutes, found.codeLifetime)
    }

    @Test
    fun howLongAOneTimeCodeWorksComesWithTheDates() {
        val code = dateMail(plain = "Your sign-in code is 482913. It is valid for 10 minutes.", subject = "Sign in")

        assertEquals(10.minutes, reader().read(code).codeLifetime)
        assertEquals(null, reader().read(dateMail(plain = "Your code is 482913.")).codeLifetime)
        assertEquals(null, reader().read(code.copy(listId = "News <news.example.org>")).codeLifetime)
    }

    @Test
    fun theWordsOfAMailAreReadWithoutAnyWiring() {
        val found =
            MailDateReader(
                zone = { TimeZone.of("Europe/Zurich") },
            ).read(dateMail(plain = "Payable by 29 January 2027"))
        assertEquals(listOf("Due 2027-01-29"), found.kinds())
    }

    @Test
    fun aLabelWithAPastDaySaysTheBillIsPaid() {
        val real = MailDateReader(zone = { TimeZone.of("Europe/Zurich") })
        val paid = listOf("Paid on:", "Date paid:", "Bezahlt am:", "Payée le :", "Réglée le :", "Pagata il:")
        paid.forEach {
            val body = "Invoice 42\n$it 3 January 2027\nDue date: 29 January 2027"
            assertEquals(emptyList(), real.read(dateMail(plain = body)).dates, it)
        }
        val ahead = "Invoice 42\nPaid on: 3 February 2027\nDue date: 29 January 2027"
        assertEquals(1, real.read(dateMail(plain = ahead)).dates.size)
    }

    @Test
    fun aQuestionOrARequestInTheOtherPartKeepsTheBill() {
        val real = MailDateReader(zone = { TimeZone.of("Europe/Zurich") })
        val due = "Due date: 29 January 2027"
        val asked = dateMail(plain = "Paid on 3 January 2027?\n$due")
        val inHtml =
            dateMail(plain = "Paid on: 3 January 2027\n$due", html = "<p>Please pay £84.00 by 29 January 2027.</p>")

        listOf(asked, inHtml).forEach { assertEquals(listOf("Due 2027-01-29"), real.read(it).kinds()) }
    }
}
