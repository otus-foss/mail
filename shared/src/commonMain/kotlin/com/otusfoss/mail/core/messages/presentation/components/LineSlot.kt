package com.otusfoss.mail.core.messages.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.otusfoss.core.designsystem.shared.rows.components.Collapsible

/** The [line] for [value], which opens once there is one, and closes with the last one once it is gone. */
@Composable
internal fun <T : Any> LineSlot(
    value: T?,
    line: @Composable (T) -> Unit,
) {
    val kept = remember { Kept(value) }
    val shown = value ?: kept.value
    kept.value = shown
    Collapsible(value != null) { shown?.let { line(it) } }
}

private class Kept<T>(
    var value: T,
)
