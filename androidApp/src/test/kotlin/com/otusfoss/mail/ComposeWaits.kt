package com.otusfoss.mail

import android.os.Looper
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import org.robolectric.Shadows.shadowOf

/** How long a UI test waits for the app, such as for a fake server's answer to show. */
internal const val WAIT_MILLIS = 5_000L

/** Waits until [condition] holds. */
internal fun ComposeTestRule.waitFor(condition: () -> Boolean) =
    waitUntil(WAIT_MILLIS) {
        // Work that belongs to the process runs on the main looper, which a condition without nodes never idles.
        shadowOf(Looper.getMainLooper()).idle()
        condition()
    }

/** Waits until some node matches [matcher]. */
internal fun ComposeTestRule.waitForNode(matcher: SemanticsMatcher) =
    waitFor { onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }

/** Waits until no node matches [matcher], such as once a sheet has closed. */
internal fun ComposeTestRule.waitForNoNode(matcher: SemanticsMatcher) =
    waitFor { onAllNodes(matcher).fetchSemanticsNodes().isEmpty() }

/** Waits until some node's text contains [text]. */
internal fun ComposeTestRule.waitForText(text: String) = waitForNode(hasText(text, substring = true))

/** Waits until the app has sent [server] a request that mentions all of [mentions]. */
internal fun ComposeTestRule.waitForCall(
    server: FakeFolderServer,
    vararg mentions: String,
) = waitFor { server.calls.any { call -> mentions.all { it in call } } }

/** Waits as [waitForCall] does, then returns every request so far that mentions all of [mentions]. */
internal fun ComposeTestRule.callsWith(
    server: FakeFolderServer,
    vararg mentions: String,
): List<String> {
    waitForCall(server, *mentions)
    return server.calls.filter { call -> mentions.all { it in call } }
}
