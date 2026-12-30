package com.otusfoss.mail.core.settings.presentation

import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.settings.domain.InboxPill
import org.jetbrains.compose.resources.DrawableResource

/**
 * A folder pill the accounts' folders can fill: its [label] and [icon], the folders it loads as
 * [scope], and the [group] and [path] Settings lists it under. App wiring finds these, because the
 * inbox feature does not know folders.
 */
data class FolderPillOption(
    val pill: InboxPill.FolderPill,
    val label: String,
    val icon: DrawableResource,
    val scope: MailScope,
    val group: String,
    val path: List<String> = listOf(label),
) {
    fun scopeFor(accounts: Set<String>): MailScope =
        if (accounts.isEmpty()) {
            scope
        } else {
            when (scope) {
                is MailScope.Folder -> MailScope.Folders(setOf(scope).filter { it.accountId in accounts }.toSet())
                is MailScope.Folders -> scope.copy(folders = scope.folders.filter { it.accountId in accounts }.toSet())
                else -> scope
            }
        }
}

/** The pills a page's row shows, in order. Folder pills appear only with an option in [folders]. */
class InboxPills(
    val pills: List<InboxPill> = InboxPill.defaults(readLater = false),
    val folders: List<FolderPillOption> = emptyList(),
    val foldersLoaded: Boolean = true,
    val views: Map<InboxPill.View, String> = emptyMap(),
) {
    /** Only show shortcuts whose folders or saved views still exist. */
    val shown: List<InboxPill>
        get() =
            pills.filter { pill ->
                when (pill) {
                    is InboxPill.Filter -> true
                    is InboxPill.View -> pill in views
                    is InboxPill.FolderPill -> folders.any { it.pill == pill }
                }
            }

    fun option(pill: InboxPill.FolderPill?): FolderPillOption? =
        pill?.takeIf { it in pills }?.let { wanted -> folders.firstOrNull { it.pill == wanted } }
}
