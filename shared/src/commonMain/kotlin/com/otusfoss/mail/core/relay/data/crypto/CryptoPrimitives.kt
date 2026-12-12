package com.otusfoss.mail.core.relay.data.crypto

/** The SHA-256 digest of [data]. */
internal expect fun sha256(data: ByteArray): ByteArray

/** The SHA-384 digest of [data]. */
internal expect fun sha384(data: ByteArray): ByteArray

/** A SHA-256 function that reuses one digest for many hashes in a row; for one thread at a time. */
internal expect fun sha256Hasher(): (ByteArray) -> ByteArray

/** [count] bytes from the platform's cryptographically secure random generator. */
internal expect fun secureRandomBytes(count: Int): ByteArray

/** The platform's modular arithmetic: its own big integers where it has them, [NatArithmetic] elsewhere. */
internal expect val platformArithmetic: ModularArithmetic

internal const val SHA256_LENGTH = 32
internal const val SHA384_LENGTH = 48
