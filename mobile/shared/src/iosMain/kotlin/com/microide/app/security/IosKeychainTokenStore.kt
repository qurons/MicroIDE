@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)

package com.microide.app.security

import com.microide.core.common.security.AuthTokens
import com.microide.core.common.security.SecureTokenStore
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import platform.CoreFoundation.CFDictionaryAddValue
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFDictionaryRef
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFTypeRefVar
import platform.CoreFoundation.kCFAllocatorDefault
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
 * iOS Keychain-backed [SecureTokenStore] (MI-150 / MI-162 / P1-04, MASVS-STORAGE-1).
 *
 * Persists authentication tokens as a generic Keychain item scoped to this device only
 * (`kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly`, never backed up to iCloud). Tokens are never written
 * to `NSUserDefaults` or SQLite.
 *
 * Uses `kCFTypeDictionaryKeyCallBacks` and `kCFTypeDictionaryValueCallBacks` so Core Foundation retains
 * every inserted key/value until the dictionary itself is released — preventing dangling CF pointers.
 */
class IosKeychainTokenStore(
    private val service: String = "com.microide.auth",
    private val account: String = "tokens_v1",
) : SecureTokenStore {

    override fun read(): AuthTokens? = memScoped {
        val query = baseQuery(returnData = true)
        try {
            val result = alloc<CFTypeRefVar>()
            val status = SecItemCopyMatching(query, result.ptr)
            if (status != errSecSuccess || result.value == null) return null
            val data = CFBridgingRelease(result.value) as? NSData ?: return null
            val text = NSString.create(data = data, encoding = NSUTF8StringEncoding)?.toString() ?: return null
            val sep = text.indexOf('\n')
            if (sep <= 0) return null
            AuthTokens(text.substring(0, sep), text.substring(sep + 1))
        } finally {
            CFRelease(query)
        }
    }

    override fun save(tokens: AuthTokens) {
        clear()
        val payload = "${tokens.accessToken}\n${tokens.refreshToken}"
        @Suppress("CAST_NEVER_SUCCEEDS")
        val nsData = (payload as NSString).dataUsingEncoding(NSUTF8StringEncoding) ?: return
        val query = baseQuery(returnData = false)
        val retainedData = CFBridgingRetain(nsData)
        try {
            if (retainedData != null) {
                CFDictionaryAddValue(query, kSecValueData, retainedData)
            }
            CFDictionaryAddValue(query, kSecAttrAccessible, kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly)
            val status = SecItemAdd(query, null)
            check(status == errSecSuccess) { "iOS Keychain SecItemAdd failed with OSStatus=$status" }
        } finally {
            if (retainedData != null) CFRelease(retainedData)
            CFRelease(query)
        }
    }

    override fun clear() {
        val query = baseQuery(returnData = false)
        try {
            SecItemDelete(query)
        } finally {
            CFRelease(query)
        }
    }

    private fun baseQuery(returnData: Boolean): CFDictionaryRef {
        val dict = CFDictionaryCreateMutable(
            kCFAllocatorDefault,
            8,
            kCFTypeDictionaryKeyCallBacks.ptr,
            kCFTypeDictionaryValueCallBacks.ptr,
        )!!
        CFDictionaryAddValue(dict, kSecClass, kSecClassGenericPassword)
        val serviceRef = CFBridgingRetain(service)
        val accountRef = CFBridgingRetain(account)
        try {
            if (serviceRef != null) CFDictionaryAddValue(dict, kSecAttrService, serviceRef)
            if (accountRef != null) CFDictionaryAddValue(dict, kSecAttrAccount, accountRef)
            if (returnData) {
                CFDictionaryAddValue(dict, kSecReturnData, kCFBooleanTrue)
                CFDictionaryAddValue(dict, kSecMatchLimit, kSecMatchLimitOne)
            }
        } finally {
            // Safe to balance CFBridgingRetain here because dict holds its own strong references via kCFTypeDictionaryValueCallBacks
            if (serviceRef != null) CFRelease(serviceRef)
            if (accountRef != null) CFRelease(accountRef)
        }
        return dict
    }
}
