package com.otusfoss.mail.feature.mailsettings.presentation.components

import com.otusfoss.core.accounts.domain.ConnectedAccount
import com.otusfoss.core.dateformat.DateFormatPreference
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.settings.presentation.SettingsItem
import com.otusfoss.core.settings.presentation.components.row
import com.otusfoss.core.settings.presentation.components.sections
import com.otusfoss.core.settings.presentation.search
import com.otusfoss.core.settings.presentation.settingsIndex
import com.otusfoss.mail.core.datemodel.presentation.DateModelStatus
import com.otusfoss.mail.core.messages.domain.DevicePrivacy
import com.otusfoss.mail.core.relay.data.InMemoryRelayTokenStore
import com.otusfoss.mail.core.relay.domain.RelayHealthResult
import com.otusfoss.mail.core.settings.domain.FilterLayout
import com.otusfoss.mail.core.settings.domain.FilterSection
import com.otusfoss.mail.core.settings.domain.ImageRoute
import com.otusfoss.mail.core.settings.domain.ListBehavior
import com.otusfoss.mail.core.settings.domain.MailBehavior
import com.otusfoss.mail.core.settings.domain.MailListLayout
import com.otusfoss.mail.core.settings.domain.ReadBehavior
import com.otusfoss.mail.core.settings.domain.SidebarBehavior
import com.otusfoss.mail.core.settings.domain.SidebarLayout
import com.otusfoss.mail.core.settings.domain.SidebarSection
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import com.otusfoss.mail.feature.mailsettings.presentation.ImageRouteState
import com.otusfoss.mail.feature.mailsettings.presentation.SettingsFileAccounts
import com.otusfoss.mail.feature.mailsettings.presentation.SettingsFileDialogs
import com.otusfoss.mail.feature.mailsettings.presentation.SettingsFileState
import com.otusfoss.mail.feature.mailsettings.presentation.StorageState
import kotlinx.coroutines.CoroutineScope
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val ADA = ConnectedAccount("ada", "Ada", "ada@example.org", "example.org")

class MailSettingsIndexTest {
    private val opened = mutableListOf<String>()
    private val scope = CoroutineScope(EmptyCoroutineContext)
    private val files =
        SettingsFileState(
            emptyList(),
            SettingsFileAccounts({ emptyList() }, { emptyList() }),
            SettingsFileDialogs({ emptyList() }) { _, _ -> null },
            scope,
            notify = {},
        )

    private fun index(
        behavior: MailBehavior = MailBehavior(),
        outOfOffice: OutOfOfficeRow? = null,
    ): List<SettingsItem> {
        val state = MailBehaviorState(initial = behavior)
        val pages =
            BehaviorPages(
                sidebar = { opened += "Sidebar: $it" },
                pinned = { opened += "Pinned: $it" },
                filterPanel = { opened += "Filter panel: $it" },
                actionBar = { opened += "Action bar: $it" },
                signatures = { opened += "Signatures: $it" },
                templates = TemplatesRow(count = 0) { opened += "Templates: $it" },
                storage = { opened += "Storage: $it" },
                outOfOffice = outOfOffice,
            )
        return settingsIndex {
            page("Appearance", { opened += "Appearance: $it" }) {
                val dates = DateFormatter(DateFormatPreference.DayMonthYearDots)
                row(mailListRow(state, dates) { opened += "Mail list: $it" })
            }
            page("Mail behavior", { opened += "Mail behavior: $it" }) {
                val storage = StorageState(state, { null }, {}, scope)
                val row = storageRow(storage, listOf(ADA), pages.storage)
                val reading = ReadingSources(DateModelStatus.Off, row)
                sections(mailBehaviorSettings(state, emptyList(), emptyList(), rtl = false, pages, reading))
            }
            page("Privacy & security", { opened += "Privacy: $it" }) {
                val device = DevicePrivacy(screen = true, keyboard = true)
                val route = ImageRouteState(state, InMemoryRelayTokenStore(), { RelayHealthResult.Reachable }, scope)
                sections(privacySettings(state, device, route, files = files) { opened += "Allowed: $it" })
            }
        }
    }

    private fun List<SettingsItem>.path(title: String): List<String>? =
        search(title).first { it.title == title }.page?.path

    @Test
    fun theSidebarAndSignaturesLiveUnderMailBehavior() {
        val found = index()
        assertEquals(listOf("Mail behavior"), found.path("Sidebar"))
        assertEquals(listOf("Mail behavior"), found.path("Start page"))
        assertEquals(listOf("Mail behavior", "Sidebar", "Mailboxes and folders"), found.path("Show as"))
        assertEquals(listOf("Mail behavior", "Signatures"), found.path("Add to replies"))
        assertEquals(listOf("Mail behavior"), found.path("Templates"))
        assertEquals(listOf("Appearance", "Mail list"), found.path("Show sender"))
    }

    @Test
    fun theQuickViewIsFoundOnTheFilterPanelPage() {
        val paths = index().search("quick view").map { it.page?.path }
        assertEquals(listOf(listOf("Mail behavior", "Filter panel")), paths)
    }

    @Test
    fun downloadingMailAheadIsFoundUnderMailBehavior() {
        assertEquals(listOf("Mail behavior"), index().path("Download mail ahead"))
    }

    @Test
    fun findingDatesInMailIsFoundByWhatItIsFor() {
        listOf("Find dates in mail", "deadlines", "bills", "reminders").forEach { query ->
            val found = index().search(query).map { it.title }
            assertTrue("Find dates in mail" in found, "$query found $found")
        }
        assertEquals(listOf("Mail behavior"), index().path("Find dates in mail"))
    }

    @Test
    fun storageAndHowLongMailStaysAreFound() {
        assertEquals(listOf("Mail behavior"), index().path("Storage"))
        listOf("keep mail", "90 days", "Everything").forEach { query ->
            assertTrue("Keep mail for" in index().search(query).map { it.title }, query)
        }
        assertTrue("Storage" in index().search("space").map { it.title })
        assertEquals(listOf("Mail behavior", "Storage"), index().path("Keep mail for"))
    }

    @Test
    fun aSettingWaitingOnAnotherSaysWhy() {
        val behavior =
            MailBehavior(
                list =
                    ListBehavior(
                        filters = FilterLayout(sections = FilterSection.entries - FilterSection.Quick),
                        layout = MailListLayout(showSender = false),
                    ),
                sidebar = SidebarBehavior(SidebarLayout(hidden = setOf(SidebarSection.Mailboxes))),
            )
        val found = index(behavior)
        assertEquals(QUICK_FILTERS_UNAVAILABLE, found.unavailable("Quick filters"))
        assertEquals("Turn on Show sender to change this", found.unavailable("Order"))
        assertEquals("Turn on the Pinned section to arrange it", found.unavailable("Mailboxes and folders"))
        assertEquals("Turn on Website icons to choose", found.unavailable("Icons from"))
        assertNull(index().unavailable("Quick filters"))
        assertNull(index().unavailable("Order"))
    }

    @Test
    fun keywordsFindSettingsByOtherNames() {
        val found = index()
        assertEquals("Screen security", found.search("screenshots").single().title)
        assertEquals("Sidebar", found.search("drawer").single().title)
        assertEquals("Photo details", found.search("location").single().title)
    }

    @Test
    fun theSettingsFileIsFoundOnThePrivacyPage() {
        assertEquals(listOf("Privacy & security"), index().path("Export settings"))
        assertEquals(listOf("Export settings", "Import settings"), index().search("backup").map { it.title })
    }

    @Test
    fun outOfOfficeIsFoundOnlyWhereAServerCanReply() {
        val found = index(outOfOffice = OutOfOfficeRow("Until Nov 13") { opened += "Out of office: $it" })
        assertEquals(listOf("Mail behavior"), found.path("Out of office"))
        assertEquals("Out of office", found.search("vacation").single().title)
        assertTrue(index().search("vacation").isEmpty())
    }

    @Test
    fun aResultOpensItsOwnPageOnTheSetting() {
        // A setting whose name matches comes first, before ones that only hold each word somewhere.
        index().search("show as").first().onOpen()
        index().search("undo send").first().onOpen()
        assertEquals(listOf("Pinned: Show as", "Mail behavior: Undo send"), opened)
    }

    private fun List<SettingsItem>.unavailable(title: String): String? =
        search(title).first { it.title == title }.unavailable

    @Test
    fun theImageRelayIsFoundByWhatPeopleCallIt() {
        listOf("relay", "proxy", "tracking", "Otus relay", "My own relay", "Directly", "IP address").forEach { query ->
            val found = index().search(query).map { it.title }
            assertTrue("Load images through" in found, "$query found $found")
        }
        assertEquals(listOf("Privacy & security"), index().path("Load images through"))
    }

    @Test
    fun theImageRelayRowNamesItsRoute() {
        fun value(route: ImageRoute) =
            index(MailBehavior(read = ReadBehavior(imageRoute = route))).search("Load images through").first().value
        assertEquals("Directly", value(ImageRoute.Direct))
        assertEquals("Otus relay", value(ImageRoute.OtusRelay))
        assertEquals("relay.example.org", value(ImageRoute.OwnRelay("https://relay.example.org:8443")))
        // A saved value no build wrote is a relay without an address; the row asks for one.
        assertEquals("Needs an address", value(ImageRoute.OwnRelay("")))
    }
}
