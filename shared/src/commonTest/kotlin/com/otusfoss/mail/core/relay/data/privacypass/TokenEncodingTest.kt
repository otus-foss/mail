package com.otusfoss.mail.core.relay.data.privacypass

import com.otusfoss.mail.core.relay.data.crypto.sha256
import com.otusfoss.mail.core.relay.domain.RelayAuth
import com.otusfoss.mail.core.relay.domain.RelayEndpoint
import com.otusfoss.mail.testing.hex
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Instant

class TokenEncodingTest {
    private val key = assertNotNull(TokenKey.of(TokenVectors.publicKey))

    @Test
    fun writesTheRelayChallengeWithItsHostAsIssuerAndOrigin() {
        val host = "a.org".encodeToByteArray()
        val expected = hex("0002") + hex("0005") + host + hex("00") + hex("0005") + host

        assertContentEquals(expected, relayChallenge("a.org"))
    }

    @Test
    fun writesTheVectorChallenges() {
        val vector = TokenVectors.all[0]
        val context = vector.challenge.copyOfRange(19, 51)

        assertContentEquals(vector.challenge, tokenChallenge("issuer.example", context, "origin.example"))
        assertFailsWith<IllegalArgumentException> { tokenChallenge("a", ByteArray(33), "b") }
    }

    @Test
    fun laysOutTheTokenInputAndRequest() {
        val nonce = Random(1).nextBytes(32)
        val input = tokenInput(nonce, relayChallenge("relay.otusfoss.com"), key)
        val request = tokenRequest(key, ByteArray(256) { 7 })

        assertEquals(TOKEN_INPUT_LENGTH, input.size)
        assertContentEquals(hex("0002") + nonce + sha256(relayChallenge("relay.otusfoss.com")) + key.id, input)
        assertContentEquals(hex("0002") + key.truncatedId + ByteArray(256) { 7 }, request)
    }

    @Test
    fun framesBatches() {
        val requests = List(3) { index -> tokenRequest(key, ByteArray(256) { index.toByte() }) }
        val body = batchRequest(requests)

        assertContentEquals(hex("0003"), body.copyOf(2))
        assertContentEquals(requests[2], body.copyOfRange(2 + 2 * 259, body.size))
        assertEquals(List(3) { 256 }, batchSignatures(ByteArray(768), 3)?.map { it.size })
        assertNull(batchSignatures(ByteArray(767), 3))
        assertNull(batchSignatures(ByteArray(1024), 3))
        assertFailsWith<IllegalArgumentException> { batchRequest(listOf(ByteArray(10))) }
    }

    @Test
    fun writesTheHeaderInBase64UrlWithoutPadding() {
        val token = byteArrayOf(-5, -1, 0)

        assertEquals("PrivateToken token=\"-_8A\"", tokenHeader(base64Url.encode(token)))
        assertContentEquals(token, base64Url.decode("-_8A"))
        assertContentEquals(byteArrayOf(-5), lenientBase64Url.decode("-w=="))
    }

    @Test
    fun readsTheDirectory() {
        val other = madeUpTokenKey(Random(3))
        val json = directoryJson(listOf(other, TokenVectors.publicKey), notBefore = listOf(2_000, null), batchMax = 40)
        val directory = assertNotNull(IssuerDirectory.parse(json))

        assertEquals(2, directory.keys.size)
        assertEquals(40, directory.batchMax)
        assertEquals("/v1/token-batch", directory.batchPath)
        assertEquals(key.idText, directory.issuingKey(Instant.fromEpochSeconds(1_999))?.idText)
        assertEquals(TokenKey.of(other)?.idText, directory.issuingKey(Instant.fromEpochSeconds(2_000))?.idText)
        assertNull(IssuerDirectory.parse("{\"token-keys\": 3}"))
        assertNull(IssuerDirectory.parse("not json"))
    }

    @Test
    fun namesTheRelayByItsLowercaseHostWithoutTrailingDot() {
        val endpoint = RelayEndpoint("Relay.OtusFoss.com.", auth = RelayAuth.PrivacyPass)

        assertEquals("relay.otusfoss.com", endpoint.issuerName)
        assertEquals("relay.otusfoss.com", endpoint.poolName)
        assertEquals("relay.otusfoss.com:8443", endpoint.copy(port = 8443).poolName)
    }

    @Test
    fun refusesKeysWithAnEvenModulus() {
        val modulus =
            Random(4).nextBytes(256).also {
                it[0] = -1
                it[255] = 2
            }

        assertNull(TokenKey.of(testSpki(positive(modulus))))
        assertNotNull(TokenKey.of(testSpki(positive(modulus.copyOf().also { it[255] = 3 }))))
    }

    @Test
    fun keepsBatchRequestsOnTheRelay() {
        fun pathOf(uri: String) = IssuerDirectory(emptyList(), uri).batchPath

        assertEquals("/v2/batch", pathOf("/v2/batch"))
        assertEquals("/v1/token-batch", pathOf("/v2/batch?x=1"))
        assertEquals("/v1/token-batch", pathOf("/v2/ba tch"))
        assertEquals("/v1/token-batch", pathOf("/v2/batch\r\nHost: evil"))
        assertEquals("/v1/token-batch", pathOf("/\\evil"))
        assertEquals("/v1/token-batch", pathOf("https://elsewhere.example/batch"))
        assertEquals("/v1/token-batch", pathOf("//elsewhere.example/batch"))
    }

    @Test
    fun skipsKeysThatAreNotType2OrDoNotParse() {
        val json =
            """{"token-keys":[{"token-type":1,"token-key":"AAAA"},{"token-type":2,"token-key":"!!"},""" +
                """{"token-type":2,"token-key":"${base64Url.encode(TokenVectors.publicKey)}"}]}"""
        val directory = assertNotNull(IssuerDirectory.parse(json))

        assertEquals(listOf(key.idText), directory.keys.map { it.key.idText })
        assertEquals(setOf(key.idText), keyIdsOf(mirroredKeys(json).orEmpty()))
    }
}
