package com.otusfoss.mail.core.settings.data

import com.otusfoss.core.avatar.IconSource
import com.otusfoss.mail.core.categories.domain.InboxCategories
import com.otusfoss.mail.core.categories.domain.MailCategory
import com.otusfoss.mail.core.messages.domain.ActionBarLayout
import com.otusfoss.mail.core.messages.domain.ActionBarPlace
import com.otusfoss.mail.core.messages.domain.BarButton
import com.otusfoss.mail.core.messages.domain.BodyPrefetch
import com.otusfoss.mail.core.messages.domain.ListFilter
import com.otusfoss.mail.core.messages.domain.MailAction
import com.otusfoss.mail.core.messages.domain.QuickFacet
import com.otusfoss.mail.core.messages.domain.RemoteImages
import com.otusfoss.mail.core.settings.domain.ActionBehavior
import com.otusfoss.mail.core.settings.domain.AvatarBehavior
import com.otusfoss.mail.core.settings.domain.InboxPill
import com.otusfoss.mail.core.settings.domain.ListBehavior
import com.otusfoss.mail.core.settings.domain.MailBehavior
import com.otusfoss.mail.core.settings.domain.PinSize
import com.otusfoss.mail.core.settings.domain.ReadBehavior
import com.otusfoss.mail.core.settings.domain.SidebarBehavior
import com.otusfoss.mail.core.settings.domain.SidebarLayout
import com.otusfoss.mail.core.settings.domain.SidebarPin
import com.otusfoss.mail.core.settings.domain.WriteBehavior
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import com.otusfoss.mail.core.settingsfile.domain.SettingsFile
import com.otusfoss.mail.core.settingsfile.domain.SettingsImportMode
import com.otusfoss.mail.core.settingsfile.domain.encoded
import com.otusfoss.mail.testing.FileDevice
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BehaviorPartTest {
    private val old = FileDevice("old")
    private val new = FileDevice("new")

    private fun MailBehavior.exported(): SettingsFile = old.export(*behaviorParts({ this }, {}).toTypedArray())

    /** This behavior after importing [file] on the new device. */
    private fun MailBehavior.importing(
        file: SettingsFile,
        mode: SettingsImportMode = SettingsImportMode.Merge,
    ): MailBehavior {
        val state = MailBehaviorState(initial = this)
        assertTrue(new.import(file, *behaviorParts({ state.behavior }, state::update).toTypedArray(), mode = mode))
        return state.behavior
    }

    private fun pills(vararg pills: InboxPill) = MailBehavior(list = ListBehavior(pills.toList()))

    @Test
    fun everySettingReachesAnotherDevice() {
        val folder = InboxPill.Folder(old.ada, old.folderId("Clients"))
        val before =
            changedBehavior.copy(
                list =
                    changedBehavior.list.copy(
                        pills = listOf(InboxPill.ReadLater, folder),
                        categories =
                            InboxCategories(
                                true,
                                setOf(MailCategory.entries.last()),
                                mapOf("news@example.org" to MailCategory.Primary),
                            ),
                    ),
            )
        // The new device already has what an import never turns on.
        val here =
            MailBehavior(
                readLater = true,
                read = ReadBehavior(dateModel = true),
                avatars = AvatarBehavior(websiteIcons = true),
            )
        val expected =
            before.copy(
                list =
                    before.list.copy(
                        pills = listOf(InboxPill.ReadLater, InboxPill.Folder(new.ada, new.folderId("Clients"))),
                    ),
                read =
                    before.read.copy(
                        allowedSenders = here.read.allowedSenders,
                        imageRoute = here.read.imageRoute,
                    ),
                write = before.write.copy(recentFrom = here.write.recentFrom),
                avatars =
                    before.avatars.copy(
                        iconSource = here.avatars.iconSource,
                        bulwarkAddress = here.avatars.bulwarkAddress,
                    ),
                keepMail = here.keepMail,
            )
        assertEquals(expected, here.importing(before.exported()))
    }

    @Test
    fun defaultsAreInTheFileSoTheyReplaceWhatIsChangedHere() {
        val here = MailBehavior(read = ReadBehavior(showQuotes = true), lettersAtEnd = true)
        assertEquals(MailBehavior(), here.importing(MailBehavior().exported()))
    }

    @Test
    fun everyStoredKeyIsInOneSectionOrLeftOutOnPurpose() {
        val stored = JsonValues().also { KeyValueMailBehaviorStore(it).write(changedBehavior) }.values.keys
        val saved = BehaviorSection.entries.flatMap { it.keys }
        assertEquals(saved.toSet().size, saved.size, "a key in two sections")
        assertEquals(stored, saved.toSet() + LeftOut.keys)
    }

    @Test
    fun theFileNamesNoSenderHostOrLogin() {
        val text = changedBehavior.exported().encoded()
        listOf("grace@example.org", "me@example.org", "relay.example.org", "bulwark.example.net", old.ada)
            .forEach { assertFalse(it in text, it) }
    }

    @Test
    fun nothingThatContactsANewHostTurnsOn() {
        val file =
            MailBehavior(
                readLater = true,
                read = ReadBehavior(remoteImages = RemoteImages.Always, dateModel = true),
                actions = ActionBehavior(startToEnd = MailAction.ReadLater),
                avatars = AvatarBehavior(websiteIcons = true, iconSource = IconSource.DuckDuckGo),
            ).exported()
        val after = MailBehavior(read = ReadBehavior(remoteImages = RemoteImages.Never)).importing(file)
        assertEquals(RemoteImages.Never, after.read.remoteImages)
        assertFalse(after.read.dateModel)
        assertEquals(AvatarBehavior(), after.avatars)
        assertFalse(after.readLater)
        assertFalse(InboxPill.ReadLater in after.list.pills)
        assertEquals(ActionBehavior().startToEnd, after.actions.startToEnd)
    }

    @Test
    fun theDateModelWaitsWhenOnlyTheFileTurnsFindDatesOn() {
        val here = MailBehavior(read = ReadBehavior(findDates = false, dateModel = true))

        val on = here.importing(MailBehavior(read = ReadBehavior(dateModel = true)).exported())
        assertTrue(on.read.findDates)
        assertFalse(on.read.usesDateModel)

        assertEquals(here, here.importing(here.exported()), "The choice stays while nothing is in use")
    }

    @Test
    fun aStricterChoiceIsTaken() {
        val here = MailBehavior(read = ReadBehavior(remoteImages = RemoteImages.Always), readLater = true)
        val after = here.importing(MailBehavior(read = ReadBehavior(remoteImages = RemoteImages.Never)).exported())
        assertEquals(RemoteImages.Never, after.read.remoteImages)
        assertFalse(after.readLater)
    }

    @Test
    fun mergeKeepsFolderPillsAndSendersThatReplaceDrops() {
        val archive = InboxPill.Folder(new.ada, new.folderId("Receipts"))
        val clients = InboxPill.Folder(new.ada, new.folderId("Clients"))
        val file = pills(InboxPill.Folder(old.ada, old.folderId("Clients"))).exported()
        assertEquals(listOf(clients, archive), pills(archive).importing(file).list.pills)
        assertEquals(listOf(clients), pills(archive).importing(file, SettingsImportMode.Replace).list.pills)
    }

    @Test
    fun pinnedViewsStayThoseOfTheDevice() {
        val theirs = SidebarPin.View("theirs")
        val mine = SidebarPin.View("mine")
        val file =
            MailBehavior(
                sidebar = SidebarBehavior(SidebarLayout(pinned = listOf(theirs, SidebarPin.Inbox)), startPage = theirs),
            ).exported()
        val layout = SidebarLayout(pinned = listOf(mine, SidebarPin.Contacts), sizes = mapOf(mine to PinSize.Wide))
        val after = MailBehavior(sidebar = SidebarBehavior(layout, startPage = mine)).importing(file).sidebar
        assertEquals(listOf(SidebarPin.Inbox, mine), after.layout.pinned)
        assertEquals(PinSize.Wide, after.layout.sizeOf(mine))
        assertEquals(mine, after.startPage)
    }

    @Test
    fun aPillOfAFolderMissingHereIsLeftOut() {
        val file = pills(InboxPill.ReadLater, InboxPill.Folder(old.ada, old.folderId("Clients"))).exported()
        val state = MailBehaviorState(initial = MailBehavior(readLater = true))
        val bare = FileDevice("new", folders = listOf("Receipts"))
        assertTrue(bare.import(file, *behaviorParts({ state.behavior }, state::update).toTypedArray()))
        assertFalse(
            state.behavior.list.pills
                .any { it is InboxPill.Folder },
        )
    }

    @Test
    fun valuesThisVersionCannotReadKeepWhatIsHere() {
        val here = MailBehavior(write = WriteBehavior(undoSendSeconds = 10), read = ReadBehavior(showQuotes = true))
        val reading = JsonObject(mapOf("show_quotes" to JsonPrimitive("false"), "later" to JsonPrimitive(1)))
        val file =
            SettingsFile(
                accounts = emptyList(),
                sections =
                    mapOf(
                        "writing" to JsonObject(mapOf("undo_send_seconds" to JsonPrimitive(86_400))),
                        "reading" to reading,
                        // A key of another section, or of none, is not taken.
                        "actions" to JsonObject(mapOf("image_route" to JsonPrimitive("own:https://relay.example.net"))),
                    ),
            )
        assertEquals(here, here.importing(file))
    }

    @Test
    fun aChoiceThisVersionDoesNotKnowKeepsWhatIsHere() {
        val here =
            MailBehavior(
                actions = ActionBehavior(startToEnd = null, endToStart = MailAction.Archive),
                read = ReadBehavior(prefetch = BodyPrefetch.Never),
            )
        val file =
            SettingsFile(
                accounts = emptyList(),
                sections =
                    mapOf(
                        "actions" to
                            JsonObject(
                                mapOf(
                                    "swipe_start_to_end" to JsonPrimitive("future_action"),
                                    "swipe_end_to_start" to JsonPrimitive("future_action"),
                                    "action_bar_message" to JsonPrimitive("future_action|reply"),
                                ),
                            ),
                        "reading" to JsonObject(mapOf("body_prefetch" to JsonPrimitive("unknown"))),
                    ),
            )
        assertEquals(here, here.importing(file))

        val off = MailBehavior(actions = ActionBehavior(startToEnd = null))
        assertEquals(off.actions, MailBehavior().importing(off.exported()).actions, "No swipe is a choice it knows")
    }

    @Test
    fun aReadLaterFilterStaysOutOfTheBarWhileReadLaterIsOff() {
        val filter = BarButton.Filter(ListFilter.Quick(QuickFacet.ReadLater))
        val bar = ActionBarLayout(listOf(filter), MailAction.NewMail)
        val file =
            MailBehavior(readLater = true, actions = ActionBehavior(bars = mapOf(ActionBarPlace.Inbox to bar)))
                .exported()

        val after = MailBehavior().importing(file)

        assertEquals(ActionBarLayout(emptyList(), MailAction.NewMail), after.actions.savedLayout(ActionBarPlace.Inbox))
    }

    @Test
    fun noViewIsInTheFile() {
        val view = SidebarPin.View("private-view-id")
        val layout = SidebarLayout(pinned = listOf(view, SidebarPin.Inbox), sizes = mapOf(view to PinSize.Wide))
        val file = MailBehavior(sidebar = SidebarBehavior(layout, startPage = view)).exported()

        assertFalse("private-view-id" in file.encoded())
        val start = SidebarBehavior(startPage = SidebarPin.Contacts)
        assertEquals(SidebarPin.Contacts, MailBehavior(sidebar = start).importing(file).sidebar.startPage)
    }

    private companion object {
        /** Why each of these stored values stays out of a settings file. */
        val LeftOut =
            mapOf(
                "recent_from" to "a history of use, not a setting",
                "allowed_senders" to "loads images from hosts the user did not allow here",
                "image_route" to "a relay is a host the user must choose here",
                "website_icon_source" to "a host the user must choose here",
                "bulwark_address" to "a host the user must choose here",
                "keep_mail" to "how much mail fits depends on the device",
                "onboarded" to "whether this device finished the first run",
                "action_bar_defaults_marked" to "how this device's store was written",
            )
    }
}
