package com.otusfoss.mail.feature.folders.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.otusfoss.core.designsystem.theme.colors.FolderColor
import com.otusfoss.mail.core.mailbox.AccountFolders
import com.otusfoss.mail.core.mailbox.FolderKey
import com.otusfoss.mail.core.mailbox.MailFolder
import com.otusfoss.mail.core.mailbox.SharedFolder
import com.otusfoss.mail.core.storage.DeviceStore
import com.otusfoss.mail.feature.folders.domain.FolderColors
import com.otusfoss.mail.feature.folders.domain.colorable

/**
 * The saved folder colors and the color each folder shows. [accounts] supplies the loaded folders,
 * which say which folder is Read later; [shown] is the Folder colors switch. Changes are written to
 * [store] before they are shown.
 */
class FolderColorsState(
    private val store: DeviceStore<FolderKey, String>? = null,
    private val accounts: () -> List<AccountFolders> = { emptyList() },
    private val shown: () -> Boolean = { true },
) {
    var colors by mutableStateOf(saved() ?: FolderColors())
        private set

    /** The color name [folder] shows; null for the default icon color. */
    fun colorOf(folder: MailFolder): String? = if (shown() && colorable(folder)) colors.of(folder) else null

    /** The color name the shared folder's row shows; null for the default icon color. */
    fun groupColorOf(shared: SharedFolder): String? =
        shared.folders
            .firstOrNull()
            ?.takeIf { shown() && colorable(it) }
            ?.let { colors.of(shared) }

    /** Whether the user may choose a color for [folder]; true even while the switch is off. */
    fun colorable(folder: MailFolder): Boolean =
        accounts().account(folder.accountId)?.colorable(folder) ?: folder.isCustom

    /**
     * Gives [folders] the color [name], or the default for null. A shared folder passes all its
     * accounts' folders, so they share one color.
     */
    fun setColor(
        folders: List<MailFolder>,
        name: String?,
    ) = update { it.with(folders.filter(::colorable), name) }

    /**
     * Forgets [folder]'s color once the server has deleted it. A shared mailbox has none, and its id
     * can be one of the login's own folders', whose color stays.
     */
    fun forget(folder: MailFolder) {
        if (folder.sharedIn == null) update { it.without(folder) }
    }

    /** The color name of the folder [parentId]; null at the top level or when it has none. */
    fun parentColorOf(
        accountId: String,
        parentId: String?,
    ): String? = parentId?.let { accounts().account(accountId)?.folder(it) }?.let(colors::of)

    /**
     * The color a new folder under [parentId] starts with, or null while colors are hidden: the step
     * after a colored parent's color, or its last step again, else the color fewest folders have.
     */
    fun newFolderColor(
        accountId: String,
        parentId: String?,
    ): String? {
        if (!shown()) return null
        val parent = FolderColor.named(parentColorOf(accountId, parentId))
        val color = if (parent == FolderColor.Default) nextFolderColor(colors.names.values) else parent.next ?: parent
        return color.name
    }

    /** Reads the store again, as after an account is removed. */
    fun reload() {
        colors = saved() ?: colors
    }

    /**
     * Starts from the stored colors, so it never writes back an account removed since the last read.
     * With [onlyStored], as for an import, it throws when the device cannot store them, which then stay.
     */
    fun update(
        onlyStored: Boolean = false,
        change: (FolderColors) -> FolderColors,
    ) {
        val next = change(saved() ?: colors)
        if (onlyStored) check(store?.commit(next.names) != false) else store?.write(next.names)
        colors = next
    }

    private fun saved(): FolderColors? = store?.read()?.let(::FolderColors)
}

private fun List<AccountFolders>.account(accountId: String): AccountFolders? = firstOrNull { it.accountId == accountId }
