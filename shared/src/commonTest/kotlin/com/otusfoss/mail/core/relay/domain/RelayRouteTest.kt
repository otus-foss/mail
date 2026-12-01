package com.otusfoss.mail.core.relay.domain

import com.otusfoss.mail.core.relay.data.InMemoryRelayTokenStore
import com.otusfoss.mail.core.settings.domain.ImageRoute
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RelayRouteTest {
    private val own = ImageRoute.OwnRelay("https://relay.example.org:8443")
    private val token = RelayToken("s3cret-token", own.url)

    @Test
    fun theDirectRouteHasNoRelay() = assertNull(ImageRoute.Direct.relayEndpoint(token))

    @Test
    fun theOtusRelayTakesPrivacyPassAndNeverTheStaticToken() {
        val endpoint = ImageRoute.OtusRelay.relayEndpoint(RelayToken("s3cret-token", "https://relay.otusfoss.com"))
        assertEquals(RelayEndpoint("relay.otusfoss.com", 443, RelayAuth.PrivacyPass), endpoint)
    }

    @Test
    fun anOwnRelaySendsItsTokenWhenOneIsSaved() {
        val endpoint = own.relayEndpoint(token)
        assertEquals("relay.example.org", endpoint?.host)
        assertEquals(8443, endpoint?.port)
        assertEquals("s3cret-token", assertIs<RelayAuth.Static>(endpoint?.auth).token)
    }

    @Test
    fun anOwnRelayWithoutATokenSendsNone() {
        val endpoint = ImageRoute.OwnRelay("https://relay.example.org").relayEndpoint(token = null)
        assertEquals(RelayEndpoint("relay.example.org", 443, RelayAuth.None), endpoint)
    }

    @Test
    fun aTokenOfAnotherRelayIsNeverSent() {
        // The route changed to another relay, or another port, while the token of the first was still saved.
        listOf("https://other.example.net", "https://relay.example.org", "https://relay.example.org:9443").forEach {
            assertEquals(RelayAuth.None, ImageRoute.OwnRelay(it).relayEndpoint(token)?.auth, it)
            assertEquals(
                RelayAuth.None,
                ImageRoute.OwnRelay(it).relayEndpoint(InMemoryRelayTokenStore(token))?.auth,
                it,
            )
        }
        assertIs<RelayAuth.Static>(own.relayEndpoint(InMemoryRelayTokenStore(token))?.auth)
    }

    @Test
    fun anOwnRelayWhoseAddressIsNoOriginHasNoRelay() {
        listOf("http://relay.example.org", "", "relay example").forEach {
            assertNull(ImageRoute.OwnRelay(it).relayEndpoint(token), it)
            assertNull(
                ImageRoute.OwnRelay(it).relayEndpoint(InMemoryRelayTokenStore(RelayToken("s3cret-token", it))),
                it,
            )
        }
    }

    @Test
    fun aTokenNeverPrintsItsValue() {
        assertFalse("s3cret" in token.toString())
        assertFalse("s3cret" in "$token in ${listOf(token)}")
        assertEquals(RelayToken("s3cret-token", own.url), token)
    }

    @Test
    fun theInMemoryStoreKeepsReplacesAndForgetsItsToken() {
        val store = InMemoryRelayTokenStore()
        assertNull(store.read(own.url))
        assertTrue(store.write(token))
        assertTrue(store.write(RelayToken("next", own.url)))
        assertEquals(RelayToken("next", own.url), store.read(own.url))
        assertNull(store.read("https://other.example.net"))
        assertTrue(store.clear())
        assertNull(store.read(own.url))
    }

    @Test
    fun aRefusingStoreKeepsTheEarlierToken() {
        val store = InMemoryRelayTokenStore(token, refuses = true)
        assertFalse(store.write(RelayToken("next", own.url)))
        assertFalse(store.clear())
        assertEquals(token, store.read(own.url))
    }

    @Test
    fun aTokenNoRouteUsesIsForgotten() {
        listOf(ImageRoute.Direct, ImageRoute.OtusRelay).forEach { route ->
            val store = InMemoryRelayTokenStore(token)
            assertTrue(store.forgetUnlessUsedBy(route))
            assertNull(store.read(own.url), route.toString())
        }
        val used = InMemoryRelayTokenStore(token)
        assertTrue(used.forgetUnlessUsedBy(own))
        assertEquals(token, used.read(own.url))
        assertFalse(InMemoryRelayTokenStore(token, refuses = true).forgetUnlessUsedBy(ImageRoute.Direct))
    }
}
