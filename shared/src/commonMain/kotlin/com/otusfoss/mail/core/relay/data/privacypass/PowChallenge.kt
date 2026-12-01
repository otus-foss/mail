package com.otusfoss.mail.core.relay.data.privacypass

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * A relay's proof-of-work puzzle, from `GET /v1/pow-challenge`: find 8 bytes whose SHA-256 digest
 * after [challenge] starts with [bits] zero bits. [challenge] is base64url.
 */
@Serializable
internal class PowChallenge(
    val challenge: String = "",
    val bits: Int = 0,
) {
    /** Whether the relay asks for work at all; with none, requests carry no `Otus-PoW` header. */
    val asksForWork: Boolean get() = bits > 0 && challenge.isNotEmpty()

    companion object {
        const val PATH = "/v1/pow-challenge"
        const val HEADER = "Otus-PoW"

        private val json = Json { ignoreUnknownKeys = true }

        /** The challenge in [body], or null when it is not one. */
        fun parse(body: String): PowChallenge? =
            try {
                json.decodeFromString(serializer(), body)
            } catch (expected: IllegalArgumentException) {
                // Not JSON, or not a challenge; SerializationException is one of these.
                null
            }
    }
}
