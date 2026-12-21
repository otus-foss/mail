package com.otusfoss.mail.feature.folders.presentation

import com.otusfoss.mail.core.messages.domain.AddressBook

/** The state holders a folder page reads and changes. */
class FolderDetailStates(
    val folders: FoldersState,
    val colors: FolderColorsState,
    val rules: FolderRulesState,
    /** The people search the rule sheet suggests addresses from. */
    val addressBook: AddressBook,
)
