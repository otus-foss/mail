package com.otusfoss.mail.core.relay.data.crypto

import java.security.MessageDigest
import java.security.SecureRandom

internal actual fun sha256(data: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(data)

internal actual fun sha256Hasher(): (ByteArray) -> ByteArray = MessageDigest.getInstance("SHA-256")::digest

internal actual fun sha384(data: ByteArray): ByteArray = MessageDigest.getInstance("SHA-384").digest(data)

internal actual fun secureRandomBytes(count: Int): ByteArray = ByteArray(count).also(secureRandom::nextBytes)

internal actual val platformArithmetic: ModularArithmetic = BigIntegerArithmetic

private val secureRandom = SecureRandom()
