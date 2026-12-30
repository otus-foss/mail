package com.otusfoss.mail.core.dates.data

import com.otusfoss.mail.core.dates.domain.FoundDates
import com.otusfoss.mail.core.messages.data.schemaItems
import com.otusfoss.mail.testing.withinTime
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

/** Each mail here is read in one pass: reading it again from every tag or line would take minutes. */
class HostileMailDateTest {
    private val reader = MailDateReader(zone = { TimeZone.of("Europe/Zurich") }) { emptyList() }
    private val item = """<div itemscope itemtype="https://schema.org/EventReservation">"""
    private val script = """<script type="application/ld+json">"""

    private fun quick(
        name: String,
        html: String? = null,
        plain: String? = null,
        subject: String = "Your booking",
    ): FoundDates = withinTime(LIMIT, name) { reader.read(dateMail(plain, html, subject)) }

    @Test
    fun deeplyNestedDataIsDropped() {
        val json = script + "[".repeat(DEEP) + "]".repeat(DEEP) + "</script>"
        assertEquals(FoundDates(), quick("json", json))
        assertTrue(schemaItems(json).isEmpty())
        val tags = item + "<div itemprop=a>".repeat(DEEP)
        assertTrue(schemaItems(tags).isEmpty())
        quick("tags", tags)
    }

    @Test
    fun tenThousandItemsAreCutToFifty() {
        val one = """{"@type":"EventReservation","reservationFor":{"startDate":"2027-03-12"}}"""
        // Small ones, so that all of them fit within what is read.
        val others = List(MANY) { """{"@type":"A"}""" }.joinToString()
        val json = "$script[$one,$others]</script>"
        assertEquals(1, quick("array", json).dates.size)
        assertEquals(50, schemaItems(json).size)
        quick("too long", script + List(MANY) { one }.joinToString(prefix = "[", postfix = "]") + "</script>")
        assertEquals(50, schemaItems("$item</div>".repeat(MANY)).size)
        quick("microdata", "$item</div>".repeat(MANY))
        quick("scripts", "$script$one</script>".repeat(MANY))
        val parts = List(MANY) { """{"@type":"FlightReservation"}""" }.joinToString()
        quick("package", """$script{"@type":"ReservationPackage","subReservation":[$parts]}</script>""")
    }

    /** What is cut off could be the status that calls the booking off. */
    @Test
    fun aBookingThatGoesOnBehindTheCutGivesNoDate() {
        val event =
            """<div itemprop="reservationFor" itemscope itemtype="https://schema.org/Event">""" +
                """<meta itemprop="startDate" content="2027-03-12T20:00:00+01:00"></div>"""
        val status = """<link itemprop="reservationStatus" href="https://schema.org/ReservationCancelled">"""
        assertEquals(1, quick("whole", "$item$event</div>").dates.size)

        assertEquals(FoundDates(), quick("cut", item + event + " ".repeat(200_000) + status + "</div>"))
    }

    @Test
    fun unclosedMarkupIsReadOnce() {
        listOf(
            "<div>",
            "<p hidden>x",
            "<div style=\"display:none\">",
            "<span itemprop=name>",
            item,
            "<script>",
            "<style>",
            "<!--",
            "<![CDATA[",
            "<",
            "<a title=\"",
            "<blockquote type=cite>",
            "<div class=gmail_quote>",
            "</p",
            "&#",
            "&",
            "<a",
            "</blockquote>",
            "<div class=\"a b ",
            "<div class=class=",
        ).forEach { quick(it, item + it.repeat(MEGABYTE / it.length)) }
    }

    @Test
    fun aMegabyteOfAttributesIsReadOnce() {
        listOf("a=b ", "a ", " = ", "x=\"y\" ", "itemprop=name ", "content='").forEach {
            val attributes = it.repeat(MEGABYTE / it.length)
            quick(it, "$item<div $attributes></div></div>")
            quick("itemtype $it", "<div itemscope itemtype=\"${attributes.take(200_000)}\"></div>")
        }
    }

    @Test
    fun hugeStringsAndNumbersAreRead() {
        val huge = "9".repeat(90_000)
        val json =
            """$script{"@type":"EventReservation","reservationNumber":$huge,
            "reservationFor":{"name":"$huge","startDate":"2027-03-12"}}</script>"""
        val date = quick("huge", json).dates.single()
        assertEquals(200, date.title?.length)
        assertEquals("9".repeat(100) + "|" + "9".repeat(200), date.booking)
        quick("start", """$script{"@type":"EventReservation","reservationFor":{"startDate":"$huge"}}</script>""")
    }

    @Test
    fun fiftyUtcBookingsAreSettledWithoutReadingTheTextAgain() {
        val items =
            (1..50).joinToString { number ->
                val start = "2027-03-${10 + number % 20}T20:00:00Z"
                """{"@type":"EventReservation","reservationFor":{"name":"$number","startDate":"$start"}}"""
            }
        // As many dates as a source may hold, each with far too many clocks beside it.
        val dated = "12.03.2027 20:00\n".repeat(99)
        quick("clocks", "$script[$items]</script>", dated + "um 21.00 ".repeat(MEGABYTE / 9))
        quick("lines", "$script[$items]</script>", dated + "20:00\n".repeat(MEGABYTE / 6))
    }

    @Test
    fun aMegabyteOfTextIsReadOnce() {
        val zulu = concert("2027-03-12T20:00:00Z")
        listOf(
            "20:00 ",
            "8 p.m.",
            "20.00.",
            "1",
            "1:",
            "> ",
            "-----Original Message-----\n",
            "On a wrote\n",
        ).plus(QUOTE_LINES).forEach {
            val text = it.repeat(MEGABYTE / it.length)
            quick(it, zulu, text)
        }
        quick("subject", plain = "Hi", subject = "Re: ".repeat(MEGABYTE / 4))
        quick("spaces", plain = "Hi", subject = "Re" + " ".repeat(MEGABYTE))
    }

    @Test
    fun wordsForClocksCancellingAndLifetimesAreReadOnce() {
        val zulu = concert("2027-03-12T20:00:00Z")
        listOf(
            "12.03.2027 doors 19:00 ",
            "gate 1:00 - ",
            "Doors\n19:00\n",
            "your booking was cancelled ",
            "one of your flights ",
            "wurde nicht storniert\n",
            "Le 1 ",
            "Il 1 ",
            "a a a <a@b> ",
            "-----Message\n",
        ).forEach { quick(it, zulu, it.repeat(MEGABYTE / it.length)) }
        val code = "Your code is 482913.\n"
        listOf("it is valid for 1 minute ", "you have 1 minute to enter it ", "Gültigkeit: 1 Minute\n").forEach {
            quick(it, plain = code + it.repeat(MEGABYTE / it.length), subject = "Sign in")
        }
        listOf("<p style=\"font-size:0\">x</p>", "<p style=\"font-size:0\">", "font:    ").forEach {
            quick(it, it.repeat(MEGABYTE / it.length) + zulu)
        }
    }
}

private val QUOTE_LINES =
    listOf("On a wrote:\n\n", "From: a\n", "From: a\n\n\n\n", "From: a\nSubject: b\n")

private const val DEEP = 100_000
private const val MANY = 10_000
private const val MEGABYTE = 1_000_000
private val LIMIT = 5.seconds
