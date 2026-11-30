package com.otusfoss.mail.core.relay.data.privacypass

import com.otusfoss.mail.core.relay.domain.RelayKeyProblem
import com.otusfoss.mail.core.storage.StoreSpec
import com.otusfoss.mail.core.storage.TextCodec
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * What the app keeps about one relay's Privacy Pass keys: unspent [tokens] in base64url by key id,
 * when each key was first [seen] (seconds since 1970), the keys the relay's mirror [confirmed], and a
 * [problem] that stops the app using the relay, last checked at [checkedAt].
 */
@Serializable
data class RelayTokenRecord(
    val tokens: Map<String, List<String>> = emptyMap(),
    val seen: Map<String, Long> = emptyMap(),
    val confirmed: Set<String> = emptySet(),
    val problem: RelayKeyProblem? = null,
    val checkedAt: Long = 0,
) {
    override fun toString(): String = "RelayTokenRecord(${tokens.values.sumOf { it.size }} tokens, problem=$problem)"
}

/**
 * Each relay's [RelayTokenRecord], by its [poolName]. Tokens are spendable secrets, so the store is
 * sealed like every device store, and each write commits at once, so a token handed out is never
 * handed out again after the app closes.
 */
object RelayTokenStore : StoreSpec<String, RelayTokenRecord>(
    "relay_tokens",
    TextCodec.Text,
    TextCodec.json(RelayTokenRecord.serializer(), Json { ignoreUnknownKeys = true }),
    commit = true,
)
