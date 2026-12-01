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
    private val token = RelayToken("s3cret-token")

    @Test
    fun theDirectRouteHasNoRelay() = assertNull(ImageRoute.Direct.relayEndpoint(token))

    @Test
    fun theOtusRelayTakesPrivacyPassAndNeverTheStaticToken() {
        val endpoint = ImageRoute.OtusRelay.relayEndpoint(token)
        assertEquals(RelayEndpoint("relay.otusfoss.com", 443, RelayAuth.PrivacyPass), endpoint)
    }

    @Test
    fun anOwnRelaySendsItsTokenWhenOneIsSaved() {
        val endpoint = ImageRoute.OwnRelay("https://relay.example.org:8443").relayEndpoint(token)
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
    fun anOwnRelayWhoseAddressIsNoOriginHasNoRelay() =
        assertNull(ImageRoute.OwnRelay("http://relay.example.org").relayEndpoint(token))

    @Test
    fun aTokenNeverPrintsItsValue() {
        assertFalse("s3cret" in token.toString())
        assertFalse("s3cret" in "$token in ${listOf(token)}")
        assertEquals(RelayToken("s3cret-token"), token)
    }

    @Test
    fun theInMemoryStoreKeepsReplacesAndForgetsItsToken() {
        val store = InMemoryRelayTokenStore()
        assertNull(store.read())
        assertTrue(store.write(token))
        assertTrue(store.write(RelayToken("next")))
        assertEquals(RelayToken("next"), store.read())
        store.clear()
        assertNull(store.read())
    }

    @Test
    fun aRefusedWriteKeepsTheEarlierToken() {
        val store = InMemoryRelayTokenStore(token, refusesWrites = true)
        assertFalse(store.write(RelayToken("next")))
        assertEquals(token, store.read())
    }
}
