package com.otusfoss.mail.feature.read.data

import com.otusfoss.core.jmap.calendars.Calendar
import com.otusfoss.core.jmap.calendars.InvitationFile
import com.otusfoss.mail.core.calendars.data.preferred
import com.otusfoss.mail.core.calendars.data.writable

/** One calendar [file] a mail from [sender] brought, with the user's [calendars], which it can go to. */
internal class InviteLookup(
    val file: InvitationFile,
    val calendars: List<Calendar>,
    val sender: String,
) {
    /** The calendars an invitation can go to. */
    val writable: List<Calendar> = calendars.writable()

    /** Where the event is, else the account's default calendar, else the first it can go to. */
    val calendar: Calendar? =
        calendars.firstOrNull { it.id in file.stored?.calendarIds.orEmpty() }
            ?: writable.preferred()

    companion object {
        /** The iTIP methods that bring an event or call it off; the others answer one the user organizes. */
        val METHODS = setOf(null, "publish", "request", "add", "cancel")
    }
}
