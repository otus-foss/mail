package com.otusfoss.mail

import android.view.WindowManager
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.LEGACY)
class ScreenSecurityTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private fun secure(): Boolean =
        compose.runOnIdle { compose.activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0 }

    @Test
    fun theScreenStaysCapturableUntilScreenSecurityIsOn() {
        val behavior = (compose.activity.application as OtusMailApplication).behavior
        assertFalse(secure())
        compose.runOnIdle { behavior.updatePrivacy { it.copy(screenSecurity = true) } }
        assertTrue(secure())
        compose.activityRule.scenario.recreate()
        assertTrue(secure())
        compose.runOnIdle { behavior.updatePrivacy { it.copy(screenSecurity = false) } }
        assertFalse(secure())
    }
}
