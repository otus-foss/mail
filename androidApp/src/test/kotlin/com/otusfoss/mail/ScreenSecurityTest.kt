package com.otusfoss.mail

import android.view.WindowManager
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.core.view.WindowCompat
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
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

    private fun lightStatusBars(): Boolean =
        compose.runOnIdle {
            val window = compose.activity.window
            WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars
        }

    @Test
    fun theSystemBarIconsStayReadableAfterATurn() {
        // The app's theme is dark while the phone is in light mode, so the two ask for different icons.
        assertFalse(lightStatusBars())
        RuntimeEnvironment.setQualifiers("+land")
        // What Android's window does for a change the activity handles itself.
        compose.runOnUiThread {
            compose.activity.window.decorView
                .dispatchConfigurationChanged(compose.activity.resources.configuration)
        }
        assertFalse(lightStatusBars())
    }
}
