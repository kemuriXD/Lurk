package io.github.kemurixd.lurk.core.storage

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSData
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.dataUsingEncoding
import platform.Security.kSecAttrAccessible
import platform.Security.kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
import platform.Security.kSecAttrAccount
import platform.Security.kSecAttrService
import platform.Security.kSecAttrSynchronizable
import platform.Security.kSecClass
import platform.Security.kSecClassGenericPassword
import platform.Security.kSecMatchLimit
import platform.Security.kSecMatchLimitOne
import platform.Security.kSecReturnData
import platform.Security.kSecValueData

/** Builds the maps for [KeychainApi]. All of them stay within [service] and leave items synced by iCloud alone. */
@OptIn(ExperimentalForeignApi::class)
internal class KeychainQueries(
    service: String,
) {
    /** Every item of the service. */
    val all: Map<String, Any> =
        mapOf(
            kSecClass.asText() to kSecClassGenericPassword.asText(),
            kSecAttrService.asText() to service,
            kSecAttrSynchronizable.asText() to false,
        )

    fun item(key: String): Map<String, Any> = all + (kSecAttrAccount.asText() to key)

    /** [query], asking for the data of one match. */
    fun reading(query: Map<String, Any>): Map<String, Any> =
        query +
            mapOf(
                kSecReturnData.asText() to true,
                kSecMatchLimit.asText() to kSecMatchLimitOne.asText(),
            )

    /** What a write sets: the value, and that it stays on this device and is readable after the first unlock. */
    fun content(value: String): Map<String, Any> =
        mapOf(
            kSecValueData.asText() to value.toData(),
            kSecAttrAccessible.asText() to kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly.asText(),
        )
}

@OptIn(BetaInteropApi::class)
private fun String.toData(): NSData =
    checkNotNull(NSString.create(string = this).dataUsingEncoding(NSUTF8StringEncoding, allowLossyConversion = true))

@OptIn(BetaInteropApi::class)
internal fun NSData.toText(): String? = NSString.create(data = this, encoding = NSUTF8StringEncoding)?.toString()
