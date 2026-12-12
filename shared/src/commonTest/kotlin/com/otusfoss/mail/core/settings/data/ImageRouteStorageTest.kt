package com.otusfoss.mail.core.settings.data

import com.otusfoss.core.storage.InMemoryKeyValueStore
import com.otusfoss.mail.core.relay.domain.relayEndpoint
import com.otusfoss.mail.core.settings.domain.ImageRoute
import com.otusfoss.mail.core.settings.domain.MailBehavior
import com.otusfoss.mail.core.settings.domain.ReadBehavior
import com.otusfoss.mail.core.settings.domain.usesRelay
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** How the image route is saved with the Mail behavior, and what each saved text reads as. */
class ImageRouteStorageTest {
    private fun read(vararg saved: Pair<String, Any>) =
        KeyValueMailBehaviorStore(InMemoryKeyValueStore(saved.toMap())).read().read.imageRoute

    @Test
    fun eachRouteSurvivesReopeningTheStore() {
        val routes = listOf(ImageRoute.Direct, ImageRoute.OtusRelay, ImageRoute.OwnRelay("https://relay.example.org"))
        routes.forEach { route ->
            val values = InMemoryKeyValueStore()
            KeyValueMailBehaviorStore(values).write(MailBehavior(read = ReadBehavior(imageRoute = route)))
            assertEquals(route, KeyValueMailBehaviorStore(values).read().read.imageRoute)
        }
    }

    @Test
    fun theRouteReadsItsSavedText() {
        assertEquals(ImageRoute.Direct, read())
        assertEquals(ImageRoute.Direct, read("image_route" to "direct"))
        assertEquals(ImageRoute.OtusRelay, read("image_route" to "otus"))
        assertEquals(
            ImageRoute.OwnRelay("https://relay.example.org:8443"),
            read("image_route" to "own:https://relay.example.org:8443"),
        )
    }

    @Test
    fun aRouteNoBuildSavedNeverReadsAsDirect() {
        // A damaged value is a relay with no relay to use, so nothing loads; it never loads directly.
        listOf("", "relay", "OTUS", "Direct", "tor:relay.example.org").forEach { saved ->
            val route = read("image_route" to saved)
            assertEquals(ImageRoute.OwnRelay(""), route, saved)
            assertTrue(route.usesRelay)
            assertNull(route.relayEndpoint(token = null))
        }
    }

    @Test
    fun anOwnRelayKeepsAnAddressThatNamesNoRelay() {
        listOf("", "http://relay.example.org", "https://relay.example.org/path").forEach { address ->
            val route = read("image_route" to "own:$address")
            assertEquals(ImageRoute.OwnRelay(address), route)
            assertNull(route.relayEndpoint(token = null))
            // It reads back the same after the next save.
            val values = InMemoryKeyValueStore()
            KeyValueMailBehaviorStore(values).write(MailBehavior(read = ReadBehavior(imageRoute = route)))
            assertEquals(route, KeyValueMailBehaviorStore(values).read().read.imageRoute)
        }
    }

    @Test
    fun anOwnRelaySavedAsABareHostReadsAsItsOrigin() =
        assertEquals(ImageRoute.OwnRelay("https://relay.example.org"), read("image_route" to "own:Relay.Example.org/"))

    @Test
    fun anOwnRelaySavesOnlyItsAddress() {
        val values = InMemoryKeyValueStore()
        val route = ImageRoute.OwnRelay("https://relay.example.org")
        KeyValueMailBehaviorStore(values).write(MailBehavior(read = ReadBehavior(imageRoute = route)))
        assertEquals("own:https://relay.example.org", values.string("image_route"))
    }
}
