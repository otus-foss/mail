package com.otusfoss.mail

import android.app.Application
import android.content.ComponentName
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.otusfoss.mail.app.App
import com.otusfoss.mail.app.MailServices
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** An open rule keeps what the user set when the activity is recreated, as after a change to the dark theme. */
@RunWith(RobolectricTestRunner::class)
class RuleDraftRecreationTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val server = FakeFolderServer()

    @Before
    fun setUp() {
        services = server.services()
        val context = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(context.packageManager).addActivityIfNotPresent(ComponentName(context, FakeAppActivity::class.java))
    }

    private fun tap(text: String) = compose.onNode(hasText(text) and hasClickAction()).performClick()

    private fun openSettings(row: String) {
        compose.waitForText("Welcome")
        compose.waitForCall(server, "SieveScript/get")
        compose.onNodeWithContentDescription("Open navigation").performClick()
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onNodeWithText("Folders & rules").performClick()
        val shown = hasText(row) and hasClickAction() and !isSelectable()
        compose.waitForNode(shown)
        compose.onNode(shown).performScrollTo().performClick()
        compose.waitForText("Add rule")
    }

    private fun typedTextSurvives(scenario: ActivityScenario<FakeAppActivity>) {
        tap("Add rule")
        tap("Add action")
        compose.onNode(hasText("Receipts") and hasClickAction()).performClick()
        compose.waitForNode(hasText("File into") and hasText("Receipts"))
        tap("Add condition")
        compose.waitForNode(hasSetTextAction())
        compose.onNode(hasSetTextAction()).performTextInput("grace@example.org")
        scenario.recreate()
        compose.waitForNode(hasSetTextAction() and hasText("grace@example.org"))
        compose.onNodeWithContentDescription("Add").performClick()
        compose.waitForNode(hasText("grace@example.org") and hasClickAction())
        compose.onNode(hasText("File into") and hasText("Receipts")).assertExists()
    }

    @Test
    fun aDraftOnTheRulesPageSurvives() {
        ActivityScenario.launch(FakeAppActivity::class.java).use {
            openSettings("Rules")
            typedTextSurvives(it)
        }
    }

    @Test
    fun aDraftOnAFoldersPageSurvivesWhileItsFolderLoadsAgain() {
        ActivityScenario.launch(FakeAppActivity::class.java).use {
            openSettings("Receipts")
            tap("Add rule")
            compose.waitForNode(hasText("File into") and hasText("Receipts"))
            tap("Add condition")
            compose.waitForNode(hasSetTextAction())
            compose.onNode(hasSetTextAction()).performTextInput("grace@example.org")
            it.recreate()
            compose.waitForNode(hasSetTextAction() and hasText("grace@example.org"))
        }
    }

    /** Shows the app on services that outlive it, as `MainActivity` does. */
    class FakeAppActivity : ComponentActivity() {
        override fun onCreate(savedInstanceState: Bundle?) {
            super.onCreate(savedInstanceState)
            setContent { App(services = services, behaviorState = MailBehaviorState()) }
        }
    }

    private companion object {
        lateinit var services: MailServices
    }
}
