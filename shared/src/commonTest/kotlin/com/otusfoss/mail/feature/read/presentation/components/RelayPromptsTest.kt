package com.otusfoss.mail.feature.read.presentation.components

import com.otusfoss.mail.core.messages.domain.RemoteImages
import com.otusfoss.mail.core.remoteimages.domain.ImageState
import com.otusfoss.mail.feature.read.presentation.ReadRelay
import com.otusfoss.mail.feature.read.presentation.components.RelayFixture.Companion.CACHED
import com.otusfoss.mail.feature.read.presentation.components.RelayFixture.Companion.FAILED
import com.otusfoss.mail.feature.read.presentation.components.RelayFixture.Companion.QUEUED
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What a tap on a relay page's placeholder offers, and that only a confirmed load reaches the relay. */
class RelayPromptsTest {
    private val fixture = RelayFixture()
    private val page = fixture.page
    private val body = fixture.body
    private val all = fixture.addresses

    private fun tap(
        setting: RemoteImages,
        images: RelayImages,
        warns: Boolean = true,
        relay: ReadRelay = ReadRelay(fixture.images, fixture.cache),
    ) = fixture
        .look(setting, relay = relay, warns = warns)
        .images(page, body, images)
        .onPlaceholder!!
        .invoke()

    @Test
    fun aFailedImageLoadsOnlyAfterTheWarning() =
        runTest {
            tap(RemoteImages.Always, RelayImages(all, mapOf(CACHED to ImageState.Cached, FAILED to ImageState.Failed)))
            assertEquals("Some images couldn't be downloaded", fixture.toast.text)
            fixture.toast.action!!.onClick()
            assertEquals(emptyList(), fixture.images.loads, "Nothing loads before the warning is confirmed")
            assertEquals(
                "Load through relay",
                fixture.asked
                    .single()
                    .first.label,
            )
            fixture.confirm()
            assertEquals(listOf(fixture.key to all), fixture.images.loads)
        }

    @Test
    fun anUnqueuedImageLoadsAfterTheWarning() =
        runTest {
            tap(RemoteImages.Always, RelayImages(all, emptyMap()))
            assertEquals("Images not downloaded", fixture.toast.text)
            fixture.toast.action!!.onClick()
            fixture.confirm()
            assertEquals(listOf(fixture.key to all), fixture.images.loads)
        }

    @Test
    fun cancellingTheWarningLoadsAndShowsNothing() {
        tap(RemoteImages.Never, RelayImages(all, states = null))
        assertEquals("Images blocked", fixture.toast.text)
        fixture.toast.action!!.onClick()
        assertEquals(1, fixture.asked.size)
        assertFalse(fixture.state.bodies.imagesShown(page))
        assertTrue(fixture.work.isEmpty())
        assertEquals(emptyList(), fixture.images.loads)
    }

    @Test
    fun aBlockedMessageShowsThroughTheRelayNeverTheWebView() =
        runTest {
            tap(RemoteImages.Never, RelayImages(all, states = null))
            fixture.toast.action!!.onClick()
            fixture.confirm()
            assertTrue(fixture.state.bodies.imagesShown(page))
            assertEquals(listOf(fixture.key to all), fixture.images.loads)
            val shown = fixture.look(RemoteImages.Never).images(page, body, RelayImages(all, emptyMap()))
            assertFalse(shown.load)
        }

    @Test
    fun queuedImagesSayTheyAreDownloadingWithoutALoad() {
        tap(RemoteImages.Always, RelayImages(all, mapOf(QUEUED to ImageState.Queued, FAILED to ImageState.Failed)))
        assertEquals("Images are downloading in the background", fixture.toast.text)
        assertNull(fixture.toast.action)
    }

    @Test
    fun queuedImagesWaitingForARetryOfferALoadAfterTheWarning() =
        runTest {
            val retrying = RelayImages(all, mapOf(QUEUED to ImageState.Queued), retrying = true)
            assertEquals(RelayBanner.Retrying, fixture.relay(RemoteImages.Always).status(page, retrying)!!.kind)
            tap(RemoteImages.Always, retrying)
            assertEquals("The relay couldn't be reached; images will retry later", fixture.toast.text)
            fixture.toast.action!!.onClick()
            assertEquals(emptyList(), fixture.images.loads, "Nothing loads before the warning is confirmed")
            fixture.confirm()
            assertEquals(listOf(fixture.key to all), fixture.images.loads)
        }

    @Test
    fun anInsecureImageSaysSoAndOffersNothing() {
        val insecure = RelayImages(listOf(CACHED, "http://h.example/i.png"), mapOf(CACHED to ImageState.Cached))
        tap(RemoteImages.Always, insecure)
        assertEquals("Insecure images aren't loaded through the relay", fixture.toast.text)
        assertNull(fixture.toast.action)
        tap(RemoteImages.Never, RelayImages(listOf("//p.example/r.png"), states = null))
        assertEquals("Insecure images aren't loaded through the relay", fixture.toast.text)
        assertNull(fixture.toast.action)
        assertEquals(emptyList(), fixture.asked)
    }

    @Test
    fun withoutAWarningOrARelayNothingOffersALoad() {
        val failed = RelayImages(all, all.associateWith { ImageState.Failed })
        tap(RemoteImages.Always, failed, warns = false)
        assertNull(fixture.toast.action)
        tap(RemoteImages.Never, RelayImages(all, states = null), warns = false)
        assertEquals("Images blocked", fixture.toast.text)
        assertNull(fixture.toast.action)
        tap(RemoteImages.Never, RelayImages(all, states = null), relay = ReadRelay(images = null, cache = null))
        assertNull(fixture.toast.action)
        assertNull(fixture.relay(RemoteImages.Never).show(page, RelayImages(listOf("http://h.example/i.png"), null)))
    }

    @Test
    fun aFailedLoadSaysSoInsteadOfEndingTheApp() =
        runTest {
            fixture.images.failure = IllegalStateException("relay down")
            tap(RemoteImages.Always, RelayImages(all, emptyMap()))
            fixture.toast.action!!.onClick()
            fixture.confirm()
            assertEquals(
                "Images couldn't be loaded",
                fixture.toasts.messages
                    .last()
                    .text,
            )
        }
}
