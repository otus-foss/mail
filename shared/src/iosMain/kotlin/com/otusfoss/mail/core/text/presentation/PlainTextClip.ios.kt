package com.otusfoss.mail.core.text.presentation

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import platform.Foundation.NSDate
import platform.Foundation.dateWithTimeIntervalSinceNow
import platform.UIKit.UIPasteboard
import platform.UIKit.UIPasteboardOptionExpirationDate
import platform.UIKit.UIPasteboardOptionLocalOnly

@OptIn(ExperimentalComposeUiApi::class)
internal actual suspend fun Clipboard.setPlainText(
    label: String,
    text: String,
    sensitive: Boolean,
) {
    if (!sensitive) return setClipEntry(ClipEntry.withPlainText(text))
    // Compose's entry takes no options, and without them Universal Clipboard would hand the text on.
    UIPasteboard.generalPasteboard.setItems(
        listOf(mapOf(UTF8_TEXT to text)),
        mapOf(
            UIPasteboardOptionLocalOnly to true,
            UIPasteboardOptionExpirationDate to NSDate.dateWithTimeIntervalSinceNow(SENSITIVE_SECONDS),
        ),
    )
}

private const val UTF8_TEXT = "public.utf8-plain-text"
private const val SENSITIVE_SECONDS = 600.0
