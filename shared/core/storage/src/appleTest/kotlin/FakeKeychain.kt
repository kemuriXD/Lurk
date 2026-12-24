package io.github.kemurixd.lurk.core.storage

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import platform.CoreFoundation.CFRetain
import platform.CoreFoundation.CFStringRef
import platform.Foundation.CFBridgingRelease
import platform.Foundation.NSData
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Security.errSecDuplicateItem
import platform.Security.errSecItemNotFound
import platform.Security.errSecSuccess
import platform.Security.kSecAttrAccessible
import platform.Security.kSecAttrAccount
import platform.Security.kSecAttrService
import platform.Security.kSecAttrSynchronizable
import platform.Security.kSecClass
import platform.Security.kSecClassGenericPassword
import platform.Security.kSecReturnData
import platform.Security.kSecValueData

internal const val SERVICE = "test.lurk"
internal const val KEY = "twitch.token"
internal const val VALUE = "s3cret-välue"

internal class FakeMarker(
    var firstRun: Boolean = false,
) : InstallMarker {
    override fun isFirstRun() = firstRun

    override fun markRun() {
        firstRun = false
    }
}

/** The text of one of the system's constants, looked up separately from the code under test. */
@OptIn(ExperimentalForeignApi::class)
internal fun constant(ref: CFStringRef?): String = CFBridgingRelease(CFRetain(ref)) as String

@OptIn(BetaInteropApi::class)
internal fun text(data: NSData?): String? =
    data?.let { NSString.create(data = it, encoding = NSUTF8StringEncoding).toString() }

/** Behaves like the system Keychain for generic passwords, and records every write. */
@OptIn(ExperimentalForeignApi::class)
internal class FakeKeychain : KeychainApi {
    private data class Id(
        val service: String,
        val account: String,
    )

    private val items = linkedMapOf<Id, Map<String, Any>>()

    /** The attributes of every add and update, in order. */
    val writes = mutableListOf<Map<String, Any>>()
    val calls = mutableListOf<String>()

    /** When set, the named call answers with this status and changes nothing. */
    val failures = mutableMapOf<String, Int>()

    fun stored(
        service: String,
        account: String,
    ): String? = text(items[Id(service, account)]?.get(constant(kSecValueData)) as NSData?)

    override fun add(attributes: Map<String, Any>): Int =
        answer("add") {
            writes += attributes
            val id = Id(attributes.getValue(service) as String, attributes.getValue(account) as String)
            if (id in items) {
                errSecDuplicateItem
            } else {
                items[id] = attributes
                errSecSuccess
            }
        }

    override fun update(
        query: Map<String, Any>,
        changes: Map<String, Any>,
    ): Int =
        answer("update") {
            writes += query + changes
            val found = matching(query)
            found.forEach { items[it] = items.getValue(it) + changes }
            found.status()
        }

    override fun read(query: Map<String, Any>): KeychainRead {
        var data: NSData? = null
        val status =
            answer("read") {
                check(query[constant(kSecReturnData)] == true) { "a read has to ask for the data" }
                val found = matching(query)
                data = found.firstOrNull()?.let { items.getValue(it)[constant(kSecValueData)] as NSData }
                found.status()
            }
        return KeychainRead(status, data)
    }

    override fun delete(query: Map<String, Any>): Int =
        answer("delete") {
            val found = matching(query)
            found.forEach { items.remove(it) }
            found.status()
        }

    private fun answer(
        call: String,
        block: () -> Int,
    ): Int {
        calls += call
        return failures[call] ?: block()
    }

    private fun matching(query: Map<String, Any>): List<Id> {
        check(query[constant(kSecClass)] == constant(kSecClassGenericPassword)) { "unexpected class" }
        return items.keys.filter {
            (query[service] == null || query[service] == it.service) &&
                (query[account] == null || query[account] == it.account)
        }
    }

    private fun List<Id>.status() = if (isEmpty()) errSecItemNotFound else errSecSuccess

    private companion object {
        val service = constant(kSecAttrService)
        val account = constant(kSecAttrAccount)
    }
}

/** What a write says about where the item may live. */
@OptIn(ExperimentalForeignApi::class)
internal fun Map<String, Any>.protection(): Pair<Any?, Any?> =
    this[constant(kSecAttrAccessible)] to this[constant(kSecAttrSynchronizable)]
