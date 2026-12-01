package com.otusfoss.mail.feature.mailsettings.presentation

import com.otusfoss.mail.core.messages.domain.RemoteImages
import com.otusfoss.mail.core.relay.data.InMemoryRelayTokenStore
import com.otusfoss.mail.core.relay.domain.RelayToken
import com.otusfoss.mail.core.settings.domain.ImageRoute
import com.otusfoss.mail.core.settings.domain.ReadBehavior
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Choosing a route, and the offer of Load images › Always that follows a relay. */
@OptIn(ExperimentalCoroutinesApi::class)
class ImageRouteStateTest {
    private val tokens = InMemoryRelayTokenStore()
    private val own = ImageRoute.OwnRelay(RELAY)

    @Test
    fun theOtusRelayAppliesAtOnceAndOffersAlways() =
        runTest {
            val scene = routeScene(tokens)
            scene.state.choose(ImageRouteChoice.OtusRelay)
            assertEquals(ImageRoute.OtusRelay, scene.route)
            assertEquals(
                ImageRoute.OtusRelay,
                scene.saved
                    .last()
                    .read.imageRoute,
            )
            assertTrue(scene.state.suggestsAlways)
            assertNull(scene.state.form)
            scene.state.answerAlways(accepted = true)
            assertEquals(RemoteImages.Always, scene.behavior.behavior.read.remoteImages)
            assertFalse(scene.state.suggestsAlways)
        }

    @Test
    fun decliningTheOfferKeepsTheImagesRule() =
        runTest {
            val scene = routeScene(tokens, ReadBehavior(remoteImages = RemoteImages.Never))
            scene.state.choose(ImageRouteChoice.OtusRelay)
            scene.state.answerAlways(accepted = false)
            assertFalse(scene.state.suggestsAlways)
            assertEquals(RemoteImages.Never, scene.behavior.behavior.read.remoteImages)
            assertEquals(ImageRoute.OtusRelay, scene.route)
        }

    @Test
    fun theOfferFollowsOnlyAMoveFromDirectToARelay() =
        runTest {
            fun offered(
                from: ReadBehavior,
                pick: ImageRouteChoice,
            ) = routeScene(tokens, from).state.also { it.choose(pick) }.suggestsAlways
            assertTrue(offered(ReadBehavior(), ImageRouteChoice.OtusRelay))
            assertFalse(offered(ReadBehavior(remoteImages = RemoteImages.Always), ImageRouteChoice.OtusRelay))
            assertFalse(offered(ReadBehavior(imageRoute = ImageRoute.OtusRelay), ImageRouteChoice.OtusRelay))
            assertFalse(offered(ReadBehavior(imageRoute = ImageRoute.OtusRelay), ImageRouteChoice.Direct))
            // Switching between relays changes nothing about the rule's risk.
            assertFalse(offered(ReadBehavior(imageRoute = own), ImageRouteChoice.OtusRelay))
            val fromOtus = routeScene(tokens, ReadBehavior(imageRoute = ImageRoute.OtusRelay))
            fromOtus.saveRelay("relay.example.org")
            assertEquals(own, fromOtus.route)
            assertFalse(fromOtus.state.suggestsAlways)
            val fromDirect = routeScene(tokens)
            fromDirect.saveRelay("relay.example.org")
            assertTrue(fromDirect.state.suggestsAlways)
        }

    @Test
    fun leavingTheOwnRelayForgetsItsToken() =
        runTest {
            listOf(ImageRouteChoice.Direct, ImageRouteChoice.OtusRelay).forEach { choice ->
                tokens.write(RelayToken("s3cret-token", RELAY))
                val scene = routeScene(tokens, ReadBehavior(imageRoute = own))
                runCurrent()
                assertTrue(scene.state.hasToken)
                scene.state.choose(choice)
                runCurrent()
                assertNull(tokens.read(RELAY), choice.name)
                assertFalse(scene.state.hasToken)
            }
        }

    @Test
    fun aTokenNoRouteUsesIsForgottenAtTheStart() =
        runTest {
            // The process ended between saving another route and forgetting the own relay's token.
            tokens.write(RelayToken("s3cret-token", RELAY))
            val scene = routeScene(tokens, ReadBehavior(imageRoute = ImageRoute.OtusRelay))
            runCurrent()
            assertNull(tokens.read(RELAY))
            assertFalse(scene.state.hasToken)
        }

    @Test
    fun dismissingClosesTheFormAndTheOffer() =
        runTest {
            val scene = routeScene(tokens)
            scene.state.choose(ImageRouteChoice.OtusRelay)
            scene.state.choose(ImageRouteChoice.OwnRelay)
            scene.state.dismiss()
            assertNull(scene.state.form)
            assertFalse(scene.state.suggestsAlways)
        }

    @Test
    fun aRecreatedScreenGetsItsSheetsBackWithoutTheToken() =
        runTest {
            val before = routeScene(tokens)
            before.state.choose(ImageRouteChoice.OtusRelay)
            before.state.choose(ImageRouteChoice.OwnRelay)
            before.state.form?.editAddress("relay.example")
            before.state.form?.editToken("s3cret-token")
            val draft = before.state.draft
            assertEquals(RouteDraft(formOpen = true, address = "relay.example", offersAlways = true), draft)
            assertFalse("s3cret" in draft.toString())
            val after = routeScene(tokens, ReadBehavior(imageRoute = ImageRoute.OtusRelay))
            after.state.restore(draft)
            assertEquals("relay.example", after.state.form?.address)
            assertEquals("", after.state.form?.token)
            assertTrue(after.state.suggestsAlways)
            // Nothing open means nothing restored.
            val plain = routeScene(tokens)
            plain.state.restore(RouteDraft())
            assertNull(plain.state.form)
            assertFalse(plain.state.suggestsAlways)
        }
}
