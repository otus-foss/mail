package com.otusfoss.mail.feature.mailsettings.presentation

import com.otusfoss.mail.core.messages.domain.RemoteImages
import com.otusfoss.mail.core.relay.data.InMemoryRelayTokenStore
import com.otusfoss.mail.core.relay.domain.RelayHealthResult
import com.otusfoss.mail.core.relay.domain.RelayToken
import com.otusfoss.mail.core.settings.domain.ImageRoute
import com.otusfoss.mail.core.settings.domain.MailBehavior
import com.otusfoss.mail.core.settings.domain.MailBehaviorStore
import com.otusfoss.mail.core.settings.domain.ReadBehavior
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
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

@OptIn(ExperimentalCoroutinesApi::class)
class ImageRouteStateTest {
    private val saved = mutableListOf<MailBehavior>()
    private val tokens = InMemoryRelayTokenStore()
    private val checked = mutableListOf<String>()
    private var answer = CompletableDeferred(RelayHealthResult.Reachable)

    private fun TestScope.state(read: ReadBehavior = ReadBehavior()): Pair<ImageRouteState, MailBehaviorState> {
        val store =
            object : MailBehaviorStore {
                override fun read() = MailBehavior(read = read)

                override fun write(behavior: MailBehavior) {
                    saved += behavior
                }
            }
        val behavior = MailBehaviorState(store)
        val health = { url: String ->
            checked += url
            answer
        }
        return ImageRouteState(behavior, tokens, { health(it).await() }, backgroundScope) to behavior
    }

    private val MailBehaviorState.route get() = behavior.read.imageRoute

    @Test
    fun theOtusRelayAppliesAtOnceAndOffersAlways() =
        runTest {
            val (state, behavior) = state()
            state.choose(ImageRouteChoice.OtusRelay)
            assertEquals(ImageRoute.OtusRelay, behavior.route)
            assertEquals(ImageRoute.OtusRelay, saved.last().read.imageRoute)
            assertTrue(state.suggestsAlways)
            assertNull(state.form)
            state.acceptAlways()
            assertEquals(RemoteImages.Always, behavior.behavior.read.remoteImages)
            assertFalse(state.suggestsAlways)
        }

    @Test
    fun decliningTheOfferKeepsTheImagesRule() =
        runTest {
            val (state, behavior) = state(ReadBehavior(remoteImages = RemoteImages.Never))
            state.choose(ImageRouteChoice.OtusRelay)
            state.declineAlways()
            assertFalse(state.suggestsAlways)
            assertEquals(RemoteImages.Never, behavior.behavior.read.remoteImages)
            assertEquals(ImageRoute.OtusRelay, behavior.route)
        }

    @Test
    fun nothingIsOfferedWhenImagesAlreadyLoadAlwaysOrTheRouteDoesNotChange() =
        runTest {
            val (always, _) = state(ReadBehavior(remoteImages = RemoteImages.Always))
            always.choose(ImageRouteChoice.OtusRelay)
            assertFalse(always.suggestsAlways)
            val (same, _) = state(ReadBehavior(imageRoute = ImageRoute.OtusRelay))
            same.choose(ImageRouteChoice.OtusRelay)
            assertFalse(same.suggestsAlways)
            val (direct, _) = state(ReadBehavior(imageRoute = ImageRoute.OtusRelay))
            direct.choose(ImageRouteChoice.Direct)
            assertFalse(direct.suggestsAlways)
        }

    @Test
    fun anOwnRelayIsSavedOnlyOnDoneWithAUsableAddress() =
        runTest {
            val (state, behavior) = state()
            state.choose(ImageRouteChoice.OwnRelay)
            val form = checkNotNull(state.form)
            assertEquals(ImageRoute.Direct, behavior.route)
            assertFalse(form.canSave)
            listOf("http://relay.example.org", "https://relay.example.org/path", "relay example").forEach {
                state.editAddress(it)
                assertFalse(form.canSave, it)
                state.saveForm()
                assertEquals(ImageRoute.Direct, behavior.route)
            }
            state.editAddress(" Relay.Example.org:8443/ ")
            state.editToken("  s3cret-token ")
            assertTrue(form.canSave)
            state.saveForm()
            assertEquals(ImageRoute.OwnRelay("https://relay.example.org:8443"), behavior.route)
            assertEquals("s3cret-token", tokens.read("https://relay.example.org:8443")?.value)
            assertNull(state.form)
            assertTrue(state.suggestsAlways)
            // The token goes to its store only, never into the saved settings.
            assertFalse(saved.any { "s3cret" in it.toString() })
        }

    @Test
    fun closingTheFormDiscardsWhatWasTyped() =
        runTest {
            val (state, behavior) = state()
            state.choose(ImageRouteChoice.OwnRelay)
            state.editAddress("relay.example.org")
            state.editToken("s3cret-token")
            state.closeForm()
            assertNull(state.form)
            assertEquals(ImageRoute.Direct, behavior.route)
            assertNull(tokens.read(RELAY))
            assertTrue(saved.isEmpty())
        }

    @Test
    fun theSavedRelayAndTokenFillTheFormAndABlankTokenForgetsIt() =
        runTest {
            tokens.write(RelayToken("s3cret-token", RELAY))
            val (state, behavior) = state(ReadBehavior(imageRoute = ImageRoute.OwnRelay("https://relay.example.org")))
            state.choose(ImageRouteChoice.OwnRelay)
            val form = checkNotNull(state.form)
            assertEquals("https://relay.example.org", form.address)
            assertEquals("s3cret-token", form.token)
            state.editAddress("https://other.example.net")
            state.editToken(" ")
            state.saveForm()
            assertEquals(ImageRoute.OwnRelay("https://other.example.net"), behavior.route)
            assertNull(tokens.read(RELAY))
            // Changing the relay's address is not picking a relay anew.
            assertFalse(state.suggestsAlways)
        }

    @Test
    fun leavingTheOwnRelayForgetsItsToken() =
        runTest {
            listOf(ImageRouteChoice.Direct, ImageRouteChoice.OtusRelay).forEach { choice ->
                tokens.write(RelayToken("s3cret-token", RELAY))
                val (state, _) = state(ReadBehavior(imageRoute = ImageRoute.OwnRelay("https://relay.example.org")))
                state.choose(choice)
                assertNull(tokens.read(RELAY), choice.name)
            }
        }

    @Test
    fun aTokenTheDeviceRefusesLeavesTheRouteAsItWas() =
        runTest {
            tokens.refuses = true
            val (state, behavior) = state()
            state.choose(ImageRouteChoice.OwnRelay)
            state.editAddress("relay.example.org")
            state.editToken("s3cret-token")
            state.saveForm()
            assertEquals(ImageRoute.Direct, behavior.route)
            assertTrue(state.tokenRefused)
            assertFalse(state.suggestsAlways)
            assertNull(state.form)
            state.choose(ImageRouteChoice.OwnRelay)
            assertFalse(state.tokenRefused)
        }

    @Test
    fun testConnectionAsksTheTypedOriginAndShowsTheAnswer() =
        runTest {
            answer = CompletableDeferred()
            val (state, _) = state()
            state.choose(ImageRouteChoice.OwnRelay)
            val form = checkNotNull(state.form)
            state.testConnection()
            assertFalse(form.checking)
            state.editAddress("relay.example.org/")
            state.editToken("s3cret-token")
            state.testConnection()
            runCurrent()
            assertTrue(form.checking)
            assertEquals(listOf("https://relay.example.org"), checked)
            answer.complete(RelayHealthResult.Reachable)
            runCurrent()
            assertFalse(form.checking)
            assertEquals(RelayHealthResult.Reachable, form.result)
        }

    @Test
    fun anAnswerForAnAddressTypedOverIsDropped() =
        runTest {
            answer = CompletableDeferred()
            val (state, _) = state()
            state.choose(ImageRouteChoice.OwnRelay)
            val form = checkNotNull(state.form)
            state.editAddress("relay.example.org")
            state.testConnection()
            runCurrent()
            state.editAddress("relay.example.net")
            assertFalse(form.checking)
            answer.complete(RelayHealthResult.NotARelay)
            runCurrent()
            assertNull(form.result)
        }
}

private const val RELAY = "https://relay.example.org"
