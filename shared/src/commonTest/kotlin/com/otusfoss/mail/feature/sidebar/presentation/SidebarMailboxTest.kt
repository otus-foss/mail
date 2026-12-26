package com.otusfoss.mail.feature.sidebar.presentation

import com.otusfoss.mail.core.mailbox.AccountFolders
import com.otusfoss.mail.core.mailbox.MailFolder
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.settings.domain.PinSize
import com.otusfoss.mail.core.settings.domain.SidebarLayout
import com.otusfoss.mail.core.settings.domain.SidebarPin
import kotlin.test.Test
import kotlin.test.assertEquals

class SidebarMailboxTest {
    private val ada =
        AccountFolders(
            "ada",
            "Ada",
            listOf(
                MailFolder("ada", "i", "Inbox", role = MailboxRole.Inbox),
                MailFolder("ada", "s", "Sent", role = MailboxRole.Sent),
                MailFolder("ada", "w", "Work"),
                MailFolder("ada", "c", "Clients", parentId = "w"),
            ),
        )

    @Test
    fun pinsShowInOrderAtTheirSizesAndMissingOnesAreSkipped() {
        val pinned =
            listOf(
                SidebarPin.Inbox,
                SidebarPin.Folder(listOf("work", "clients")),
                SidebarPin.ReadLater,
                SidebarPin.Role(MailboxRole.Sent),
                SidebarPin.Folder(listOf("gone")),
            )
        val layout = SidebarLayout(pinned = pinned, sizes = mapOf(SidebarPin.Role(MailboxRole.Sent) to PinSize.Wide))
        val mailboxes = sidebarMailboxes(listOf(ada), layout = layout)
        assertEquals(listOf("Inbox", "Clients", "Sent"), mailboxes.map { it.title })
        assertEquals(SidebarPin.Folder(listOf("work", "clients")), mailboxes[1].pin)
        assertEquals(listOf(PinSize.Full, PinSize.Small, PinSize.Wide), mailboxes.map { it.size })
    }

    @Test
    fun anUnpinnedInboxLeavesTheSidebar() {
        val mailboxes =
            sidebarMailboxes(listOf(ada), layout = SidebarLayout(pinned = listOf(SidebarPin.Role(MailboxRole.Sent))))
        assertEquals(listOf("Sent"), mailboxes.map { it.title })
    }

    @Test
    fun viewsShowUnderTheirNamesWithoutACountAndGoneOnesAreSkipped() {
        val views = listOf(SidebarView("1", "Bills"), SidebarView("2", "Bills"))
        val layout = SidebarLayout(pinned = listOf("2", "gone", "1").map(SidebarPin::View))
        val mailboxes = sidebarMailboxes(emptyList(), layout = layout, views = views)
        assertEquals(listOf("2", "1").map(SidebarPin::View), mailboxes.map { it.pin })
        assertEquals(listOf("Bills", "Bills"), mailboxes.map { it.title })
        assertEquals(emptyList(), mailboxes.flatMap { it.folders })
    }

    @Test
    fun everyFolderCanBePinnedAfterTheInboxConversationsAndTheSystemFolders() {
        assertEquals(
            listOf(
                SidebarPin.Inbox,
                SidebarPin.Conversations,
                SidebarPin.Reminders,
                SidebarPin.Subscriptions,
                SidebarPin.Contacts,
                SidebarPin.Role(MailboxRole.Sent),
                SidebarPin.Role(MailboxRole.Scheduled),
                SidebarPin.Upcoming,
                SidebarPin.Folder(listOf("work")),
                SidebarPin.Folder(listOf("work", "clients")),
            ),
            pinnableMailboxes(listOf(ada)).map { it.pin },
        )
    }

    @Test
    fun upcomingShowsOnlyWhileDatesAreFound() {
        val layout = SidebarLayout(pinned = listOf(SidebarPin.Inbox, SidebarPin.Upcoming))
        val on = sidebarMailboxes(listOf(ada), layout = layout)
        val off = sidebarMailboxes(listOf(ada), layout = layout, findDates = false)

        assertEquals(listOf("Inbox", "Upcoming"), on.map { it.title })
        assertEquals(listOf("Inbox"), off.map { it.title })
        assertEquals(
            emptyList(),
            pinnableMailboxes(listOf(ada), findDates = false).filter { it.pin == SidebarPin.Upcoming },
        )
    }
}
