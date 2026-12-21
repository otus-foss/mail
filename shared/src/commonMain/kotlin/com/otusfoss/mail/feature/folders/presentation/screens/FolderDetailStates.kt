package com.otusfoss.mail.feature.folders.presentation.screens

import com.otusfoss.mail.core.messages.domain.AddressBook
import com.otusfoss.mail.feature.folders.presentation.FolderColorsState
import com.otusfoss.mail.feature.folders.presentation.FolderRulesState
import com.otusfoss.mail.feature.folders.presentation.FoldersState

/** The state holders a folder page reads and changes. */
class FolderDetailStates(
    val folders: FoldersState,
    val colors: FolderColorsState,
    val rules: FolderRulesState,
    /** The people search the rule sheet suggests addresses from. */
    val addressBook: AddressBook,
)
