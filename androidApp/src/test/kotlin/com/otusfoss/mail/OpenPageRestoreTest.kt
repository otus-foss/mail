package com.otusfoss.mail

import android.os.Bundle
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner

/** After the system ends the app, Mail opens again on the page that was open. */
@RunWith(RobolectricTestRunner::class)
class OpenPageRestoreTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test
    fun theOpenPageComesBackAfterTheSystemEndsTheApp() {
        val mail = launchTurnableApp(FakeFolderServer().services())
        compose.waitForText("Welcome")
        compose.onNodeWithContentDescription("Open navigation").performClick()
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.waitForText("Appearance")
        // Ending the app keeps only the saved state, so a new activity starts from that alone.
        val saved = Bundle()
        mail
            .saveInstanceState(saved)
            .pause()
            .stop()
            .destroy()
        Robolectric.buildActivity(FakeAppActivity::class.java).setup(saved).use {
            compose.waitForText("Appearance")
        }
    }
}
