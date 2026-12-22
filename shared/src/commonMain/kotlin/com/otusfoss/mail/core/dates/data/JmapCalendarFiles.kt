package com.otusfoss.mail.core.dates.data

import com.otusfoss.core.jmap.JmapCall
import com.otusfoss.core.jmap.JmapCapability
import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.JmapException
import com.otusfoss.core.jmap.JmapResponse
import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.ParseEventsMethod
import com.otusfoss.mail.core.calendars.data.calendarAccount
import com.otusfoss.mail.core.mail.MailAccount
import com.otusfoss.mail.core.mail.mailAccount
import com.otusfoss.mail.core.mail.mayUse
import com.otusfoss.mail.core.messages.data.MailRead
import com.otusfoss.mail.core.messages.data.readTogetherOrAlone

/** The events the server reads in calendar files, several files to a request. */
internal class JmapCalendarFiles(
    private val connections: JmapConnections,
) {
    /**
     * The events of each of [blobs], by the mail's id. A file whose answer does not read, also
     * asked alone, is unreadable. One the server answers the method with an error for is in
     * neither, since that says nothing about the file. Null when the login has no server that
     * reads them, which asks nothing.
     */
    suspend fun parse(
        loginId: String,
        blobs: Map<String, String>,
    ): MailRead<List<CalendarEvent>>? {
        val account =
            connections.calendarAccount(loginId)?.takeIf { it.mayUse(JmapCapability.CALENDARS_PARSE) }
                ?: return null
        val requests =
            blobs.keys
                .chunked(minOf(account.session.callBatch, FILES_PER_REQUEST))
                .map { ids -> readTogetherOrAlone(ids) { account.parse(it.associateWith(blobs::getValue)) } }
        return MailRead(
            found = requests.fold(emptyMap()) { all, one -> all + one.found },
            unreadable = requests.flatMap { it.unreadable }.toSet(),
        )
    }

    /** Throws when the server of [loginId] answers nothing now. */
    suspend fun answering(loginId: String) {
        connections.mailAccount(loginId)?.answering()
    }

    private suspend fun MailAccount.parse(blobs: Map<String, String>): Map<String, List<CalendarEvent>> {
        lateinit var calls: Map<String, JmapCall<List<CalendarEvent>>>
        val response =
            connection.send {
                calls = blobs.mapValues { (_, blob) -> call(ParseEventsMethod(id, blob)) }
            }
        return calls.entries.mapNotNull { (mail, call) -> response.answer(call)?.let { mail to it } }.toMap()
    }

    private fun <T> JmapResponse.answer(call: JmapCall<T>): T? =
        try {
            get(call)
        } catch (expected: JmapException.MethodError) {
            null
        }

    private companion object {
        /** Keeps the answer small, since a file's events can read far longer than the file. */
        const val FILES_PER_REQUEST = 5
    }
}
