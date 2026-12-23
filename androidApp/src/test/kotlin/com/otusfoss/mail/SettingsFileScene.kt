package com.otusfoss.mail

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.AndroidComposeTestRule

/** Settings of another device: Ada's and Grace's folder colors, a pinned address, and quoted text shown. */
internal const val SETTINGS = """{
    "accounts": [
        {"id": "1", "address": "ada@example.org", "folders": {"1": ["Receipts"]}},
        {"id": "2", "address": "grace@example.org", "folders": {"1": ["Clients"]}}
    ],
    "sections": {
        "appearance": {"font": "default"},
        "reading": {"show_quotes": true},
        "folder_colors": {"1:1": "Orange", "1:2": "Blue"},
        "pinned_addresses": {"1": ["team@example.org"]}
    },
    "format": "otus-mail-settings",
    "version": 1
}"""

/**
 * Waits until [done], running what the main thread was asked to do. Files are read off the main
 * thread, which the test clock does not cover.
 */
internal fun AndroidComposeTestRule<*, *>.waitForFile(done: () -> Boolean) =
    waitUntil(timeoutMillis = 5_000) {
        waitForIdle()
        done()
    }

/** Whether the import sheet shows, by the scrim behind it. */
internal fun AndroidComposeTestRule<*, *>.sheetIsOpen(): Boolean =
    onAllNodes(hasContentDescription("Dismiss Import settings")).fetchSemanticsNodes().isNotEmpty()
