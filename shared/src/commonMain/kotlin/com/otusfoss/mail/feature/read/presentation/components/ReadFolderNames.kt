package com.otusfoss.mail.feature.read.presentation.components

import com.otusfoss.core.designsystem.mail.folders.components.FolderName
import com.otusfoss.core.designsystem.theme.colors.FolderColor
import com.otusfoss.mail.core.mailbox.presentation.symbol
import com.otusfoss.mail.core.messages.domain.MessageFolder

/** [folder] as the details name it, by its full path: its own color, or its role's outlined icon. */
internal fun folderName(folder: MessageFolder): FolderName =
    FolderName(
        folder.path,
        folder.color?.let(FolderColor::named),
        folder.system,
        folder.role?.symbol,
    )
