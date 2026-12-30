package com.otusfoss.mail.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_account_circle
import com.otusfoss.core.designsystem.resources.symbol_folder
import com.otusfoss.core.designsystem.resources.symbol_group
import com.otusfoss.core.designsystem.resources.symbol_lock
import com.otusfoss.core.designsystem.resources.symbol_newspaper
import com.otusfoss.core.designsystem.resources.symbol_notifications
import com.otusfoss.core.designsystem.resources.symbol_palette
import com.otusfoss.core.designsystem.resources.symbol_tune
import com.otusfoss.core.designsystem.resources.symbol_workspace_premium
import com.otusfoss.core.settings.presentation.SettingsIndexScope
import com.otusfoss.core.settings.presentation.SettingsItem
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import com.otusfoss.core.settings.presentation.components.PageRowSpec
import com.otusfoss.core.settings.presentation.components.row
import com.otusfoss.core.settings.presentation.components.sections
import com.otusfoss.core.settings.presentation.screens.CHANGELOG_TITLE
import com.otusfoss.core.settings.presentation.screens.CONTRIBUTORS_TITLE
import com.otusfoss.core.settings.presentation.screens.LICENSE_SUMMARY
import com.otusfoss.core.settings.presentation.screens.LICENSE_TITLE
import com.otusfoss.core.settings.presentation.screens.OTHER_SOFTWARE_TITLE
import com.otusfoss.core.settings.presentation.screens.SOURCE_CODE_TITLE
import com.otusfoss.core.settings.presentation.settingsIndex
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import com.otusfoss.mail.core.settings.presentation.PRIVACY_TITLE
import com.otusfoss.mail.feature.compose.presentation.components.SENDER_NAME_ROW
import com.otusfoss.mail.feature.compose.presentation.name
import com.otusfoss.mail.feature.folders.presentation.screens.FOLDERS_TITLE
import com.otusfoss.mail.feature.mailsettings.presentation.components.BehaviorPages
import com.otusfoss.mail.feature.mailsettings.presentation.components.OutOfOfficeRow
import com.otusfoss.mail.feature.mailsettings.presentation.components.ReadingSources
import com.otusfoss.mail.feature.mailsettings.presentation.components.TemplatesRow
import com.otusfoss.mail.feature.mailsettings.presentation.components.alertButtonsRow
import com.otusfoss.mail.feature.mailsettings.presentation.components.defaultCalendarRows
import com.otusfoss.mail.feature.mailsettings.presentation.components.mailBehaviorSettings
import com.otusfoss.mail.feature.mailsettings.presentation.components.mailListRow
import com.otusfoss.mail.feature.mailsettings.presentation.components.privacySettings
import com.otusfoss.mail.feature.mailsettings.presentation.components.storageRow
import com.otusfoss.mail.feature.mailsettings.presentation.components.updateToastRow
import com.otusfoss.mail.feature.mailsettings.presentation.screens.MAIL_BEHAVIOR_TITLE
import com.otusfoss.mail.feature.notifications.domain.NotificationPreviews
import com.otusfoss.mail.feature.notifications.presentation.NotificationSettingsState
import com.otusfoss.mail.feature.notifications.presentation.screens.deliveryLabel
import com.otusfoss.mail.feature.notifications.presentation.screens.deliverySummary
import com.otusfoss.mail.feature.notifications.presentation.short
import com.otusfoss.mail.feature.notifications.presentation.title

/**
 * Every Mail settings page and setting that search finds; the settings home lists the top-level
 * pages. Each result opens its page through [navigation] with the setting found.
 */
@Composable
internal fun mailSettingsIndex(
    states: MailStates,
    settings: SharedSettings,
    navigation: MailNavigation,
): List<SettingsItem> {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val dateFormatter = LocalDateFormatter.current
    val folderPills = rememberFolderPills(states)
    val open = navigation::finder
    val behaviorPages = behaviorPages(states, open)
    LoadDefaultCalendars(states)
    return settingsIndex {
        page(
            EMAIL_ACCOUNTS_TITLE,
            open(MailPage.EmailAccounts),
            Res.drawable.symbol_account_circle,
            summary = accountsSummary(states.accounts.accounts.size),
        ) {
            keywords("JMAP", "Server", "Sign in")
            if (states.accounts.accounts.isNotEmpty()) {
                setting(
                    SENDER_NAME_ROW,
                    states.compose.senderNames.identities
                        .singleOrNull()
                        ?.name
                        ?.ifEmpty { null },
                    keywords = listOf("Sender name", "Your name", "From"),
                )
            }
        }
        states.notifications?.let { notifications(it, states.behavior, states.accounts.accounts.isNotEmpty(), open) }
        appearance(settings, mailListRow(states.behavior, dateFormatter, open(MailPage.MailListSettings)), open)
        page(
            MAIL_BEHAVIOR_TITLE,
            open(MailPage.Behavior),
            Res.drawable.symbol_tune,
            summary = "Inbox, sidebar, swipes, reading, and writing",
        ) {
            val startPages = states.sidebarPinOptions()
            val reading = readingSources(states, behaviorPages)
            sections(mailBehaviorSettings(states.behavior, folderPills, startPages, rtl, behaviorPages, reading))
        }
        privacy(states, open)
        page(
            FOLDERS_TITLE,
            open(MailPage.Folders),
            Res.drawable.symbol_folder,
            summary = "Folders and the rules that sort new mail",
        ) { keywords("Filters", "Labels", "Rules", "Sieve", "Regex") }
        about(open)
    }
}

/** What the Reading rows of Mail behavior, whose rows lead to [pages], take from elsewhere in Mail. */
internal fun readingSources(
    states: MailStates,
    pages: BehaviorPages,
) = ReadingSources(
    states.dateModel,
    storageRow(states.storage, states.accounts.accounts, pages.storage),
    defaultCalendarRows(states.defaultCalendars, states.accounts.accounts),
)

/** Reads each account's default calendar as a page that shows it opens. */
@Composable
internal fun LoadDefaultCalendars(states: MailStates) {
    val loginIds = states.accounts.accounts.map { it.id }
    LaunchedEffect(states, loginIds) { states.defaultCalendars.refresh(loginIds) }
}

/** The pages Mail behavior's rows lead to, each opened with [open]. */
@Composable
internal fun behaviorPages(
    states: MailStates,
    open: (MailPage) -> (String?) -> Unit,
): BehaviorPages =
    BehaviorPages(
        sidebar = open(MailPage.SidebarSettings),
        pinned = open(MailPage.PinnedSettings),
        filterPanel = open(MailPage.FilterPanelSettings),
        actionBar = open(MailPage.ActionBarSettings),
        signatures = open(MailPage.Signatures),
        templates = TemplatesRow(states.templates.templates.size, open(MailPage.Templates)),
        storage = open(MailPage.Storage),
        outOfOffice = outOfOfficeSummary(states)?.let { OutOfOfficeRow(it, open(MailPage.OutOfOffice)) },
    )

/** The Appearance page, with Mail's App icon and [mailList] rows among the shared ones. */
private fun SettingsIndexScope.appearance(
    settings: SharedSettings,
    mailList: PageRowSpec,
    open: (MailPage) -> (String?) -> Unit,
) {
    page(
        "Appearance",
        open(MailPage.Appearance),
        Res.drawable.symbol_palette,
        summary = "Theme, app icon, mail list, dates, and animations",
    ) {
        sections(settings.mailAppearance(mailList, open(MailPage.ThemeSettings)))
    }
}

/** The Privacy & security page, with the settings file's rows where the platform can open and save files. */
private fun SettingsIndexScope.privacy(
    states: MailStates,
    open: (MailPage) -> (String?) -> Unit,
) {
    page(
        PRIVACY_TITLE,
        open(MailPage.Privacy),
        Res.drawable.symbol_lock,
        summary = "Remote images, avatars, and this device",
    ) {
        keywords("Security")
        sections(
            privacySettings(
                states.behavior,
                states.devicePrivacy,
                states.imageRoute,
                files = states.settingsFile,
                openAllowed = open(MailPage.AllowedSenders),
            ),
        )
    }
}

/**
 * The Notifications page, which shows only where pushes are available. [hasAccounts] gates its
 * overrides, and the alert buttons show with previews, as on the page.
 */
private fun SettingsIndexScope.notifications(
    state: NotificationSettingsState,
    behavior: MailBehaviorState,
    hasAccounts: Boolean,
    open: (MailPage) -> (String?) -> Unit,
) {
    page(
        "Notifications",
        open(MailPage.Notifications),
        Res.drawable.symbol_notifications,
        summary = state.deliverySummary,
    ) {
        keywords("Push", "Alerts")
        section("New mail") { setting("Instant delivery", state.deliveryLabel) }
        // The page shows previews only where they can be saved, and their overrides only with accounts.
        val previews = state.previews ?: return@page
        section("Previews") {
            setting(
                "All mail",
                previews.all.short,
                NotificationPreviews.entries.map { it.title },
                keywords = listOf("Lock screen", "Previews"),
            )
            if (hasAccounts) page("Accounts and addresses", open(MailPage.NotificationOverrides))
        }
        section("Buttons") { row(alertButtonsRow(behavior)) }
        section("Updates") { row(updateToastRow(behavior)) }
    }
}

/** What Mail is rather than how it works, apart from the settings above it. */
private fun SettingsIndexScope.about(open: (MailPage) -> (String?) -> Unit) {
    page(CHANGELOG_TITLE, open(MailPage.Changelog), Res.drawable.symbol_newspaper, startsGroup = true) {
        keywords("What's new", "Release notes", "Updates", "Version")
    }
    page(CONTRIBUTORS_TITLE, open(MailPage.Contributors), Res.drawable.symbol_group) {
        keywords("GitHub", "Developers", "Authors", "Credits", "People", "About")
    }
    page(
        LICENSE_TITLE,
        open(MailPage.License),
        Res.drawable.symbol_workspace_premium,
        summary = LICENSE_SUMMARY,
    ) {
        keywords("GPL", "Open source", "Copyright", "Legal")
        setting(SOURCE_CODE_TITLE, keywords = listOf("GitHub", "Repository"))
        page(OTHER_SOFTWARE_TITLE, open(MailPage.OtherSoftware)) { keywords("Libraries", "Third party", "Credits") }
    }
}

private fun accountsSummary(count: Int): String =
    when (count) {
        0 -> "Connect a JMAP server"
        1 -> "1 account connected"
        else -> "$count accounts connected"
    }
