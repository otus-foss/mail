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

/**
 * Lets every page load that is still to come start. A page is built off the main thread, so both the
 * test's clock and real time get to pass.
 */
internal fun ComposeTestRule.settlePages() {
    repeat(SETTLE_ROUNDS) {
        mainClock.advanceTimeBy(SETTLE_ROUND_MILLIS)
        waitForIdle()
        Thread.sleep(SETTLE_SLEEP_MILLIS)
    }
    waitForIdle()
}

/** Waits until some node matches [matcher]. */
internal fun ComposeTestRule.waitForNode(matcher: SemanticsMatcher) =
    waitFor { onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }

/** Waits until no node matches [matcher], such as once a sheet has closed. */
internal fun ComposeTestRule.waitForNoNode(matcher: SemanticsMatcher) =
    waitFor { onAllNodes(matcher).fetchSemanticsNodes().isEmpty() }

/** Lets the time of a double tap pass, in which a button that took another's place takes no press. */
internal fun ComposeTestRule.passDoubleTap() = mainClock.advanceTimeBy(DOUBLE_TAP_MILLIS)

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

private const val DOUBLE_TAP_MILLIS = 1_000L
private const val SETTLE_ROUNDS = 12
private const val SETTLE_ROUND_MILLIS = 100L
private const val SETTLE_SLEEP_MILLIS = 25L
