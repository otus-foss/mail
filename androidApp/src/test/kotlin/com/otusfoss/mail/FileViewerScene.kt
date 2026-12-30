package com.otusfoss.mail

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.mail.core.messages.domain.MailAttachment
import com.otusfoss.mail.core.messages.domain.MessageContent
import com.otusfoss.mail.feature.read.presentation.ReadContext
import kotlinx.coroutines.runBlocking

internal const val PLAN = "Q4-plan-v3.pdf"
internal const val PICTURE = "whiteboard.jpg"

/** The viewer's main button, which screen readers, and tests, find by its label. */
internal const val OPEN_IN_APP = "Open in app"

/**
 * The launch thread's Read view, whose newest mail carries [attachments] that come through [files],
 * with its toasts in [toasts]. Its [body] replaces that mail's text.
 */
internal fun viewerContext(
    files: ScreenFiles,
    toasts: ToastState = ToastState(),
    attachments: List<MailAttachment> = ReadViewFixtures.attachments,
    body: String? = null,
): ReadContext =
    dateContext(
        ReadViewFixtures.thread,
        mailDates(),
        toasts = toasts,
        files = files.read,
        launch = { task -> runBlocking { task() } },
        content = { message ->
            val content = ReadViewFixtures.content(message)
            if (message.id != ReadViewFixtures.thread.first().id) return@dateContext content
            MessageContent(body ?: content.text, truncated = false, html = null, attachments = attachments)
        },
    )

/** Opens [name] from the files of the mail on screen, and waits for the viewer. */
internal fun ComposeTestRule.openFile(
    name: String,
    word: String = "3 files",
) {
    waitForShown(word).performClick()
    openListedFile(name)
}

/** Opens [name] from the files already listed, as after closing the viewer, and waits for it. */
internal fun ComposeTestRule.openListedFile(name: String) {
    waitForShown(name).performClick()
    waitForNode(hasContentDescription(OPEN_IN_APP))
    // A button that came under the finger takes no press for the time of a double tap.
    passDoubleTap()
    waitForIdle()
}

/** Closes the viewer with its chevron. */
internal fun ComposeTestRule.closeViewer() {
    onNodeWithContentDescription("Back").performClick()
    waitForIdle()
    passDoubleTap()
    waitForIdle()
}

/**
 * Opens [name] and holds the clock, so the toast that follows has not had its time yet. The clock
 * moves on only until the viewer and its pages are in place.
 */
internal fun ComposeTestRule.openFileUnderItsToast(name: String) {
    waitForShown("3 files").performClick()
    waitForShown(name)
    settlePages()
    mainClock.autoAdvance = false
    shown(name).performClick()
    repeat(TOAST_ROUNDS) {
        mainClock.advanceTimeBy(TOAST_ROUND_MILLIS)
        // The file is opened and drawn off the main thread, which gets real time as on a phone.
        Thread.sleep(TOAST_SLEEP_MILLIS)
    }
}

private const val TOAST_ROUNDS = 20
private const val TOAST_ROUND_MILLIS = 50L
private const val TOAST_SLEEP_MILLIS = 20L
