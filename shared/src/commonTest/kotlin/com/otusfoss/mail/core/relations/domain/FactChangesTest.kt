package com.otusfoss.mail.core.relations.domain

import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FactChangesTest {
    private val old =
        MailMessage(
            "original",
            MailSender("Ruby Stein", "ruby@example.org", brandDomain = "example.org"),
            "Departure",
            "",
            ReceivedAt("2026-10-18", "14:02"),
            MailLocation("Inbox", "Alex"),
            messageIds = listOf("first"),
        )
    private val latest =
        old.copy(
            id = "update",
            received = ReceivedAt("2026-10-18", "14:10"),
            references = listOf("first"),
        )
    private val original = "✈️ 🛩️ Lisbon\nYour flight departs at 14:30.\nGate B12"
    private val update = " Your flight has been rescheduled from 14:30 to 16:45.\n"

    @Test
    fun bothSpansReferenceExactText() {
        val change = changedFacts(old, original, latest, update).single()
        assertEquals("14:30", original.substring(change.old.range))
        assertEquals("16:45", update.substring(change.replacement.range))
        assertEquals(latest.id, change.replacement.messageId)
        assertEquals(update.trim(), change.evidence)
        assertEquals("B12", changedFacts(old, original, latest, "Gate changed from B12 to C4.").single().old.value)
    }

    @Test
    fun rejectsUntrustedOrUnrelatedMail() {
        listOf(
            latest.copy(sender = latest.sender.copy(brandDomain = null)),
            latest.copy(sender = latest.sender.copy(address = "someone@example.org")),
            latest.copy(location = latest.location.copy(accountId = "other")),
            latest.copy(received = old.received),
            latest.copy(references = emptyList()),
            latest.copy(references = listOf("first", "another")),
            latest.copy(id = old.id),
        ).forEach { assertTrue(changedFacts(old, original, it, update).isEmpty()) }
    }

    @Test
    fun explicitCorrectionsInOtherLanguages() {
        listOf(
            "Treffen um 14:30" to "Das Treffen wurde von 14:30 auf 16:45 verschoben.",
            "Départ à 14:30" to "Le départ est passé de 14:30 à 16:45.",
            "Riunione alle 14:30" to "Riunione spostata dalle 14:30 alle 16:45.",
        ).forEach { (first, last) ->
            assertEquals("16:45", changedFacts(old, first, latest, last).single().replacement.value)
        }
    }

    @Test
    fun ambiguousChangesLeaveOriginalIntact() {
        listOf(
            "If confirmed, $update",
            "> $update",
            "$update Actually, ignore that.",
            "Meeting moved from 14:30 to 16:45.",
            "Departure changed from 14:30 to 14:30.",
            "Departure changed from 14:31 to 16:45.",
            "Departure changed from 14:30 to 26:45.",
        ).forEach { assertTrue(changedFacts(old, original, latest, it).isEmpty()) }
        assertTrue(changedFacts(old, "$original\nDeparture: 15:00", latest, update).isEmpty())
        assertTrue(changedFacts(old, "$original\n14:30", latest, update).isEmpty())
    }
}
