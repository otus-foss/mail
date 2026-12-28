package com.otusfoss.mail.core.text.presentation

import androidx.compose.ui.platform.Clipboard

/**
 * Puts [text] on the clipboard; [label] names it where the platform shows one. A [sensitive] text,
 * such as a one-time code, stays out of the platform's preview of what was copied, or, where the
 * platform has no such mark, stays on this device and leaves the clipboard after a while.
 */
internal expect suspend fun Clipboard.setPlainText(
    label: String,
    text: String,
    sensitive: Boolean = false,
)
