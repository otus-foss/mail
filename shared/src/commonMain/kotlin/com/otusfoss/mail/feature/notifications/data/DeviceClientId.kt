package com.otusfoss.mail.feature.notifications.data

import com.otusfoss.mail.core.relay.data.crypto.sha256
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * The id a login's server knows this device by (RFC 8620, section 7.2): [prefix] and a UUID-shaped
 * HMAC-SHA-256 of the login id under [installSecret]. Servers cannot tell that two logins share a
 * device, and a login gets the same id after a restart.
 */
@OptIn(ExperimentalUuidApi::class)
fun deviceClientId(
    prefix: String,
    installSecret: String,
    loginId: String,
): String {
    val mac = hmacSha256(installSecret.encodeToByteArray(), loginId.encodeToByteArray())
    return prefix + Uuid.fromByteArray(mac.copyOf(Uuid.SIZE_BYTES))
}

/** RFC 2104, for a key no longer than SHA-256's 64-byte block. */
internal fun hmacSha256(
    key: ByteArray,
    message: ByteArray,
): ByteArray {
    require(key.size <= BLOCK_BYTES)

    fun padded(with: Int) = ByteArray(BLOCK_BYTES) { (key.getOrElse(it) { 0 }.toInt() xor with).toByte() }
    return sha256(padded(OUTER_PAD) + sha256(padded(INNER_PAD) + message))
}

private const val BLOCK_BYTES = 64
private const val INNER_PAD = 0x36
private const val OUTER_PAD = 0x5c
