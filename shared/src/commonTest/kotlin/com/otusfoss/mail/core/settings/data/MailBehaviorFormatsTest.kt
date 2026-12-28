package com.otusfoss.mail.core.settings.data

import com.otusfoss.core.avatar.IconSource
import com.otusfoss.core.storage.InMemoryKeyValueStore
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.ActionBarLayout
import com.otusfoss.mail.core.messages.domain.ActionBarMode
import com.otusfoss.mail.core.messages.domain.ActionBarPlace
import com.otusfoss.mail.core.messages.domain.BarButton
import com.otusfoss.mail.core.messages.domain.MailAction
import com.otusfoss.mail.core.messages.domain.QuickFacet
import com.otusfoss.mail.core.messages.domain.RemoteImages
import com.otusfoss.mail.core.settings.domain.ActionBehavior
import com.otusfoss.mail.core.settings.domain.AvatarBehavior
import com.otusfoss.mail.core.settings.domain.DateStyle
import com.otusfoss.mail.core.settings.domain.FilterLayout
import com.otusfoss.mail.core.settings.domain.FilterSection
import com.otusfoss.mail.core.settings.domain.InboxContents
import com.otusfoss.mail.core.settings.domain.InboxPill
import com.otusfoss.mail.core.settings.domain.KeepMail
import com.otusfoss.mail.core.settings.domain.ListOrder
import com.otusfoss.mail.core.settings.domain.MailBehavior
import com.otusfoss.mail.core.settings.domain.MailListLayout
import com.otusfoss.mail.core.settings.domain.MailboxStyle
import com.otusfoss.mail.core.settings.domain.PhotoCleaning
import com.otusfoss.mail.core.settings.domain.PinSize
import com.otusfoss.mail.core.settings.domain.PreviewLines
import com.otusfoss.mail.core.settings.domain.PrivacyBehavior
import com.otusfoss.mail.core.settings.domain.QuickViewModule
import com.otusfoss.mail.core.settings.domain.ReadBehavior
import com.otusfoss.mail.core.settings.domain.SidebarBehavior
import com.otusfoss.mail.core.settings.domain.SidebarCount
import com.otusfoss.mail.core.settings.domain.SidebarLayout
import com.otusfoss.mail.core.settings.domain.SidebarPin
import com.otusfoss.mail.core.settings.domain.SidebarSection
import com.otusfoss.mail.core.settings.domain.WriteBehavior
import kotlin.test.Test
import kotlin.test.assertEquals

/** Every Mail setting keeps the key and text it was saved under, so values saved by earlier builds still read. */
class MailBehaviorFormatsTest {
    private fun read(vararg saved: Pair<String, Any>) =
        KeyValueMailBehaviorStore(InMemoryKeyValueStore(saved.toMap())).read()

    @Test
    fun theListSettingsReadTheirSavedText() {
        val list =
            read(
                "inbox_pills" to "role:archive\nflagged\nfolder:acc/f1\nread_later",
                "inbox_contents" to "spam=true\ntrash=false\narchive=true\nownFolders=true",
                "filter_layout" to "people,status|flagged,attachments",
                "quick_view_modules" to "recent_files,counts",
                "mail_list" to
                    listOf(
                        "order=sender",
                        "preview=two",
                        "showSender=false",
                        "folderIcons=false",
                        "dateStyle=full-months",
                        "showThisYear=false",
                    ).joinToString("\n"),
            ).list
        assertEquals(
            listOf(
                InboxPill.Role(MailboxRole.Archive),
                InboxPill.Filter.Flagged,
                InboxPill.Folder("acc", "f1"),
                InboxPill.ReadLater,
            ),
            list.pills,
        )
        assertEquals(InboxContents(spam = true, archive = true, ownFolders = true), list.inbox)
        assertEquals(
            FilterLayout(
                sections = listOf(FilterSection.People, FilterSection.Status),
                quick = listOf(QuickFacet.Flagged, QuickFacet.Attachments),
            ),
            list.filters,
        )
        assertEquals(listOf(QuickViewModule.RecentFiles, QuickViewModule.Counts), list.quickView)
        assertEquals(
            MailListLayout(ListOrder.SenderFirst, PreviewLines.Two, false, false, DateStyle.FullMonths, false),
            list.layout,
        )
    }

    @Test
    fun noSavedPillsReadAsTheDefaultsForTheSavedReadLater() {
        assertEquals(InboxPill.defaults(readLater = true), read("read_later" to true).list.pills)
        assertEquals(InboxPill.defaults(readLater = false), read().list.pills)
    }

    @Test
    fun theReadingSettingsReadTheirSavedText() {
        val read =
            read(
                "mark_read_on_open" to false,
                "show_quotes" to true,
                "show_changes" to true,
                "remote_images_setting" to "always",
                "allowed_senders" to "grace@example.org\n\nnews@sentry.example",
            ).read
        assertEquals(
            ReadBehavior(
                markReadOnOpen = false,
                showQuotes = true,
                showChanges = true,
                remoteImages = RemoteImages.Always,
                allowedSenders = listOf("grace@example.org", "news@sentry.example"),
            ),
            read,
        )
    }

    @Test
    fun theImageSettingReadsNeverFromEitherEarlierKeyAndNothingElse() {
        assertEquals(RemoteImages.Never, read("load_remote_images" to "never").read.remoteImages)
        assertEquals(RemoteImages.Never, read("remote_images" to "never").read.remoteImages)
        assertEquals(
            RemoteImages.Never,
            read("load_remote_images" to "never", "remote_images" to "known").read.remoteImages,
        )
        listOf("always", "known", "sometimes").forEach { earlier ->
            val saved = read("load_remote_images" to earlier, "remote_images" to earlier)
            assertEquals(RemoteImages.Known, saved.read.remoteImages, "Earlier value $earlier")
        }
        val chosen =
            read(
                "remote_images_setting" to "always",
                "load_remote_images" to "never",
                "remote_images" to "never",
            )
        assertEquals(RemoteImages.Always, chosen.read.remoteImages)
    }

    @Test
    fun theWritingSettingsReadTheirSavedText() {
        val write =
            read(
                "recent_from" to "me@example.org\nwork@example.com",
                "signature_in_replies" to false,
                "undo_send_seconds" to 30,
                "photo_cleaning" to "never",
            ).write
        assertEquals(WriteBehavior(listOf("me@example.org", "work@example.com"), false, 30, PhotoCleaning.Never), write)
        assertEquals(PhotoCleaning.Ask, read("photo_cleaning" to "sometimes").write.photoCleaning)
    }

    @Test
    fun theActionSettingsReadTheirSavedText() {
        val actions =
            read(
                "swipe_start_to_end" to "none",
                "swipe_end_to_start" to "archive",
                "action_bar_message" to "archive,move_to:Clients/Acme|reply_all",
                "action_bar_inbox" to "|search",
                "action_bar_mode" to "fixed",
                "notification_actions" to "read,spam",
            ).actions
        assertEquals(null, actions.startToEnd)
        assertEquals(MailAction.Archive, actions.endToStart)
        assertEquals(
            ActionBarLayout(
                listOf(MailAction.Archive, BarButton.MoveTo(listOf("Clients", "Acme"))),
                MailAction.ReplyAll,
            ),
            actions.savedLayout(ActionBarPlace.Message),
        )
        assertEquals(ActionBarLayout(emptyList(), MailAction.Search), actions.savedLayout(ActionBarPlace.Inbox))
        assertEquals(ActionBarPlace.Selection.defaultLayout, actions.savedLayout(ActionBarPlace.Selection))
        assertEquals(ActionBarMode.Fixed, actions.barMode)
        assertEquals(listOf(MailAction.Read, MailAction.Spam), actions.notificationActions)
        assertEquals(emptyList<MailAction>(), read("notification_actions" to "").actions.notificationActions)
    }

    @Test
    fun unknownSwipesAndBarsReadAsTheirDefaults() {
        val actions =
            read(
                "swipe_start_to_end" to "not_spam",
                "swipe_end_to_start" to "snooze",
                "action_bar_selection" to "reply|archive",
                "action_bar_mode" to "bogus",
            ).actions
        assertEquals(ActionBehavior(), actions)
    }

    @Test
    fun barsOnTheirDefaultFollowALaterDefault() {
        val earlier =
            read(
                "action_bar_inbox" to "search,filters,mark_all_read|new_mail",
                "action_bar_selection" to "read,flag,trash|move",
                "action_bar_message" to "archive,trash,move|reply",
                "action_bar_everywhere" to "search,archive,trash|new_mail",
            ).actions
        ActionBarPlace.entries.forEach { assertEquals(it.defaultLayout, earlier.savedLayout(it)) }
        val saved = InMemoryKeyValueStore()
        KeyValueMailBehaviorStore(saved).write(MailBehavior())
        assertEquals("default", saved.string("action_bar_message"))
        assertEquals(ActionBehavior(), KeyValueMailBehaviorStore(saved).read().actions)
    }

    @Test
    fun anEarlierDefaultChosenAfterTheUpdateStaysChosen() {
        val flagged = ActionBarLayout(listOf(MailAction.Read, MailAction.Flag, MailAction.Trash), MailAction.Move)
        val actions = ActionBehavior().let { it.copy(bars = it.bars + (ActionBarPlace.Selection to flagged)) }
        val store = KeyValueMailBehaviorStore(InMemoryKeyValueStore())
        store.write(MailBehavior(actions = actions))
        assertEquals(flagged, store.read().actions.savedLayout(ActionBarPlace.Selection))
    }

    @Test
    fun theAvatarSettingsReadTheirSavedText() {
        val avatars =
            read(
                "load_website_icons" to true,
                "website_icon_source" to "bulwark",
                "bulwark_address" to "mail.example.net",
                "all_account_photos" to false,
            ).avatars
        assertEquals(AvatarBehavior(true, IconSource.Bulwark, "mail.example.net", false), avatars)
    }

    @Test
    fun askDuckDuckGoFromBeforeTheSourceChoiceReadsAsDuckDuckGo() {
        assertEquals(IconSource.DuckDuckGo, read("duckduckgo_icons" to true).avatars.iconSource)
        val chosen = read("duckduckgo_icons" to true, "website_icon_source" to "websites")
        assertEquals(IconSource.Websites, chosen.avatars.iconSource)
    }

    @Test
    fun theDeviceSettingsReadTheirSavedText() =
        assertEquals(
            PrivacyBehavior(screenSecurity = true, incognitoKeyboard = false),
            read("screen_security" to true, "incognito_keyboard" to false).privacy,
        )

    @Test
    fun theUpdateToastSettingReadsItsSavedFlag() {
        assertEquals(false, read("update_toasts" to false).updateToasts)
        assertEquals(true, read().updateToasts)
    }

    @Test
    fun theContactLetterSideReadsItsSavedFlag() {
        assertEquals(true, read("contact_letters_at_end" to true).lettersAtEnd)
        assertEquals(false, read().lettersAtEnd)
    }

    @Test
    fun theSidebarSettingsReadTheirSavedText() {
        val sidebar =
            read(
                "sidebar_layout" to
                    listOf(
                        "sections=folders,mailboxes",
                        "hidden=folders",
                        "pinned=inbox,role:junk,folder:clients/acme",
                        "offered=contacts,inbox,role:scheduled,reminders,upcoming",
                        "sizes=wide:role:junk",
                        "mailboxes=rows",
                        "counts=total",
                        "folderColors=false",
                    ).joinToString("\n"),
                "start_page" to "role:sent",
            ).sidebar
        assertEquals(
            SidebarBehavior(
                SidebarLayout(
                    sections = listOf(SidebarSection.Folders, SidebarSection.Mailboxes),
                    hidden = setOf(SidebarSection.Folders),
                    pinned =
                        listOf(
                            SidebarPin.Inbox,
                            SidebarPin.Role(MailboxRole.Junk),
                            SidebarPin.Folder(listOf("clients", "acme")),
                            SidebarPin.Subscriptions,
                        ),
                    sizes = mapOf(SidebarPin.Role(MailboxRole.Junk) to PinSize.Wide),
                    mailboxes = MailboxStyle.Rows,
                    counts = SidebarCount.Total,
                    folderColors = false,
                ),
                startPage = SidebarPin.Role(MailboxRole.Sent),
            ),
            sidebar,
        )
    }

    @Test
    fun howLongMailStaysReadsItsSavedText() {
        val kept = read("keep_mail" to "month ada@example.org https://example.org/jmap\neverything bob").keepMail

        assertEquals(
            mapOf("ada@example.org https://example.org/jmap" to KeepMail.Month, "bob" to KeepMail.Everything),
            kept,
        )
    }
}
