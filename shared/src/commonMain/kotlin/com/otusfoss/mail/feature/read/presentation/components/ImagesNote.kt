package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.runtime.Composable
import com.otusfoss.core.designsystem.mail.read.components.ContextLine
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import org.jetbrains.compose.resources.DrawableResource

/** What the line about a page's remote images says, and what it offers. */
internal class ImagesNote(
    val icon: DrawableResource,
    val text: String,
    val action: UiAction?,
)

@Composable
internal fun ImagesLine(note: ImagesNote) = ContextLine(note.icon, note.text, action = note.action)
