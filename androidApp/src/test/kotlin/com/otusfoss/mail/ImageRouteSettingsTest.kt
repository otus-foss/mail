package com.otusfoss.mail

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasAnySibling
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.core.designsystem.theme.colors.ThemeChoice
import com.otusfoss.mail.app.App
import com.otusfoss.mail.app.MailPlatform
import com.otusfoss.mail.app.SharedSettings
import com.otusfoss.mail.core.messages.domain.RemoteImages
import com.otusfoss.mail.core.relay.data.InMemoryRelayTokenStore
import com.otusfoss.mail.core.relay.domain.RelayHealthResult
import com.otusfoss.mail.core.relay.domain.RelayToken
import com.otusfoss.mail.core.settings.domain.ImageRoute
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Settings › Privacy & security › Load images through: the route sheet, the own relay, its help, and the offer. */
@RunWith(RobolectricTestRunner::class)
class ImageRouteSettingsTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val behavior = MailBehaviorState()
    private val settings = SharedSettings()
    private val tokens = InMemoryRelayTokenStore()
    private val checked = mutableListOf<String>()
    private val read get() = behavior.behavior.read

    private fun openRoutes(
        shown: String = "Directly",
        theme: ThemeBase = ThemeBase.Otus,
    ) {
        settings.theme.select(ThemeChoice(theme))
        val host =
            MailPlatform(
                relayTokens = tokens,
                relayHealth = { url ->
                    checked += url
                    RelayHealthResult.Reachable
                },
            )
        compose.show { App(settings, FakeFolderServer().services(host = host), behavior) }
        compose.openSettings("Privacy & security")
        compose.onNodeWithText(shown).assertIsDisplayed()
        compose.tapRow("Load images through")
    }

    private fun option(title: String) = compose.onNode(hasText(title) and isSelectable())

    /** The Done of a page of the route sheet, such as the own relay's form, beside its back arrow. */
    private fun pageDone() = compose.onNode(hasText("Done") and hasAnySibling(hasContentDescription("Back")))

    private fun help() = compose.onNodeWithContentDescription("About How relays work")

    /** The back arrow of a page of the route sheet, not the one of the settings page behind it. */
    private fun sheetBack() = compose.onNode(hasContentDescription("Back") and hasAnySibling(hasText("Done")))

    private fun assertNoOffer() = compose.onNodeWithText("Show images from", substring = true).assertDoesNotExist()

    /** Waits for what a tap left to the token store's thread. */
    private fun waitFor(done: () -> Boolean) = compose.waitUntil(timeoutMillis = 5_000) { done() }

    @Test
    fun directlyIsTheDefaultAndTheOtusRelayOffersToShowAllImages() {
        openRoutes()
        option("Directly").assertIsSelected()
        option("Otus relay").performClick()
        assertEquals(ImageRoute.OtusRelay, read.imageRoute)
        compose.onNodeWithText("Show images from people outside your contacts?").assertIsDisplayed()
        compose.onNodeWithText("Show images").performClick()
        compose.waitForIdle()
        assertEquals(RemoteImages.Always, read.remoteImages)
        option("Otus relay").assertIsSelected()
        compose.onNodeWithText("Done").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Otus relay").assertIsDisplayed()
    }

    @Test
    fun withImagesNeverTheOfferAsksAboutEveryone() {
        behavior.updateRead { it.copy(remoteImages = RemoteImages.Never) }
        openRoutes()
        option("Otus relay").performClick()
        compose.onNodeWithText("Show images from everyone?").assertIsDisplayed()
        compose.onNodeWithText("Keep hidden").performClick()
        compose.waitForIdle()
        assertEquals(RemoteImages.Never, read.remoteImages)
        assertNoOffer()
    }

    @Test
    fun helpOpensAPageOfTheSheetAndBackReturns() {
        openRoutes()
        val start = help().fetchSemanticsNode().boundsInRoot
        help().performClick()
        compose.onNodeWithText("We recommend the Otus relay.", substring = true).assertIsDisplayed()
        val back = sheetBack()
        // The sheet grows for the page, so only the column can be compared, not the height on screen.
        val arrow = back.fetchSemanticsNode().boundsInRoot
        assertEquals("Back takes the help button's place", start.center.x, arrow.center.x, 0f)
        back.performClick()
        compose.waitForIdle()
        option("Directly").assertIsSelected()
        help().performClick()
        pageDone().performClick()
        compose.waitForIdle()
        option("Directly").assertIsSelected()
    }

    @Test
    fun theSheetsInTheOtusTheme() = shootSheets(ThemeBase.Otus)

    @Test
    fun theSheetsInTheLightTheme() = shootSheets(ThemeBase.Light)

    @Test
    @Config(qualifiers = "w800dp-h360dp-land-mdpi")
    fun theSheetsInLandscape() = shootSheets(ThemeBase.Otus, "_landscape")

    @Test
    @Config(qualifiers = "w800dp-h360dp-land-mdpi")
    fun inLandscapeTheHelpScrollsToItsEnd() {
        openRoutes()
        help().clickWithoutTouch()
        val last = hasText("If you'd rather run your own relay", substring = true)
        compose.onNode(hasScrollAction() and hasAnyDescendant(last)).performSemanticsAction(SemanticsActions.ScrollBy) {
            it(0f, 1_000f)
        }
        compose.screenshot("settings/privacy_route_help_end_otus_landscape")
    }

    /** The route sheet, its help page, and the offer. */
    private fun shootSheets(
        theme: ThemeBase,
        size: String = "",
    ) {
        val suffix = "${theme.name.lowercase()}$size"
        openRoutes(theme = theme)
        compose.screenshot("settings/privacy_route_sheet_$suffix")
        help().clickWithoutTouch()
        compose.screenshot("settings/privacy_route_help_$suffix")
        sheetBack().clickWithoutTouch()
        compose.waitForIdle()
        option("Otus relay").clickWithoutTouch()
        compose.screenshot("settings/privacy_route_offer_$suffix")
    }

    @Test
    fun myOwnRelaySavesItsAddressAndTokenOnDone() {
        openRoutes()
        option("My own relay (Selfhosted)").performClick()
        assertEquals("Nothing is saved before Done", ImageRoute.Direct, read.imageRoute)
        pageDone().assertIsNotEnabled()
        compose.onNodeWithText("Test connection").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Relay address").performTextInput("http://relay.example.org")
        compose.onNodeWithText("Use a host name", substring = true).assertIsDisplayed()
        pageDone().assertIsNotEnabled()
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
        pageDone().assertIsEnabled().performClick()
        waitFor { read.imageRoute == ImageRoute.OwnRelay(RELAY) }
        assertEquals(RelayToken("s3cret-token", RELAY), tokens.read(RELAY))
        compose.onNodeWithText("Keep hidden").performClick()
        compose.waitForIdle()
        assertEquals(RemoteImages.Known, read.remoteImages)
        option("My own relay (Selfhosted)").assertIsSelected()
        compose.onNodeWithText("Done").performClick()
        compose.waitForIdle()
        // The row names the relay by its host.
        compose.onNodeWithText("relay.example.org").assertIsDisplayed()
    }

    @Test
    fun aSavedTokenIsNeverShownAndRemoveForgetsIt() {
        behavior.updateRead { it.copy(imageRoute = ImageRoute.OwnRelay(RELAY)) }
        tokens.write(RelayToken("s3cret-token", RELAY))
        openRoutes(shown = "relay.example.org")
        option("My own relay (Selfhosted)").performClick()
        compose.waitUntil(
            5_000,
        ) { compose.onAllNodes(hasText("Saved. Type to replace.")).fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodes(hasText("s3cret", substring = true)).assertCountEquals(0)
        compose.screenshot("settings/privacy_own_relay_saved_token")
        compose.onNodeWithText("Remove saved token").performClick()
        compose.onNodeWithText("Done removes the saved token.").assertIsDisplayed()
        assertEquals("Nothing is forgotten before Done", RelayToken("s3cret-token", RELAY), tokens.read(RELAY))
        pageDone().performClick()
        waitFor { tokens.read(RELAY) == null }
        assertEquals(ImageRoute.OwnRelay(RELAY), read.imageRoute)
        // Editing a relay already in use offers nothing.
        assertNoOffer()
    }

    @Test
    fun aTokenTheDeviceRefusesBringsTheFormBackWithItsAddress() {
        tokens.refuses = true
        openRoutes()
        option("My own relay (Selfhosted)").performClick()
        compose.onNodeWithContentDescription("Relay address").performTextInput("relay.example.org")
        compose.onNodeWithContentDescription("Access token").performTextInput("s3cret-token")
        pageDone().performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasText("could not store", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("relay.example.org").assertIsDisplayed()
        assertEquals(ImageRoute.Direct, read.imageRoute)
        pageDone().assertIsEnabled()
    }

    @Test
    fun goingBackToDirectlyForgetsTheTokenAndOffersNothing() {
        behavior.updateRead { it.copy(imageRoute = ImageRoute.OwnRelay(RELAY)) }
        tokens.write(RelayToken("s3cret-token", RELAY))
        openRoutes(shown = "relay.example.org")
        option("My own relay (Selfhosted)").assertIsSelected()
        option("Directly").performClick()
        assertEquals(ImageRoute.Direct, read.imageRoute)
        waitFor { tokens.read(RELAY) == null }
        assertNoOffer()
    }
}

private const val RELAY = "https://relay.example.org"
