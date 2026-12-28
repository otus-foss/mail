package com.otusfoss.mail.feature.folders.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.snapshots.SnapshotStateObserver
import com.otusfoss.core.jmap.JmapClient
import com.otusfoss.core.jmap.login.InMemoryLoginStore
import com.otusfoss.mail.app.MailServices
import com.otusfoss.mail.core.mailbox.AccountFolders
import com.otusfoss.mail.core.mailbox.FolderRights
import com.otusfoss.mail.core.mailbox.MailFolder
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import com.otusfoss.mail.core.messages.presentation.MoveTarget
import com.otusfoss.mail.testing.testEdits
import com.otusfoss.mail.testing.testFolders
import io.ktor.client.engine.mock.MockEngine
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** Move targets are kept between rows and never outlive the folders, colors, or switch they came from. */
@OptIn(ExperimentalCoroutinesApi::class)
class KeptMoveTargetsTest {
    private val inbox = MailFolder("ada", "i", "Inbox", role = MailboxRole.Inbox)
    private val trash = MailFolder("ada", "t", "Trash", role = MailboxRole.Trash)
    private val clients = MailFolder("ada", "c", "Clients")
    private val acme = MailFolder("ada", "a", "Acme", parentId = "c")

    private val services =
        MailServices(
            logins = InMemoryLoginStore(),
            createClient = { JmapClient(MockEngine { error("No calls") }) },
        )

    private inner class Scene(
        private val scope: TestScope,
    ) {
        private var loaded = listOf(AccountFolders("ada", "Ada", listOf(inbox, trash, clients, acme)))
        var colorsShown by mutableStateOf(true)

        /** How often a folder's color was asked for, which building an account's targets does once per folder. */
        var colorReads = 0
            private set
        private val folders = scope.testFolders(services) { loaded }
        val colors =
            FolderColorsState(accounts = { folders.accounts }) {
                colorReads++
                colorsShown
            }
        val filing = MessageFiling(services.senderHistory, folders, colors, scope.testEdits(services))

        init {
            load(loaded)
        }

        fun load(accounts: List<AccountFolders>) {
            loaded = accounts
            folders.refresh()
            scope.runCurrent()
        }

        fun change(change: (AccountFolders) -> AccountFolders) = load(loaded.map(change))

        fun replace(folder: MailFolder) =
            change { account ->
                account.copy(folders = account.folders.map { if (it.id == folder.id) folder else it })
            }

        fun target(folderId: String): MoveTarget? =
            filing.moveTargets(message()).firstOrNull { it.folderId == folderId }
    }

    @Test
    fun rowsAndSelectedMessagesShareOneBuild() =
        runTest {
            val scene = Scene(this)
            scene.filing.moveTargets(message())
            val once = scene.colorReads
            repeat(50) { scene.filing.moveTargets(message("m$it")) }
            assertEquals(once, scene.colorReads)
        }

    @Test
    fun aChangedFolderShowsAtOnce() =
        runTest {
            val scene = Scene(this)
            assertEquals(listOf("Clients", "Acme"), scene.target("a")?.path)

            scene.replace(clients.copy(name = "Customers"))
            assertEquals(listOf("Customers", "Acme"), scene.target("a")?.path)

            scene.replace(acme.copy(parentId = null))
            assertEquals(listOf("Acme"), scene.target("a")?.path)

            scene.replace(acme.copy(parentId = "t"))
            assertEquals(null, scene.target("a")?.path, "Below Trash it is no shared folder")

            scene.change { it.copy(folders = it.folders + acme.copy(id = "n", name = "New")) }
            assertEquals("New", scene.target("n")?.name)

            scene.change { it.copy(folders = it.folders.filter { folder -> folder.id != "c" }) }
            assertEquals(null, scene.target("c"))
        }

    @Test
    fun changedRightsRolesAndReadLaterShowAtOnce() =
        runTest {
            val scene = Scene(this)
            assertEquals(true, scene.target("c")?.own)

            scene.change { it.copy(readLaterId = "c") }
            assertEquals(false, scene.target("c")?.own)

            scene.replace(acme.copy(role = MailboxRole.Archive))
            assertEquals(MailboxRole.Archive, scene.target("a")?.shortcut)

            scene.replace(acme.copy(rights = FolderRights(mayAddItems = false)))
            assertEquals(null, scene.target("a"))

            scene.replace(inbox.copy(rights = FolderRights(mayRemoveItems = false)))
            assertEquals(emptyList(), scene.filing.listedTargets(message()))
        }

    @Test
    fun changedColorsAndTheirSwitchShowAtOnce() =
        runTest {
            val scene = Scene(this)
            assertEquals(null, scene.target("a")?.color)
            scene.colors.setColor(listOf(acme), "Teal")
            assertEquals("Teal", scene.target("a")?.color)
            scene.colorsShown = false
            assertEquals(null, scene.target("a")?.color)
        }

    @Test
    fun aRemovedAccountHasNoTargetsAndOneAccountNeverGetsAnothers() =
        runTest {
            val scene = Scene(this)
            val grace =
                AccountFolders("grace", "Grace", listOf(inbox.copy("grace"), clients.copy("grace", name = "Home")))
            scene.load(listOf(AccountFolders("ada", "Ada", listOf(inbox, clients)), grace))
            assertEquals("Clients", scene.target("c")?.name)
            val graces = scene.filing.moveTargets(message(accountId = "grace"))
            assertEquals(listOf("grace" to "Home"), graces.map { it.accountId to it.name })

            scene.load(listOf(grace))
            assertEquals(emptyList(), scene.filing.moveTargets(message()))
        }

    /** A row that found its targets kept has read no switch itself, and must still be drawn again. */
    @Test
    fun aRowThatReusedTheTargetsHearsOfALaterChange() =
        runTest {
            val scene = Scene(this)
            scene.target("a")
            var redraws = 0
            val observer = SnapshotStateObserver { it() }
            observer.start()
            try {
                observer.observeReads(Unit, { redraws++ }) { scene.target("a") }
                scene.colorsShown = false
                Snapshot.sendApplyNotifications()
                assertEquals(1, redraws)
            } finally {
                observer.stop()
            }
        }

    private fun message(
        id: String = "1",
        accountId: String = "ada",
    ) = MailMessage(
        id,
        MailSender("Grace", "grace@example.org"),
        "Subject",
        "Body",
        ReceivedAt("2026-10-01", "12:00"),
        MailLocation(
            "Inbox",
            accountId,
            accountId,
            mailboxId = "i",
            mailboxIds = setOf("i"),
            mailboxRole = MailboxRole.Inbox,
        ),
        emailId = id,
    )
}
