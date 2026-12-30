package com.otusfoss.mail.feature.mailsettings.presentation.components

import androidx.compose.runtime.Composable
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_bookmark
import com.otusfoss.core.designsystem.resources.symbol_filter_alt
import com.otusfoss.core.designsystem.resources.symbol_filter_list
import com.otusfoss.core.designsystem.resources.symbol_inbox
import com.otusfoss.core.designsystem.resources.symbol_label
import com.otusfoss.core.designsystem.resources.symbol_menu
import com.otusfoss.core.settings.presentation.components.ChoiceRowSpec
import com.otusfoss.core.settings.presentation.components.PageRowSpec
import com.otusfoss.core.settings.presentation.components.SettingRowSpec
import com.otusfoss.core.settings.presentation.components.SettingsSectionSpec
import com.otusfoss.core.settings.presentation.components.ToggleRowSpec
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.settings.domain.InboxPill
import com.otusfoss.mail.core.settings.domain.SidebarPin
import com.otusfoss.mail.core.settings.presentation.FolderPillOption
import com.otusfoss.mail.core.settings.presentation.InboxPills
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import com.otusfoss.mail.core.settings.presentation.SidebarPinOption
import com.otusfoss.mail.core.settings.presentation.sectionSummary
import com.otusfoss.mail.feature.mailsettings.presentation.inboxSummary

/**
 * Settings › Mail behavior: how Mail acts, in the order the user meets it. Inbox holds what the
 * Inbox lists and its pills, Panels the start page, the sidebar, and the filter
 * panel, then Actions, Reading, and Writing, with the default calendars between the last two when
 * there are several accounts. [folderPills] are the folder pills the accounts'
 * folders can fill, [startPages] the sidebar mailboxes Mail can open on, and [rtl] names the swipes
 * by their physical direction. [reading] is what the Reading rows take from elsewhere. [moveFolders]
 * are the folders a swipe can move mail to, each with its icon color name; search, which only lists
 * the rows, passes none. Each change is saved at once.
 */
fun mailBehaviorSettings(
    state: MailBehaviorState,
    folderPills: List<FolderPillOption>,
    startPages: List<SidebarPinOption>,
    rtl: Boolean,
    pages: BehaviorPages,
    reading: ReadingSources,
    moveFolders: List<FolderOption> = emptyList(),
): List<SettingsSectionSpec> =
    listOfNotNull(
        SettingsSectionSpec("Inbox", inboxRows(state, folderPills, startPages)),
        SettingsSectionSpec("Panels", panelRows(state, startPages, pages)),
        SettingsSectionSpec("Actions", actionRows(state, rtl, moveFolders, pages.actionBar)),
        SettingsSectionSpec("Reading", readingRows(state, reading)),
        reading.calendars.section,
        SettingsSectionSpec("Writing", writingRows(state, pages)),
    )

/** What the Inbox lists and the inbox pills, each in a sheet, and Read later. */
private fun inboxRows(
    state: MailBehaviorState,
    folderPills: List<FolderPillOption>,
    startPages: List<SidebarPinOption>,
): List<SettingRowSpec> {
    val behavior = state.behavior
    val views =
        startPages.mapNotNull { option ->
            (option.pin as? SidebarPin.View)?.let { InboxPill.View(it.id) to option.title }
        }
    val pills = InboxPills(behavior.list.pills, folderPills, views = views.toMap())
    return listOf(
        ChoiceRowSpec(
            "Inbox shows",
            inboxSummary(behavior.list.inbox),
            { InboxContentsSheet(state, it) },
            icon = Res.drawable.symbol_inbox,
            keywords = listOf(MailboxRole.Archive.title, MailboxRole.Junk.title, MailboxRole.Trash.title, "All mail"),
        ),
        ChoiceRowSpec(
            "Pills",
            shownCount(pills.shown.size),
            { PillsSheet(state, pills, it) },
            icon = Res.drawable.symbol_filter_list,
            description = if (views.isEmpty()) "Filters and folders above your mail" else "Filters, views and folders",
            keywords = listOf("Chips", "Tabs", "Views", "Shortcuts"),
        ),
        ToggleRowSpec(
            "Read later",
            behavior.readLater,
            { on -> state.update { it.withReadLater(on) } },
            Res.drawable.symbol_bookmark,
            description = "One list for mail you save from every account",
            keywords = listOf("Save for later"),
        ),
    )
}

@Composable
internal fun PillsSheet(
    state: MailBehaviorState,
    pills: InboxPills,
    onDismiss: () -> Unit,
) {
    InboxPillsSheet(
        pills,
        onApply = { chosen -> state.updateList { it.copy(pills = chosen) } },
        onDismiss = onDismiss,
    )
}

/** The page Mail opens on among [startPages], and the sidebar's and filter panel's pages. */
private fun panelRows(
    state: MailBehaviorState,
    startPages: List<SidebarPinOption>,
    pages: BehaviorPages,
): List<SettingRowSpec> {
    val behavior = state.behavior
    return listOf(
        startPageRow(state, startPages),
        PageRowSpec(
            "Sidebar",
            pages.sidebar,
            value = behavior.sidebar.layout.sectionSummary,
            icon = Res.drawable.symbol_menu,
            keywords = listOf("Navigation", "Drawer"),
        ) { sidebarSettings(state, startPages, pages.pinned) },
        PageRowSpec(
            "Filter panel",
            pages.filterPanel,
            value = filterPanelSummary(behavior.list.filters.sections.size),
            icon = Res.drawable.symbol_filter_alt,
            keywords = listOf("Control panel", "Filters"),
        ) { filterPanelSettings(state) },
    )
}

/** The Filter panel row's summary: how many sections the panel shows. */
private fun filterPanelSummary(count: Int): String =
    when (count) {
        0 -> "No sections"
        1 -> "1 section"
        else -> "$count sections"
    }
