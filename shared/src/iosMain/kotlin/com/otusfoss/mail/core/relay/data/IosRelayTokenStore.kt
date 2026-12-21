package com.otusfoss.mail.core.relay.data

import com.otusfoss.mail.core.relay.domain.RelayToken
import com.otusfoss.mail.core.relay.domain.RelayTokenStore
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import platform.CoreFoundation.CFDictionaryAddValue
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFDictionaryRef
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFTypeRef
import platform.CoreFoundation.CFTypeRefVar
import platform.CoreFoundation.kCFBooleanTrue
import platform.CoreFoundation.kCFTypeDictionaryKeyCallBacks
import platform.CoreFoundation.kCFTypeDictionaryValueCallBacks
import platform.Foundation.CFBridgingRelease
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSData
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.dataUsingEncoding
import platform.Security.SecItemAdd
import platform.Security.SecItemCopyMatching
import platform.Security.SecItemDelete
import platform.Security.errSecItemNotFound
import platform.Security.errSecSuccess
import platform.Security.kSecAttrAccessible
import platform.Security.kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
import platform.Security.kSecAttrAccount
import platform.Security.kSecAttrService
import platform.Security.kSecClass
import platform.Security.kSecClassGenericPassword
import platform.Security.kSecMatchLimit
import platform.Security.kSecMatchLimitOne
import platform.Security.kSecReturnData
import platform.Security.kSecValueData

/**
 * The relay token as one Keychain item under [service]: on this device only, never in a backup or
 * iCloud Keychain, and readable after the first unlock, so a background refresh can use it. Core's
 * `IosLoginStore` keeps login passwords the same way. The item's account is the relay's origin, so
 * a token is found only for the relay it was saved for.
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
class IosRelayTokenStore(
    private val service: String = "com.otusfoss.mail.relay-token",
) : RelayTokenStore {
    override fun read(origin: String): RelayToken? =
        withItems(origin, kSecReturnData to kCFBooleanTrue, kSecMatchLimit to kSecMatchLimitOne) { query ->
            memScoped {
                val result = alloc<CFTypeRefVar>()
                if (SecItemCopyMatching(query, result.ptr) == errSecSuccess) text(result.value) else null
            }
        }?.let { RelayToken(it, origin) }

    /** Takes ownership of the Keychain's [value] and reads it as UTF-8 text. */
    private fun text(value: CFTypeRef?): String? =
        (CFBridgingRelease(value) as? NSData)?.let { NSString.create(it, NSUTF8StringEncoding)?.toString() }

    /** Removes every relay's token first, so the store never holds two; a failed add leaves none. */
    override fun write(token: RelayToken): Boolean {
        val data = NSString.create(string = token.value).dataUsingEncoding(NSUTF8StringEncoding)
        if (data == null || !clear()) return false
        val retained = CFBridgingRetain(data)
        val accessibility = kSecAttrAccessible to kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
        return try {
            withItems(token.origin, kSecValueData to retained, accessibility) { SecItemAdd(it, null) } == errSecSuccess
        } finally {
            CFRelease(retained)
        }
    }

    override fun clear(): Boolean =
        withItems(origin = null) { SecItemDelete(it) }.let {
            it == errSecSuccess ||
                it == errSecItemNotFound
        }

    /** Runs [block] with a query, plus [extra], for the token of the relay at [origin], or of any relay for null. */
    private fun <T> withItems(
        origin: String?,
        vararg extra: Pair<CFTypeRef?, CFTypeRef?>,
        block: (CFDictionaryRef?) -> T,
    ): T {
        val serviceRef = CFBridgingRetain(service)
        val accountRef = origin?.let { CFBridgingRetain(it) }
        val account = listOfNotNull(accountRef?.let { kSecAttrAccount to it })
        val item = listOf(kSecClass to kSecClassGenericPassword, kSecAttrService to serviceRef)
        return try {
            withDictionary(item + account + extra, block)
        } finally {
            CFRelease(serviceRef)
            if (accountRef != null) CFRelease(accountRef)
        }
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun <T> withDictionary(
    values: List<Pair<CFTypeRef?, CFTypeRef?>>,
    block: (CFDictionaryRef?) -> T,
): T {
    val dictionary =
        CFDictionaryCreateMutable(null, 0, kCFTypeDictionaryKeyCallBacks.ptr, kCFTypeDictionaryValueCallBacks.ptr)
    values.forEach { (key, value) -> CFDictionaryAddValue(dictionary, key, value) }
    return try {
        block(dictionary)
    } finally {
        CFRelease(dictionary)
    }
}
