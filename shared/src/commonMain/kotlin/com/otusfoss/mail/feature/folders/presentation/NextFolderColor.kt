package com.otusfoss.mail.feature.folders.presentation

import com.otusfoss.core.designsystem.theme.colors.FolderColor

/**
 * The first color in [FolderColor] order that is used least often among the [used] color names,
 * leaving out [FolderColor.Default], so new folders get every color once before any color repeats.
 */
fun nextFolderColor(used: Collection<String>): FolderColor {
    val counts = used.groupingBy { it }.eachCount()
    return FolderColor.entries.filter { it != FolderColor.Default }.minBy { counts[it.name] ?: 0 }
}
