package com.otusfoss.mail

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performTextClearance
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.mail.feature.outofoffice.presentation.screens.OutOfOfficeReplyScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A reply being rewritten stays on when the activity is recreated, as after a rotation. */
@RunWith(RobolectricTestRunner::class)
class OutOfOfficeRecreationTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test
    fun anEmptiedMessageTurnsTheReplyOffOnlyWhenItsPageCloses() {
        val scene = OutOfOfficeScene()
        var open by mutableStateOf(true)
        scene.state.refresh()
        launchContent {
            OtusTheme {
                scene.state.accounts
                    .firstOrNull()
                    ?.takeIf { open }
                    ?.let { OutOfOfficeReplyScreen(scene.state, it, scene.dates, onBack = {}) }
            }
        }.use { activity ->
            compose.waitForNode(hasSetTextAction())
            compose.onNode(hasSetTextAction()).performTextClearance()
            activity.recreate()
            compose.waitForNode(hasSetTextAction())
            assertEquals(OutOfOfficeScene.AWAY, scene.stored["a"])
            compose.runOnIdle { open = false }
            compose.waitForIdle()
            assertFalse(requireNotNull(scene.stored["a"]).enabled)
        }
    }
}
