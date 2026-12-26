package io.github.kemurixd.lurk.core.storage

import kotlinx.cinterop.ExperimentalForeignApi
import platform.CoreFoundation.CFBooleanGetTypeID
import platform.CoreFoundation.CFBooleanGetValue
import platform.CoreFoundation.CFBooleanRef
import platform.CoreFoundation.CFDictionaryGetCount
import platform.CoreFoundation.CFDictionaryGetValue
import platform.CoreFoundation.CFDictionaryRef
import platform.CoreFoundation.CFGetTypeID
import platform.CoreFoundation.CFStringRef
import platform.Security.kSecAttrSynchronizable
import platform.Security.kSecReturnData
import kotlin.test.Test
import kotlin.test.assertEquals

/** A test program has no Keychain of its own, so this checks what the system is given, not what it answers. */
@OptIn(ExperimentalForeignApi::class)
class SystemKeychainTest {
    private val queries = KeychainQueries("io.github.kemurixd.lurk.test")

    /** The system refuses a read whose flags are numbers. */
    @Test
    fun flagsReachTheSystemAsBooleans() {
        val query = queries.reading(queries.item("key"))
        query.asDictionary { dictionary ->
            assertEquals(query.size, CFDictionaryGetCount(dictionary).toInt())
            assertEquals(true, dictionary.flag(kSecReturnData))
            assertEquals(false, dictionary.flag(kSecAttrSynchronizable))
        }
    }

    private fun CFDictionaryRef?.flag(key: CFStringRef?): Boolean {
        val value = CFDictionaryGetValue(this, key)
        assertEquals(CFBooleanGetTypeID(), CFGetTypeID(value))
        @Suppress("UNCHECKED_CAST")
        return CFBooleanGetValue(value as CFBooleanRef?)
    }
}
