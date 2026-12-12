package com.otusfoss.mail.feature.mailsettings.presentation

import com.otusfoss.mail.core.relay.data.InMemoryRelayTokenStore
import com.otusfoss.mail.core.relay.domain.RelayHealth
import com.otusfoss.mail.core.relay.domain.RelayHealthResult
import com.otusfoss.mail.core.relay.domain.RelayToken
import com.otusfoss.mail.core.settings.domain.ImageRoute
import com.otusfoss.mail.core.settings.domain.ReadBehavior
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The own relay's form: its address, its token, Done, and Test connection. */
@OptIn(ExperimentalCoroutinesApi::class)
class OwnRelayFormTest {
    private val tokens = InMemoryRelayTokenStore()
    private val own = ReadBehavior(imageRoute = ImageRoute.OwnRelay(RELAY))
    private val checked = mutableListOf<String>()
    private var answer = CompletableDeferred<RelayHealthResult>()
    private val health =
        RelayHealth { url ->
            checked += url
            answer.await()
        }

    /** A scene on the saved relay, with its token, once the state has looked the token up. */
    private fun TestScope.savedRelay(): RouteScene {
        tokens.write(RelayToken("s3cret-token", RELAY))
        return routeScene(tokens, own).also { runCurrent() }
    }

    @Test
    fun anOwnRelayIsSavedOnlyOnDoneWithAUsableAddress() =
        runTest {
            val scene = routeScene(tokens)
            listOf("", "http://relay.example.org", "https://relay.example.org/path", "relay example").forEach {
                scene.saveRelay(it, "s3cret-token")
                assertFalse(checkNotNull(scene.state.form).canSave, it)
                assertEquals(ImageRoute.Direct, scene.route)
                assertNull(tokens.read(RELAY))
            }
            scene.saveRelay(" Relay.Example.org:8443/ ", "  s3cret-token ")
            assertEquals(ImageRoute.OwnRelay("$RELAY:8443"), scene.route)
            assertEquals(RelayToken("s3cret-token", "$RELAY:8443"), tokens.read("$RELAY:8443"))
            assertNull(scene.state.form)
            assertTrue(scene.state.hasToken)
            // The token goes to its store only, never into the saved settings.
            assertFalse(scene.saved.any { "s3cret" in it.toString() })
        }

    @Test
    fun closingTheFormDiscardsWhatWasTyped() =
        runTest {
            val scene = routeScene(tokens)
            scene.state.choose(ImageRouteChoice.OwnRelay)
            scene.state.form?.editAddress("relay.example.org")
            scene.state.form?.editToken("s3cret-token")
            scene.state.closeForm()
            runCurrent()
            assertNull(scene.state.form)
            assertEquals(ImageRoute.Direct, scene.route)
            assertNull(tokens.read(RELAY))
            assertTrue(scene.saved.isEmpty())
        }

    @Test
    fun theSavedTokenIsNeverPutIntoTheForm() =
        runTest {
            val scene = savedRelay()
            scene.state.choose(ImageRouteChoice.OwnRelay)
            val form = checkNotNull(scene.state.form)
            assertEquals(RELAY, form.address)
            assertEquals("", form.token)
            assertTrue(scene.state.hasToken)
            assertTrue(form.keepsSavedToken)
        }

    @Test
    fun anUntouchedTokenFieldKeepsTheSavedToken() =
        runTest {
            val scene = savedRelay()
            scene.saveRelay("relay.example.org/")
            assertEquals(RelayToken("s3cret-token", RELAY), tokens.read(RELAY))
            assertTrue(scene.state.hasToken)
        }

    @Test
    fun typingReplacesAndRemoveForgetsTheSavedToken() =
        runTest {
            val scene = savedRelay()
            scene.saveRelay(RELAY, "next-token")
            assertEquals("next-token", tokens.read(RELAY)?.value)
            scene.state.choose(ImageRouteChoice.OwnRelay)
            scene.state.form?.removeToken()
            assertFalse(checkNotNull(scene.state.form).keepsSavedToken)
            assertEquals("next-token", tokens.read(RELAY)?.value, "Nothing is forgotten before Done")
            scene.state.saveForm()
            runCurrent()
            assertNull(tokens.read(RELAY))
            assertFalse(scene.state.hasToken)
            assertEquals(ImageRoute.OwnRelay(RELAY), scene.route)
        }

    @Test
    fun anotherRelayNeverGetsTheFirstOnesToken() =
        runTest {
            listOf("https://other.example.net", "$RELAY:8443").forEach { other ->
                val scene = savedRelay()
                scene.state.choose(ImageRouteChoice.OwnRelay)
                scene.state.form?.editAddress(other)
                assertFalse(checkNotNull(scene.state.form).keepsSavedToken)
                scene.state.saveForm()
                runCurrent()
                assertEquals(ImageRoute.OwnRelay(other), scene.route)
                assertNull(tokens.read(RELAY))
                assertNull(tokens.read(other))
                assertFalse(scene.state.hasToken)
            }
        }

    @Test
    fun aDeviceThatRefusesTheTokenLeavesTheRouteAndKeepsTheAddress() =
        runTest {
            tokens.refuses = true
            val scene = routeScene(tokens)
            scene.saveRelay("relay.example.org", "s3cret-token")
            val form = checkNotNull(scene.state.form)
            assertEquals(ImageRoute.Direct, scene.route)
            assertTrue(form.tokenRefused)
            assertEquals(1, form.failedSaves)
            assertEquals("relay.example.org", form.address)
            assertFalse(scene.state.suggestsAlways)
            assertFalse(scene.state.saving)
            form.editToken("s3cret-token-2")
            assertFalse(form.tokenRefused)
            // A form opened anew starts without the failure.
            scene.state.dismiss()
            scene.state.choose(ImageRouteChoice.OwnRelay)
            assertFalse(checkNotNull(scene.state.form).tokenRefused)
        }

    @Test
    fun aRelayIsNotSavedWhenItsOldTokenCannotBeForgotten() =
        runTest {
            val scene = savedRelay()
            tokens.refuses = true
            scene.saveRelay("https://other.example.net")
            assertEquals(ImageRoute.OwnRelay(RELAY), scene.route)
            assertTrue(checkNotNull(scene.state.form).tokenRefused)
        }

    @Test
    fun aSecondTapOnDoneWaitsForTheFirst() =
        runTest {
            val scene = routeScene(tokens)
            scene.state.choose(ImageRouteChoice.OwnRelay)
            scene.state.form?.editAddress("relay.example.org")
            scene.state.saveForm()
            assertTrue(scene.state.saving)
            scene.state.saveForm()
            runCurrent()
            assertFalse(scene.state.saving)
            assertEquals(1, scene.saved.size)
        }

    @Test
    fun testConnectionAsksTheTypedOriginAndShowsTheAnswer() =
        runTest {
            val scene = routeScene(tokens, health = health)
            scene.state.choose(ImageRouteChoice.OwnRelay)
            val form = checkNotNull(scene.state.form)
            scene.state.testConnection()
            assertFalse(form.checking)
            form.editAddress("relay.example.org/")
            scene.state.testConnection()
            scene.state.testConnection()
            runCurrent()
            assertTrue(form.checking)
            assertEquals(listOf(RELAY), checked)
            answer.complete(RelayHealthResult.Reachable)
            runCurrent()
            assertFalse(form.checking)
            assertEquals(RelayHealthResult.Reachable, form.result)
        }

    @Test
    fun anAnswerForAnAddressTypedOverIsDropped() =
        runTest {
            val scene = routeScene(tokens, health = health)
            scene.state.choose(ImageRouteChoice.OwnRelay)
            val form = checkNotNull(scene.state.form)
            form.editAddress("relay.example.org")
            scene.state.testConnection()
            runCurrent()
            form.editAddress("relay.example.net")
            assertFalse(form.checking)
            // A second test of the new address is the one whose answer counts.
            val first = answer
            answer = CompletableDeferred()
            scene.state.testConnection()
            runCurrent()
            first.complete(RelayHealthResult.NotARelay)
            runCurrent()
            assertTrue(form.checking)
            assertNull(form.result)
            answer.complete(RelayHealthResult.Reachable)
            runCurrent()
            assertEquals(RelayHealthResult.Reachable, form.result)
        }

    @Test
    fun aHealthCheckThatThrowsEndsTheTestAsUnreachable() =
        runTest {
            val scene = routeScene(tokens, health = { error("tls") })
            scene.state.choose(ImageRouteChoice.OwnRelay)
            val form = checkNotNull(scene.state.form)
            form.editAddress("relay.example.org")
            scene.state.testConnection()
            runCurrent()
            assertFalse(form.checking)
            assertEquals(RelayHealthResult.Unreachable, form.result)
        }

    @Test
    fun anAnswerAfterTheFormClosedReachesNoOtherForm() =
        runTest {
            val scene = routeScene(tokens, health = health)
            scene.state.choose(ImageRouteChoice.OwnRelay)
            scene.state.form?.editAddress("relay.example.org")
            scene.state.testConnection()
            runCurrent()
            scene.state.closeForm()
            scene.state.choose(ImageRouteChoice.OwnRelay)
            val reopened = checkNotNull(scene.state.form)
            reopened.editAddress("relay.example.org")
            answer.complete(RelayHealthResult.Reachable)
            runCurrent()
            assertNull(reopened.result)
            assertFalse(reopened.checking)
        }
}
