package com.otusfoss.mail.feature.read.presentation.components

import com.otusfoss.mail.core.messages.domain.MailAttachment
import kotlin.test.Test
import kotlin.test.assertEquals

class PageFilesTest {
    @Test
    fun onlyTheCardsCalendarFileAndItsCopyLeaveTheList() {
        val invite = MailAttachment("Unnamed file", "text/calendar", 900, "body")
        val copy = MailAttachment("invite.ics", "application/ics", 900, "attached")
        val other = MailAttachment("second.ics", "text/calendar", 700, "second")
        val report = MailAttachment("report.pdf", "application/pdf", 900, "report")

        assertEquals(listOf(other, report), listOf(invite, copy, other, report).withoutInvite())
    }
}
