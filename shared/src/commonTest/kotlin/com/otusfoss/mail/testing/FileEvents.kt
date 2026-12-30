package com.otusfoss.mail.testing

/**
 * One event as `CalendarEvent/parse` reads it from a file, a ticket's by default. [more] is more of
 * its properties, each ending in a comma.
 */
internal fun fileEvent(
    uid: String = "t-1",
    start: String = "2027-03-12T20:00:00",
    zone: String? = "Europe/Zurich",
    duration: String = "PT3H",
    title: String = "Nachtfalter",
    allDay: Boolean = false,
    more: String = "",
): String {
    val place = if (zone == null) "" else """"timeZone": "$zone", """
    return """{"@type": "Event", "uid": "$uid", "title": "$title", "start": "$start", $place""" +
        """"duration": "$duration", $more"showWithoutTime": $allDay}"""
}
