package com.otusfoss.mail.core.relay.data.privacypass

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.time.Instant

/**
 * A relay's `/.well-known/private-token-issuer-directory` (RFC 9578, section 4), with the Otus batch
 * extension. A relay key mirror uses the same format.
 */
@Serializable
internal class IssuerDirectory(
    @SerialName("token-keys") val tokenKeys: List<DirectoryKey>,
    @SerialName("otus-batch-request-uri") val batchRequestUri: String? = null,
    @SerialName("otus-batch-max") val batchMax: Int? = null,
) {
    /** The type 2 keys that parse, in the issuer's order of preference. */
    val keys: List<PublishedKey> by lazy {
        tokenKeys
            .filter { it.tokenType == TOKEN_TYPE }
            .mapNotNull { entry ->
                entry.parsed()?.let { PublishedKey(it, entry.notBefore?.let(Instant::fromEpochSeconds)) }
            }
    }

    /** The key to request tokens for at [now]: the first one without a not-before time in the future. */
    fun issuingKey(now: Instant): TokenKey? = keys.firstOrNull { it.notBefore == null || it.notBefore <= now }?.key

    /**
     * The batch path on the relay itself. A directory that points elsewhere, or names a path with
     * characters outside a plain URL path, such as spaces, control characters, `?`, or `\`, gets the
     * default.
     */
    val batchPath: String
        get() = batchRequestUri?.takeIf(::isRelayPath) ?: DEFAULT_BATCH_PATH

    companion object {
        const val PATH = "/.well-known/private-token-issuer-directory"
        const val DEFAULT_BATCH_PATH = "/v1/token-batch"

        private val json = Json { ignoreUnknownKeys = true }

        /** The directory in [body], or null when it is not one. */
        fun parse(body: String): IssuerDirectory? =
            try {
                json.decodeFromString(serializer(), body)
            } catch (expected: IllegalArgumentException) {
                // Not JSON, or not a directory; SerializationException is one of these.
                null
            }
    }
}

private fun isRelayPath(uri: String): Boolean =
    uri.startsWith("/") && !uri.startsWith("//") && uri.all { it.isAsciiLetterOrDigit() || it in PATH_PUNCTUATION }

private fun Char.isAsciiLetterOrDigit(): Boolean = this in 'a'..'z' || this in 'A'..'Z' || this in '0'..'9'

private const val PATH_PUNCTUATION = "/-._~!$&'()*+,;=:@%"

/** One entry of a directory's `token-keys`. */
@Serializable
internal class DirectoryKey(
    @SerialName("token-type") val tokenType: Int,
    @SerialName("token-key") val tokenKey: String,
    @SerialName("not-before") val notBefore: Long? = null,
) {
    fun parsed(): TokenKey? = runCatching { lenientBase64Url.decode(tokenKey) }.getOrNull()?.let(TokenKey::of)
}

/** A parsed type 2 [key] and the time it starts issuing, when the directory names one. */
internal class PublishedKey(
    val key: TokenKey,
    val notBefore: Instant?,
)

/** The token-key values a key mirror [document], in the directory format, lists; null when it is not one. */
internal fun mirroredKeys(document: String): Set<String>? =
    IssuerDirectory
        .parse(document)
        ?.tokenKeys
        ?.map(DirectoryKey::tokenKey)
        ?.toSet()

/** The ids of the keys the token-key values in [published] name; values that do not parse are left out. */
internal fun keyIdsOf(published: Collection<String>): Set<String> =
    published
        .mapNotNull { runCatching { lenientBase64Url.decode(it) }.getOrNull()?.let(TokenKey::of)?.idText }
        .toSet()
