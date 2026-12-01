package com.otusfoss.mail

import androidx.compose.material.ProvideTextStyle
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.core.designsystem.theme.typography.panelTextStyle
import com.otusfoss.mail.core.messages.domain.RemoteImages
import com.otusfoss.mail.core.remoteimages.domain.CachedImage
import com.otusfoss.mail.core.remoteimages.domain.ImageState
import com.otusfoss.mail.core.remoteimages.domain.ImageType
import com.otusfoss.mail.core.remoteimages.domain.MessageImages
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.core.remoteimages.domain.RemoteImageCache
import com.otusfoss.mail.core.settings.domain.ImageRoute
import com.otusfoss.mail.feature.read.domain.KnownPeople
import com.otusfoss.mail.feature.read.presentation.ReadPrivacy
import com.otusfoss.mail.feature.read.presentation.ReadRelay
import com.otusfoss.mail.feature.read.presentation.screens.MessageScreen
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The Read view on the relay image route: an opened message shows its images from the device and
 * never asks for a download, and only the user's load, after its warning, reaches the relay.
 */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [CountingWebView::class])
class ReadRelayImagesTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val fixtures = ReadViewFixtures
    private val images = RecordingImages()

    @Before
    fun reset() = CountingWebView.loads.clear()

    private fun open(
        setting: RemoteImages,
        route: ImageRoute,
    ) {
        val context =
            fixtures.read(listOf(fixtures.digest), launch = { task -> runBlocking { task() } }) {
                privacy =
                    ReadPrivacy(
                        { setting },
                        allowed = { emptyList() },
                        known = KnownPeople { emptySet() },
                        allowSender = {},
                        route = { route },
                        relay = ReadRelay(images, PngCache),
                    )
            }
        compose.show {
            OtusTheme {
                ProvideTextStyle(panelTextStyle()) {
                    MessageScreen(fixtures.digest, fixtures.actions(), null, context, emptySet(), onClose = {})
                }
            }
        }
        compose.waitFor { CountingWebView.loads.isNotEmpty() }
        repeat(SETTLE_ROUNDS) {
            compose.mainClock.advanceTimeBy(ROUND_MILLIS)
            compose.waitForIdle()
            Thread.sleep(ROUND_SLEEP_MILLIS)
        }
        compose.waitForIdle()
    }

    private val digestLoads get() = CountingWebView.loads.filter { "Your weekly digest" in it }

    @Test
    fun anOpenedMessageShowsItsImagesFromTheDeviceWithoutLoading() {
        open(RemoteImages.Always, ImageRoute.OtusRelay)
        val page = digestLoads.single()
        assertTrue("The chart loads from the device", Regex("otus-image://[0-9a-f]+/0").containsMatchIn(page))
        assertFalse("The page never names the image host", CHART in page)
        assertEquals(listOf("s"), images.observed.map { it.emailId }.distinct())
        assertEquals("Opening never loads", emptyList<Any>(), images.loads)
    }

    @Test
    fun theDirectRouteLoadsFromTheSenderAsBefore() {
        open(RemoteImages.Always, ImageRoute.Direct)
        val page = digestLoads.single()
        assertTrue(CHART in page)
        assertFalse("otus-image:" in page)
        assertEquals(emptyList<Any>(), images.observed)
    }

    @Test
    fun showingABlockedMessageLoadsThroughTheRelayAfterTheWarning() {
        open(RemoteImages.Never, ImageRoute.OtusRelay)
        assertFalse("A blocked message keeps its placeholder", digestLoads.any { CHART in it })
        compose.onNodeWithText("Show").performClick()
        compose.waitForNode(hasText("Load through relay?"))
        assertEquals("Nothing loads before the warning is confirmed", emptyList<Any>(), images.loads)
        compose.onNodeWithText("Load through relay").performClick()
        compose.waitFor { images.loads.isNotEmpty() }
        assertEquals(listOf(CHART), images.loads.single().second)
        assertFalse("The web view never fetches", CountingWebView.loads.any { CHART in it })
    }

    /** Message images whose chart is cached, recording what is observed and loaded. */
    private class RecordingImages : MessageImages {
        val observed = mutableListOf<MessageKey>()
        val loads = mutableListOf<Pair<MessageKey, List<String>>>()

        override fun states(message: MessageKey): Flow<Map<String, ImageState>> {
            observed += message
            return flowOf(mapOf(CHART to ImageState.Cached))
        }

        override suspend fun loadNow(
            message: MessageKey,
            urls: List<String>,
        ) {
            loads += message to urls
        }
    }

    /** A cache that holds one PNG for every address; the test's web view never asks for it. */
    private object PngCache : RemoteImageCache {
        override suspend fun read(
            loginId: String,
            url: String,
        ) = CachedImage(byteArrayOf(1), ImageType.Png)

        override suspend fun contains(
            loginId: String,
            url: String,
        ) = true

        override suspend fun write(
            loginId: String,
            url: String,
            image: CachedImage,
        ) = false

        override suspend fun forget(loginId: String) = true

        override suspend fun forgetAllBut(savedLogins: suspend () -> Collection<String>?) = true
    }

    private companion object {
        const val CHART = "https://sentry.example/chart.png"
        const val SETTLE_ROUNDS = 12
        const val ROUND_MILLIS = 100L
        const val ROUND_SLEEP_MILLIS = 25L
    }
}
