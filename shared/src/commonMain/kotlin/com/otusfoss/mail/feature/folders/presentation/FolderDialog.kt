package com.otusfoss.mail.feature.folders.presentation

import androidx.compose.runtime.saveable.Saver

/** The open folder popup. It names folders by id, so it survives reloads and saved state. */
sealed interface FolderDialog {
    val accountId: String

    /** A new folder under [parentId], or at the top level when it is null. */
    data class Create(
        override val accountId: String,
        val parentId: String?,
    ) : FolderDialog

    /** The [edit] of the folder [folderId]. */
    data class Edit(
        override val accountId: String,
        val folderId: String,
        val edit: FolderEdit,
    ) : FolderDialog

    companion object {
        val Saver: Saver<FolderDialog?, List<String>> =
            Saver(
                save = { dialog ->
                    when (dialog) {
                        is Create -> listOf(CREATE, dialog.accountId, dialog.parentId.orEmpty())
                        is Edit -> listOf(dialog.edit.key, dialog.accountId, dialog.folderId)
                        null -> null
                    }
                },
                restore = { (kind, accountId, target) ->
                    if (kind == CREATE) {
                        Create(accountId, target.ifEmpty { null })
                    } else {
                        FolderEdit.entries.firstOrNull { it.key == kind }?.let { Edit(accountId, target, it) }
                    }
                },
            )

        // A fixed key, as each edit's: release builds rename classes.
        private const val CREATE = "create"
    }
}

/** What a [FolderDialog.Edit] changes, saved by its fixed [key]. */
enum class FolderEdit(
    val key: String,
) {
    Rename("rename"),
    Delete("delete"),

    /** The folder the folder moves into, or the top level. */
    Move("move"),

    /** The folder's icon color, kept on this device. */
    Color("color"),
}
