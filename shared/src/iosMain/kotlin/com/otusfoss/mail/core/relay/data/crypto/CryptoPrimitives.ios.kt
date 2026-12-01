package com.otusfoss.mail.core.relay.data.crypto

import kotlinx.cinterop.CValuesRef
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.UByteVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.usePinned
import platform.CoreCrypto.CC_SHA256
import platform.CoreCrypto.CC_SHA256_DIGEST_LENGTH
import platform.CoreCrypto.CC_SHA384
import platform.CoreCrypto.CC_SHA384_DIGEST_LENGTH
import platform.Security.SecRandomCopyBytes
import platform.Security.errSecSuccess
import platform.Security.kSecRandomDefault

@OptIn(ExperimentalForeignApi::class)
internal actual fun sha256(data: ByteArray): ByteArray =
    digest(data, CC_SHA256_DIGEST_LENGTH) { input, length, output -> CC_SHA256(input, length, output) }

/** CommonCrypto's one-shot digest keeps no state between calls, so there is nothing to reuse. */
internal actual fun sha256Hasher(): (ByteArray) -> ByteArray = ::sha256

@OptIn(ExperimentalForeignApi::class)
internal actual fun sha384(data: ByteArray): ByteArray =
    digest(data, CC_SHA384_DIGEST_LENGTH) { input, length, output -> CC_SHA384(input, length, output) }

@OptIn(ExperimentalForeignApi::class)
internal actual fun secureRandomBytes(count: Int): ByteArray {
    val bytes = ByteArray(count)
    if (count == 0) return bytes
    val status = bytes.usePinned { SecRandomCopyBytes(kSecRandomDefault, count.toULong(), it.addressOf(0)) }
    check(status == errSecSuccess) { "The system random generator failed: $status" }
    return bytes
}

internal actual val platformArithmetic: ModularArithmetic = NatArithmetic

@OptIn(ExperimentalForeignApi::class)
private fun digest(
    data: ByteArray,
    length: Int,
    hash: (CValuesRef<*>?, UInt, CValuesRef<UByteVar>?) -> Unit,
): ByteArray {
    val output = ByteArray(length)
    data.usePinned { input ->
        output.usePinned { pinned ->
            hash(
                if (data.isEmpty()) null else input.addressOf(0),
                data.size.toUInt(),
                pinned.addressOf(0).reinterpret(),
            )
        }
    }
    return output
}
