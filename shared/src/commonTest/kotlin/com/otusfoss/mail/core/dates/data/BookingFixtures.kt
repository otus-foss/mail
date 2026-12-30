package com.otusfoss.mail.core.dates.data

import com.otusfoss.mail.core.dates.domain.DateMail
import com.otusfoss.mail.core.dates.domain.FoundDates
import com.otusfoss.mail.core.messages.data.schemaItems
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

/** The day the made-up booking mails arrive. */
internal val ARRIVED = LocalDate(2027, 1, 4)

/** The bookings in [html], whose mail prints [text], on a device in [zone]. */
internal fun bookings(
    html: String,
    vararg text: String,
    zone: String = "Europe/Zurich",
): FoundDates = bookingDates(schemaItems(html), DateMail("", text.toList(), ARRIVED), TimeZone.of(zone)).found

/** Each date as one line of the parts it has, such as `2027-03-12 | 20:00 | +01:00 | 180 | Title | KEY`. */
internal fun FoundDates.lines(): List<String> =
    dates.map {
        listOfNotNull(it.day, it.time, it.offset, it.minutes, it.title, it.booking).joinToString(" | ")
    }

/** A whole mail body with [json] as its booking data. */
internal fun jsonLdMail(json: String) =
    """
    <html><head><meta charset="utf-8"><script type="application/ld+json">$json</script></head>
    <body><table><tr><td><p>Thank you for your booking.</p></td></tr></table></body></html>
    """

/** A whole mail body with [items] as microdata inside a layout table. */
internal fun microdataMail(items: String) =
    """
    <!DOCTYPE html><html><head><style>td { padding: 0 }</style></head><body>
    <!--[if mso]><table><tr><td><![endif]-->
    <table class="item-list"><tr><td><p>Thank you for your booking.<br>$items</td></tr></table>
    </body></html>
    """

/** An event reservation in JSON-LD that starts at [start], with [extra] properties of the reservation. */
internal fun concert(
    start: String,
    extra: String = "",
) = jsonLdMail(
    """{"@context":"https://schema.org","@type":"EventReservation"$extra,
        "reservationFor":{"@type":"MusicEvent","name":"The Paper Lanterns","startDate":"$start"}}""",
)
