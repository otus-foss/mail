package com.otusfoss.mail.feature.read.presentation.components

import com.otusfoss.core.designsystem.mail.read.html.LocalImageState
import com.otusfoss.mail.core.messages.domain.RemoteImages
import com.otusfoss.mail.core.remoteimages.domain.ImageState
import com.otusfoss.mail.core.settings.domain.ImageRoute
import com.otusfoss.mail.feature.read.presentation.ReadRelay
import com.otusfoss.mail.feature.read.presentation.components.RelayFixture.Companion.CACHED
import com.otusfoss.mail.feature.read.presentation.components.RelayFixture.Companion.FAILED
import com.otusfoss.mail.feature.read.presentation.components.RelayFixture.Companion.PNG
import com.otusfoss.mail.feature.read.presentation.components.RelayFixture.Companion.QUEUED
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The Read view's page images on the relay route: shown from the device, and never loaded on open. */
class RelayImagesTest {
    private val fixture = RelayFixture()
    private val page = fixture.page
    private val body = fixture.body
    private val states = mapOf(QUEUED to ImageState.Queued, CACHED to ImageState.Cached, FAILED to ImageState.Failed)

    @Test
    fun aShownPageUsesTheDeviceCopiesAndNeverLoads() =
        runTest {
            val shown = fixture.look(RemoteImages.Always).images(page, body, RelayImages(fixture.addresses, states))
            assertFalse(shown.load, "The web view never loads remote images on the relay route")
            val local = shown.local!!
            assertEquals(LocalImageState.Queued, local.states[QUEUED])
            assertEquals(LocalImageState.Cached, local.states[CACHED])
            assertEquals(LocalImageState.Failed, local.states[FAILED])
            val image = local.read(CACHED)!!
            assertEquals("image/png", image.mediaType)
            assertContentEquals(PNG, image.bytes)
            assertEquals(listOf("login-1" to CACHED), fixture.cache.reads)
            assertEquals(emptyList(), fixture.images.loads)
            assertEquals(emptyList(), fixture.images.observed, "Building the page only reads the states it was given")
        }

    @Test
    fun thePageWaitsForTheStatesButNotForTheAddresses() {
        val look = fixture.look(RemoteImages.Always)
        val waiting = look.images(page, body, RelayImages(fixture.addresses, states = null))
        assertTrue(waiting.waiting)
        assertNull(waiting.local)
        val ready = look.images(page, body, RelayImages(addresses = null, states))
        assertFalse(ready.waiting)
        assertEquals(LocalImageState.Cached, ready.local!!.states[CACHED])
    }

    @Test
    fun aQueuedImageTurnsCachedWhenItsStateDoes() {
        val look = fixture.look(RemoteImages.Always)
        val relay = fixture.relay(RemoteImages.Always)
        val queued = states + (FAILED to ImageState.Cached)
        assertEquals(RelayBanner.Downloading, relay.status(page, RelayImages(fixture.addresses, queued))!!.kind)
        assertNull(relay.status(page, RelayImages(fixture.addresses, queued + (QUEUED to ImageState.Cached))))
        val after = look.images(page, body, RelayImages(fixture.addresses, queued + (QUEUED to ImageState.Cached)))
        assertEquals(LocalImageState.Cached, after.local!!.states[QUEUED])
    }

    @Test
    fun withoutACacheNothingCountsAsCached() {
        val look = fixture.look(RemoteImages.Always, relay = ReadRelay(fixture.images))
        val local = look.images(page, body, RelayImages(fixture.addresses, states)).local!!
        assertEquals(LocalImageState.NotQueued, local.states[CACHED])
    }

    @Test
    fun aBlockedPageShowsNothingFromTheDevice() {
        val blocked = fixture.look(RemoteImages.Never).images(page, body, RelayImages(fixture.addresses, states))
        assertFalse(blocked.load)
        assertNull(blocked.local)
        assertFalse(blocked.waiting)
    }

    @Test
    fun theDirectRouteIsUnchanged() {
        val look = fixture.look(RemoteImages.Always, route = ImageRoute.Direct)
        val shown = look.images(page, body)
        assertTrue(shown.load)
        assertNull(shown.local)
        assertNull(shown.onPlaceholder)
        fixture
            .look(RemoteImages.Never, route = ImageRoute.Direct)
            .images(page, body)
            .onPlaceholder!!
            .invoke()
        fixture.toast.action!!.onClick()
        assertTrue(fixture.state.bodies.imagesShown(page))
        assertEquals(emptyList(), fixture.asked)
        assertEquals(emptyList(), fixture.images.loads)
    }
}
