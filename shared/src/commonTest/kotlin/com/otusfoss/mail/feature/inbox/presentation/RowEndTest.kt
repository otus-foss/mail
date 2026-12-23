package com.otusfoss.mail.feature.inbox.presentation

import com.otusfoss.core.designsystem.mail.inbox.components.RowEnd
import com.otusfoss.core.designsystem.mail.inbox.components.RowMark
import com.otusfoss.mail.core.messages.domain.MailAttributes
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.RowFolder
import com.otusfoss.mail.core.settings.domain.MailListLayout
import com.otusfoss.mail.testing.DAY_FIRST
import com.otusfoss.mail.testing.mailMessage
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The one mark a row shows of all that a mail has. */
class RowEndTest {
    private val everything =
        mailMessage("m1").copy(
            attributes = MailAttributes(flagged = true, hasAttachment = true, invite = true, answered = true),
            labels = listOf(RowFolder("later", "Read later", readLater = true), RowFolder("clients", "Clients")),
        )

    @Test
    fun theMostUsefulMarkWins() {
        val noInvite = everything.with { copy(invite = false) }
        val noFlag = noInvite.with { copy(flagged = false) }
        val onlyFiles = noFlag.copy(labels = everything.labels.filterNot { it.readLater })
        assertEquals(
            listOf(RowMark.Invite, RowMark.Flagged, RowMark.ReadLater, RowMark.Attachment).map { RowEnd.Mark(it) },
            listOf(everything, noInvite, noFlag, onlyFiles).map(::end),
        )
    }

    @Test
    fun aFolderShowsOnlyWithoutAMark() {
        val plain = everything.copy(attributes = MailAttributes(), labels = listOf(RowFolder("clients", "Clients")))
        assertIs<RowEnd.Folder>(end(plain))
        assertNull(end(plain, MailListLayout(folderIcons = false)))
    }

    @Test
    fun aMailThatCameBackShowsOnlyWhy() = assertNull(end(everything.copy(returnedLine = "Reminder")))

    @Test
    fun screenReadersHearEveryMark() {
        val spoken = text(everything).description
        listOf("Answered", "Attachment", "Invitation", "Flagged", "Read later", "Folders: Clients").forEach {
            assertTrue(it in spoken, "$it is not in: $spoken")
        }
    }

    private fun MailMessage.with(change: MailAttributes.() -> MailAttributes) = copy(attributes = attributes.change())

    private fun end(message: MailMessage) = end(message, FOLDER_ICONS)

    private fun end(
        message: MailMessage,
        layout: MailListLayout,
    ) = text(message, layout).end

    private fun text(
        message: MailMessage,
        layout: MailListLayout = FOLDER_ICONS,
    ) = conversationRow(message, RowLook(layout), DAY_FIRST, LocalDate(2026, 10, 18), mixed = false).text

    private companion object {
        val FOLDER_ICONS = MailListLayout(folderIcons = true)
    }
}
