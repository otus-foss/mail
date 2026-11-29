package com.otusfoss.mail

import android.content.Context
import android.os.Looper
import android.view.WindowManager
import com.otusfoss.mail.core.settings.domain.MailBehavior
import com.otusfoss.mail.core.settings.domain.PrivacyBehavior
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.LEGACY)
class ScreenSecurityTest {
    private val context = RuntimeEnvironment.getApplication()

    private fun secure(): Boolean {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        return activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0
    }

    @Test
    fun theScreenStaysCapturableUntilScreenSecurityIsOn() {
        context
            .getSharedPreferences("otus_mail_behavior", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .apply()
        assertFalse(secure())
        // The app holds one behavior state for the process, so a setting changes through it, as in Settings.
        (context as OtusMailApplication).behavior.updatePrivacy { it.copy(screenSecurity = true) }
        assertTrue(secure())
    }

    @Test
    fun theKeyboardIsIncognitoByDefaultAndBothChoicesSurviveReopeningTheStore() {
        context
            .getSharedPreferences("otus_mail_behavior", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .apply()
        val defaults = AndroidMailBehaviorStore(context).read()
        assertTrue(defaults.privacy.incognitoKeyboard)
        assertFalse(defaults.privacy.screenSecurity)
        val saved = MailBehavior(privacy = PrivacyBehavior(screenSecurity = true, incognitoKeyboard = false))
        AndroidMailBehaviorStore(context).write(saved)
        assertEquals(saved, AndroidMailBehaviorStore(context).read())
    }
}
