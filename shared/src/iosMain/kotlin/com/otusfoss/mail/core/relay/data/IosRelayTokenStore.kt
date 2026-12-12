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
import platform.Security.SecItemUpdate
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
 * `IosLoginStore` keeps login passwords the same way.
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
class IosRelayTokenStore(
    private val service: String = "com.otusfoss.mail.relay-token",
) : RelayTokenStore {
    override fun read(): RelayToken? =
        withItem(kSecReturnData to kCFBooleanTrue, kSecMatchLimit to kSecMatchLimitOne) { query ->
            memScoped {
                val result = alloc<CFTypeRefVar>()
                if (SecItemCopyMatching(query, result.ptr) == errSecSuccess) token(result.value) else null
            }
        }

    /** Takes ownership of the Keychain's [value] and reads it as UTF-8 text. */
    private fun token(value: CFTypeRef?): RelayToken? =
        (CFBridgingRelease(value) as? NSData)
            ?.let { NSString.create(it, NSUTF8StringEncoding)?.toString() }
            ?.let(::RelayToken)

    override fun write(token: RelayToken): Boolean {
        val data = NSString.create(string = token.value).dataUsingEncoding(NSUTF8StringEncoding) ?: return false
        val retained = CFBridgingRetain(data)
        return try {
            save(retained) == errSecSuccess
        } finally {
            CFRelease(retained)
        }
    }

    /** Replaces the item's value, or adds the item when there is none yet. */
    private fun save(data: CFTypeRef?): Int {
        val value = kSecValueData to data
        val accessibility = kSecAttrAccessible to kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
        val updated = withDictionary(value, accessibility) { changes -> withItem { SecItemUpdate(it, changes) } }
        return if (updated == errSecItemNotFound) withItem(value, accessibility) { SecItemAdd(it, null) } else updated
    }

    override fun clear() {
        withItem { SecItemDelete(it) }
    }

    /** Runs [block] with a query for the token's item and [extra] attributes. */
    private fun <T> withItem(
        vararg extra: Pair<CFTypeRef?, CFTypeRef?>,
        block: (CFDictionaryRef?) -> T,
    ): T {
        val serviceRef = CFBridgingRetain(service)
        val accountRef = CFBridgingRetain(ACCOUNT)
        return try {
            withDictionary(
                kSecClass to kSecClassGenericPassword,
                kSecAttrService to serviceRef,
                kSecAttrAccount to accountRef,
                *extra,
                block = block,
            )
        } finally {
            CFRelease(serviceRef)
            CFRelease(accountRef)
        }
    }

    private companion object {
        const val ACCOUNT = "own-relay"
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun <T> withDictionary(
    vararg values: Pair<CFTypeRef?, CFTypeRef?>,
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
