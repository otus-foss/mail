package com.otusfoss.mail

import android.content.Intent
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** Settings › License in the app as the device starts it, with the list of software this build carries. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class LicenseTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun theSourceCodeOpensInTheBrowser() {
        openLicense()
        compose.onNodeWithText("Source code").performClick()

        val asked = shadowOf(compose.activity).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, asked.action)
        assertEquals("https://github.com/otus-foss/mail", asked.dataString)
    }

    @Test
    fun aLicenseLeadsBackOneStepAtATimeAndSurvivesTheActivityBeingRecreated() {
        openLicense()
        compose.onNodeWithText("Other software").performClick()
        compose.waitUntilExactlyOneExists(hasText("AndroidX"), WAIT_MILLIS)
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("OkHttp"))
        compose.onNodeWithText("OkHttp").performClick()
        compose.waitUntilExactlyOneExists(hasText(COPYRIGHT), WAIT_MILLIS)

        compose.activityRule.scenario.recreate()

        compose.waitUntilExactlyOneExists(hasText(COPYRIGHT), WAIT_MILLIS)
        compose.back()
        compose.waitUntilExactlyOneExists(hasText("AndroidX") or hasText("Okio"), WAIT_MILLIS)
        compose.onNodeWithContentDescription("Back").performClick()
        compose.waitUntilExactlyOneExists(hasText("Source code"), WAIT_MILLIS)
        compose.back()
        compose.onNodeWithText("Appearance").assertExists()
    }

    @Test
    fun searchFindsTheSourceCodeAndTheOtherSoftware() {
        compose.openSettings()
        compose.onNodeWithContentDescription("Search settings").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("libraries")
        compose.onNodeWithText("Other software").performClick()
        compose.waitUntilExactlyOneExists(hasText("AndroidX"), WAIT_MILLIS)
    }

    private fun openLicense() {
        compose.openSettings()
        compose.tapRow("License")
        compose.waitUntilExactlyOneExists(hasText("Source code"), WAIT_MILLIS)
    }

    private companion object {
        // The text comes from a background thread, which a busy machine can keep waiting for seconds.
        const val WAIT_MILLIS = 20_000L

        const val COPYRIGHT = "Copyright 2019 Square, Inc."
    }
}
