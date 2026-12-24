package io.github.kemurixd.lurk.core.storage

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFDictionaryRef
import platform.CoreFoundation.CFDictionarySetValue
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFRetain
import platform.CoreFoundation.CFStringRef
import platform.CoreFoundation.CFTypeRef
import platform.CoreFoundation.CFTypeRefVar
import platform.CoreFoundation.kCFBooleanFalse
import platform.CoreFoundation.kCFBooleanTrue
import platform.CoreFoundation.kCFTypeDictionaryKeyCallBacks
import platform.CoreFoundation.kCFTypeDictionaryValueCallBacks
import platform.Foundation.CFBridgingRelease
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSData
import platform.Security.SecItemAdd
import platform.Security.SecItemCopyMatching
import platform.Security.SecItemDelete
import platform.Security.SecItemUpdate

/** The system's answer to a read. [data] is only set when the item was found and could be read. */
internal class KeychainRead(
    val status: Int,
    val data: NSData?,
)

/** The four Keychain calls, with the system's own names and values in the maps. Each returns the system's status. */
internal interface KeychainApi {
    fun add(attributes: Map<String, Any>): Int

    fun update(
        query: Map<String, Any>,
        changes: Map<String, Any>,
    ): Int

    fun read(query: Map<String, Any>): KeychainRead

    fun delete(query: Map<String, Any>): Int
}

@OptIn(ExperimentalForeignApi::class)
internal object SystemKeychain : KeychainApi {
    override fun add(attributes: Map<String, Any>): Int = attributes.asDictionary { SecItemAdd(it, null) }

    override fun update(
        query: Map<String, Any>,
        changes: Map<String, Any>,
    ): Int = query.asDictionary { q -> changes.asDictionary { SecItemUpdate(q, it) } }

    override fun read(query: Map<String, Any>): KeychainRead =
        memScoped {
            val result = alloc<CFTypeRefVar>()
            val status = query.asDictionary { SecItemCopyMatching(it, result.ptr) }
            KeychainRead(status, CFBridgingRelease(result.value) as NSData?)
        }

    override fun delete(query: Map<String, Any>): Int = query.asDictionary { SecItemDelete(it) }
}

/**
 * Lends the map to [block] as a dictionary, which the system does not take ownership of. A Boolean becomes the system's
 * own true or false: left to bridging it would be a number, and the Keychain refuses those as flags.
 */
@OptIn(ExperimentalForeignApi::class)
internal fun <T> Map<String, Any>.asDictionary(block: (CFDictionaryRef?) -> T): T {
    val dictionary =
        CFDictionaryCreateMutable(null, 0, kCFTypeDictionaryKeyCallBacks.ptr, kCFTypeDictionaryValueCallBacks.ptr)
    return try {
        forEach { (key, value) ->
            val flag = (value as? Boolean)?.let { if (it) kCFBooleanTrue else kCFBooleanFalse }
            lend(key) { name ->
                if (flag != null) {
                    CFDictionarySetValue(dictionary, name, flag)
                } else {
                    lend(value) { CFDictionarySetValue(dictionary, name, it) }
                }
            }
        }
        block(dictionary)
    } finally {
        CFRelease(dictionary)
    }
}

/** Bridges [value] for the length of [block]. The dictionary keeps its own reference to what is put in it. */
@OptIn(ExperimentalForeignApi::class)
private fun lend(
    value: Any,
    block: (CFTypeRef?) -> Unit,
) {
    val reference = CFBridgingRetain(value)
    try {
        block(reference)
    } finally {
        CFRelease(reference)
    }
}

/** One of the system's constants as text. It is retained first, because bridging gives up one reference. */
@OptIn(ExperimentalForeignApi::class)
internal fun CFStringRef?.asText(): String = CFBridgingRelease(CFRetain(this)) as String
