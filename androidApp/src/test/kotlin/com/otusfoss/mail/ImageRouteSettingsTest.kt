package com.otusfoss.mail

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.otusfoss.mail.app.App
import com.otusfoss.mail.app.MailPlatform
import com.otusfoss.mail.core.messages.domain.RemoteImages
import com.otusfoss.mail.core.relay.data.InMemoryRelayTokenStore
import com.otusfoss.mail.core.relay.domain.RelayHealthResult
import com.otusfoss.mail.core.relay.domain.RelayToken
import com.otusfoss.mail.core.settings.domain.ImageRoute
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Settings › Privacy & security › Load images through: the route sheet, the own relay, and the Always offer. */
@RunWith(RobolectricTestRunner::class)
class ImageRouteSettingsTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val behavior = MailBehaviorState()
    private val tokens = InMemoryRelayTokenStore()
    private val checked = mutableListOf<String>()
    private val read get() = behavior.behavior.read

    private fun openRoutes(shown: String = "Directly") {
        val host =
            MailPlatform(
                relayTokens = tokens,
                relayHealth = { url ->
                    checked += url
                    RelayHealthResult.Reachable
                },
            )
        compose.show { App(services = FakeFolderServer().services(host = host), behaviorState = behavior) }
        compose.openSettings("Privacy & security")
        compose.onNodeWithText(shown).assertIsDisplayed()
        compose.tapRow("Load images through")
    }

    private fun option(title: String) = compose.onNode(hasText(title) and isSelectable())

    /** The Done of the own relay's sheet, which lies over the route sheet's. */
    private fun ownDone() = compose.onNode(hasContentDescription("Done") and hasAnyAncestor(pane("My own relay")))

    private fun pane(title: String) = SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, title)

    /** Waits for what a tap left to the token store's thread. */
    private fun waitFor(done: () -> Boolean) = compose.waitUntil(timeoutMillis = 5_000) { done() }

    @Test
    fun directlyIsTheDefaultAndTheOtusRelayOffersAlways() {
        openRoutes()
        option("Directly").assertIsSelected()
        compose.screenshot("settings/privacy_route_sheet")
        option("Otus relay").performClick()
        assertEquals(ImageRoute.OtusRelay, read.imageRoute)
        compose.onNodeWithText("Load images for every sender?").assertIsDisplayed()
        compose.screenshot("settings/privacy_route_always")
        compose.onNodeWithText("Switch to Always").performClick()
        compose.waitForIdle()
        assertEquals(RemoteImages.Always, read.remoteImages)
        option("Otus relay").assertIsSelected()
        compose.onNodeWithContentDescription("Done").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Otus relay").assertIsDisplayed()
    }

    @Test
    fun myOwnRelaySavesItsAddressAndTokenOnDone() {
        openRoutes()
        option("My own relay").performClick()
        assertEquals("Nothing is saved before Done", ImageRoute.Direct, read.imageRoute)
        ownDone().assertIsNotEnabled()
        compose.onNodeWithText("Test connection").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Relay address").performTextInput("http://relay.example.org")
        compose.onNodeWithText("Use a host name", substring = true).assertIsDisplayed()
        ownDone().assertIsNotEnabled()
        compose.onNodeWithContentDescription("Relay address").performTextReplacement("relay.example.org")
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Access token").performTextInput("s3cret-token")
        // The token is masked like a password, with the field's Show button to check it.
        compose
            .onNodeWithContentDescription("Access token")
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Password))
        compose.onNodeWithText("Test connection").assertIsEnabled().performClick()
        compose.onNodeWithText("A relay answered at this address.").assertIsDisplayed()
        assertEquals(listOf(RELAY), checked)
        compose.screenshot("settings/privacy_own_relay_sheet")
        ownDone().assertIsEnabled().performClick()
        waitFor { read.imageRoute == ImageRoute.OwnRelay(RELAY) }
        assertEquals(RelayToken("s3cret-token", RELAY), tokens.read(RELAY))
        compose.onNodeWithText("Not now").performClick()
        compose.waitForIdle()
        assertEquals(RemoteImages.Known, read.remoteImages)
        option("My own relay").assertIsSelected()
        compose.onNodeWithContentDescription("Done").performClick()
        compose.waitForIdle()
        // The row names the relay by its host.
        compose.onNodeWithText("relay.example.org").assertIsDisplayed()
    }

    @Test
    fun aSavedTokenIsNeverShownAndRemoveForgetsIt() {
        behavior.updateRead { it.copy(imageRoute = ImageRoute.OwnRelay(RELAY)) }
        tokens.write(RelayToken("s3cret-token", RELAY))
        openRoutes(shown = "relay.example.org")
        option("My own relay").performClick()
        compose.waitUntil(
            5_000,
        ) { compose.onAllNodes(hasText("Saved. Type to replace.")).fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodes(hasText("s3cret", substring = true)).assertCountEquals(0)
        compose.screenshot("settings/privacy_own_relay_saved_token")
        compose.onNodeWithText("Remove saved token").performClick()
        compose.onNodeWithText("Done removes the saved token.").assertIsDisplayed()
        assertEquals("Nothing is forgotten before Done", RelayToken("s3cret-token", RELAY), tokens.read(RELAY))
        ownDone().performClick()
        waitFor { tokens.read(RELAY) == null }
        assertEquals(ImageRoute.OwnRelay(RELAY), read.imageRoute)
        // Editing a relay already in use offers nothing.
        compose.onNodeWithText("Load images for every sender?").assertDoesNotExist()
    }

    @Test
    fun aTokenTheDeviceRefusesBringsTheFormBackWithItsAddress() {
        tokens.refuses = true
        openRoutes()
        option("My own relay").performClick()
        compose.onNodeWithContentDescription("Relay address").performTextInput("relay.example.org")
        compose.onNodeWithContentDescription("Access token").performTextInput("s3cret-token")
        ownDone().performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasText("could not store", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("relay.example.org").assertIsDisplayed()
        assertEquals(ImageRoute.Direct, read.imageRoute)
        ownDone().assertIsEnabled()
    }

    @Test
    fun goingBackToDirectlyForgetsTheTokenAndOffersNothing() {
        behavior.updateRead { it.copy(imageRoute = ImageRoute.OwnRelay(RELAY)) }
        tokens.write(RelayToken("s3cret-token", RELAY))
        openRoutes(shown = "relay.example.org")
        option("My own relay").assertIsSelected()
        option("Directly").performClick()
        assertEquals(ImageRoute.Direct, read.imageRoute)
        waitFor { tokens.read(RELAY) == null }
        compose.onNodeWithText("Load images for every sender?").assertDoesNotExist()
    }
}

private const val RELAY = "https://relay.example.org"
