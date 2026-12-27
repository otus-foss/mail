package com.otusfoss.mail.feature.read.presentation.components

import com.otusfoss.mail.core.messages.domain.MessageContent
import com.otusfoss.mail.core.messages.domain.MessageHtml
import com.otusfoss.mail.core.messages.domain.RemoteImages
import com.otusfoss.mail.core.remoteimages.domain.ImageState
import com.otusfoss.mail.feature.read.presentation.PageBody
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

/** What a tap on a relay page's placeholder offers, and that Show loads through the relay at once. */
class RelayPromptsTest {
    private val fixture = RelayFixture()
    private val page = fixture.page
    private val body = fixture.body
    private val all = fixture.addresses

    private fun tap(
        setting: RemoteImages,
        images: RelayImages,
        relay: ReadRelay = ReadRelay(fixture.images, fixture.cache),
    ) = fixture
        .look(setting, relay = relay)
        .images(page, body, images)
        .onPlaceholder!!
        .invoke()

    @Test
    fun aFailedImageLoadsOnShow() =
        runTest {
            tap(RemoteImages.Always, RelayImages(all, mapOf(CACHED to ImageState.Cached, FAILED to ImageState.Failed)))
            assertEquals("Some images couldn't be downloaded", fixture.toast.text)
            assertEquals("Show", fixture.toast.action!!.label)
            fixture.toast.action!!.onClick()
            fixture.runWork()
            assertEquals(listOf(fixture.key to all), fixture.images.loads)
        }

    @Test
    fun anUnqueuedImageLoadsOnShow() =
        runTest {
            tap(RemoteImages.Always, RelayImages(all, emptyMap()))
            assertEquals("Images not downloaded", fixture.toast.text)
            fixture.toast.action!!.onClick()
            fixture.runWork()
            assertEquals(listOf(fixture.key to all), fixture.images.loads)
        }

    @Test
    fun aBlockedMessageShowsThroughTheRelayNeverTheWebView() =
        runTest {
            tap(RemoteImages.Never, RelayImages(all, states = null))
            assertEquals("Images blocked", fixture.toast.text)
            fixture.toast.action!!.onClick()
            assertTrue(fixture.state.bodies.imagesShown(page))
            fixture.runWork()
            assertEquals(listOf(fixture.key to all), fixture.images.loads)
            val shown = fixture.look(RemoteImages.Never).images(page, body, RelayImages(all, emptyMap()))
            assertFalse(shown.load)
        }

    @Test
    fun aPageWithNoRemoteImageFoundStillLoadsNothingItself() {
        val unnoticed = PageBody.Loaded(MessageContent("", false, MessageHtml("<p>Plans</p>", remoteContent = false)))
        assertFalse(
            fixture
                .look(RemoteImages.Always)
                .images(page, unnoticed)
                .load,
        )
    }

    @Test
    fun queuedImagesSayTheyAreDownloadingWithoutALoad() {
        tap(RemoteImages.Always, RelayImages(all, mapOf(QUEUED to ImageState.Queued, FAILED to ImageState.Failed)))
        assertEquals("Images are downloading in the background", fixture.toast.text)
        assertNull(fixture.toast.action)
    }

    @Test
    fun queuedImagesWaitingForARetryOfferAShow() =
        runTest {
            val retrying = RelayImages(all, mapOf(QUEUED to ImageState.Queued), retrying = true)
            assertEquals(RelayBanner.Retrying, fixture.relay(RemoteImages.Always).status(page, retrying)!!.kind)
            tap(RemoteImages.Always, retrying)
            assertEquals("The relay couldn't be reached; images will retry later", fixture.toast.text)
            fixture.toast.action!!.onClick()
            fixture.runWork()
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
        assertTrue(fixture.work.isEmpty())
    }

    @Test
    fun withoutARelayNothingOffersALoad() {
        val none = ReadRelay(images = null, cache = null)
        tap(RemoteImages.Always, RelayImages(all, all.associateWith { ImageState.Failed }), relay = none)
        assertNull(fixture.toast.action)
        tap(RemoteImages.Never, RelayImages(all, states = null), relay = none)
        assertEquals("Images blocked", fixture.toast.text)
        assertNull(fixture.toast.action)
        assertNull(fixture.relay(RemoteImages.Never).show(page, RelayImages(listOf("http://h.example/i.png"), null)))
    }

    @Test
    fun aFailedLoadSaysSoInsteadOfEndingTheApp() =
        runTest {
            fixture.images.failure = IllegalStateException("relay down")
            tap(RemoteImages.Always, RelayImages(all, emptyMap()))
            fixture.toast.action!!.onClick()
            fixture.runWork()
            assertEquals(
                "Images couldn't be loaded",
                fixture.toasts.messages
                    .last()
                    .text,
            )
        }
}
