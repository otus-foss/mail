package com.otusfoss.mail

import android.content.Context
import com.otusfoss.core.avatar.IconSource
import com.otusfoss.mail.core.categories.domain.InboxCategories
import com.otusfoss.mail.core.categories.domain.MailCategory
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.ActionBarLayout
import com.otusfoss.mail.core.messages.domain.ActionBarMode
import com.otusfoss.mail.core.messages.domain.ActionBarPlace
import com.otusfoss.mail.core.messages.domain.MailAction
import com.otusfoss.mail.core.messages.domain.RemoteImages
import com.otusfoss.mail.core.settings.domain.ActionBehavior
import com.otusfoss.mail.core.settings.domain.AvatarBehavior
import com.otusfoss.mail.core.settings.domain.DateStyle
import com.otusfoss.mail.core.settings.domain.InboxPill
import com.otusfoss.mail.core.settings.domain.ListBehavior
import com.otusfoss.mail.core.settings.domain.ListOrder
import com.otusfoss.mail.core.settings.domain.MailBehavior
import com.otusfoss.mail.core.settings.domain.MailListLayout
import com.otusfoss.mail.core.settings.domain.MailboxStyle
import com.otusfoss.mail.core.settings.domain.PreviewLines
import com.otusfoss.mail.core.settings.domain.ReadBehavior
import com.otusfoss.mail.core.settings.domain.SidebarBehavior
import com.otusfoss.mail.core.settings.domain.SidebarCount
import com.otusfoss.mail.core.settings.domain.SidebarLayout
import com.otusfoss.mail.core.settings.domain.SidebarSection
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode

/**
 * Mail settings through the device's SharedPreferences. What each saved text reads as is
 * `MailBehaviorFormatsTest`'s job, on the common store these preferences back.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.LEGACY)
class AndroidMailBehaviorStoreTest {
    private val context = RuntimeEnvironment.getApplication()
    private val preferences = context.getSharedPreferences("otus_mail_behavior", Context.MODE_PRIVATE)

    @Test
    fun eachSettingSurvivesReopeningTheStore() {
        listOf(pillsAndSidebar, actionBars, bulwarkIcons, categories, everyCategoryShown, images, mailList).forEach {
            preferences.edit().clear().apply()
            AndroidMailBehaviorStore(context).write(it)
            assertEquals(it, AndroidMailBehaviorStore(context).read())
        }
    }

    @Test
    fun websiteIconsStayOffUntilTurnedOn() {
        preferences.edit().clear().apply()
        val avatars = AndroidMailBehaviorStore(context).read().avatars
        assertEquals(false, avatars.websiteIcons)
        assertEquals(IconSource.Websites, avatars.iconSource)
    }

    @Test
    fun anEmptyPillRowReplacesSavedPills() {
        AndroidMailBehaviorStore(context).write(pillsAndSidebar)
        val emptied = pillsAndSidebar.copy(list = pillsAndSidebar.list.copy(pills = emptyList()))
        AndroidMailBehaviorStore(context).write(emptied)
        assertEquals(emptied, AndroidMailBehaviorStore(context).read())
    }

    @Test
    fun existingReadLaterSettingsGetTheirDefaultPills() {
        preferences
            .edit()
            .clear()
            .putBoolean("read_later", true)
            .apply()
        assertEquals(InboxPill.defaults(readLater = true), AndroidMailBehaviorStore(context).read().list.pills)
    }

    @Test
    fun categoryLinesThisVersionDoesNotKnowAreLeftOut() {
        preferences
            .edit()
            .clear()
            .putString("hidden_inbox_categories", "notifications\nforums")
            .putString("sender_categories", "x@y.example\tnotifications\nbad\tforums\nnotab\n\tnewsletters")
            .apply()
        val categories = AndroidMailBehaviorStore(context).read().list.categories
        assertEquals(setOf(MailCategory.Notifications), categories.hidden)
        assertEquals(mapOf("x@y.example" to MailCategory.Notifications), categories.senders)
    }

    private val pillsAndSidebar =
        MailBehavior(
            readLater = true,
            list =
                ListBehavior(
                    listOf(InboxPill.Role(MailboxRole.Archive), InboxPill.Filter.Flagged, InboxPill.ReadLater),
                ),
            sidebar =
                SidebarBehavior(
                    SidebarLayout(
                        sections = listOf(SidebarSection.Folders, SidebarSection.Mailboxes),
                        hidden = setOf(SidebarSection.Mailboxes),
                        mailboxes = MailboxStyle.Rows,
                        counts = SidebarCount.Total,
                    ),
                ),
        )

    private val actionBars =
        MailBehavior(
            readLater = true,
            actions =
                ActionBehavior(
                    barMode = ActionBarMode.Fixed,
                    bars =
                        mapOf(
                            ActionBarPlace.Inbox to ActionBarLayout(listOf(MailAction.Filters), MailAction.Search),
                            ActionBarPlace.Message to ActionBarLayout(listOf(MailAction.Spam), MailAction.ReadLater),
                            ActionBarPlace.Selection to ActionBarLayout(emptyList(), MailAction.Read),
                            ActionBarPlace.Compose to ActionBarLayout(listOf(MailAction.Discard), MailAction.Send),
                            ActionBarPlace.Everywhere to ActionBarLayout(listOf(MailAction.Reply), MailAction.Trash),
                        ),
                ),
        )

    private val bulwarkIcons =
        MailBehavior(
            avatars =
                AvatarBehavior(
                    websiteIcons = true,
                    iconSource = IconSource.Bulwark,
                    bulwarkAddress = "mail.example.net",
                ),
        )

    private val categories =
        MailBehavior(
            list =
                ListBehavior(
                    categories =
                        InboxCategories(
                            enabled = true,
                            hidden = setOf(MailCategory.Notifications, MailCategory.Newsletters),
                            senders =
                                mapOf(
                                    "news@shop.example" to MailCategory.Primary,
                                    "a@b.example" to MailCategory.Newsletters,
                                ),
                        ),
                ),
        )

    private val everyCategoryShown =
        MailBehavior(list = ListBehavior(categories = InboxCategories(enabled = true, hidden = emptySet())))

    private val images =
        MailBehavior(
            read =
                ReadBehavior(
                    remoteImages = RemoteImages.Never,
                    allowedSenders = listOf("grace@example.org", "news@sentry.example"),
                ),
        )

    private val mailList =
        MailBehavior(
            list =
                ListBehavior(
                    layout =
                        MailListLayout(
                            order = ListOrder.SenderFirst,
                            preview = PreviewLines.One,
                            showSender = false,
                            folderIcons = false,
                            dateStyle = DateStyle.Full,
                        ),
                ),
        )
}
