package com.otusfoss.mail.core.settings.data

import com.otusfoss.core.storage.InMemoryKeyValueStore
import com.otusfoss.mail.core.settings.domain.ImageRoute
import com.otusfoss.mail.core.settings.domain.MailBehavior
import com.otusfoss.mail.core.settings.domain.ReadBehavior
import kotlin.test.Test
import kotlin.test.assertEquals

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
    fun aRouteNoBuildSavedReadsAsDirect() {
        // A damaged value never sends images through a relay the user did not name.
        listOf("", "relay", "OTUS", "own:", "own:http://relay.example.org", "own:https://relay.example.org/path")
            .forEach { saved -> assertEquals(ImageRoute.Direct, read("image_route" to saved), saved) }
    }

    @Test
    fun anOwnRelaySavesOnlyItsAddress() {
        val values = InMemoryKeyValueStore()
        val route = ImageRoute.OwnRelay("https://relay.example.org")
        KeyValueMailBehaviorStore(values).write(MailBehavior(read = ReadBehavior(imageRoute = route)))
        assertEquals("own:https://relay.example.org", values.string("image_route"))
    }
}
