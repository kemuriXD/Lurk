package io.github.kemurixd.lurk.core.storage

import co.touchlab.kermit.Logger
import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.common.LurkException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import platform.Security.errSecItemNotFound
import platform.Security.errSecSuccess

/**
 * [SecureStore] backed by the Keychain, one generic password per key under [service]. Items never leave the device,
 * neither through iCloud nor in a backup restored elsewhere, and can be read once it was unlocked after a restart.
 *
 * The Keychain outlives a deleted app, so the first run after an install clears what an earlier one left behind. Until
 * that has worked, [get] finds nothing and [put] fails.
 *
 * A read the system refuses, because the device is locked for example, gives null and keeps the item. A refused write
 * or removal throws a [LurkException]. Only the system's status code is ever logged or put in an exception.
 */
class KeychainSecureStore internal constructor(
    service: String,
    private val installMarker: InstallMarker,
    private val keychain: KeychainApi,
) : SecureStore {
    constructor(service: String, installMarker: InstallMarker) : this(service, installMarker, SystemKeychain)

    private val queries = KeychainQueries(service)
    private val lock = Mutex()
    private var installChecked = false

    override suspend fun get(key: String): String? =
        exclusive {
            if (clearOldInstall() != errSecSuccess) return@exclusive null
            val found = keychain.read(queries.reading(queries.item(key)))
            if (found.status != errSecSuccess && found.status != errSecItemNotFound) {
                log.w { "Keychain read failed (${found.status}); keeping the item" }
            }
            found.data?.toText()
        }

    override suspend fun put(
        key: String,
        value: String,
    ) = exclusive {
        requireSuccess("write", clearOldInstall())
        val item = queries.item(key)
        val content = queries.content(value)
        val updated = keychain.update(item, content)
        requireSuccess("write", if (updated == errSecItemNotFound) keychain.add(item + content) else updated)
    }

    override suspend fun remove(key: String) =
        exclusive {
            requireSuccess("removal", clearOldInstall())
            requireSuccess("removal", delete(queries.item(key)))
        }

    override suspend fun clear() =
        exclusive {
            requireSuccess("removal", clearOldInstall())
            requireSuccess("removal", delete(queries.all))
        }

    /**
     * Clears the items of an earlier install, once, and returns the status. Before the first unlock the user defaults
     * can look as empty as after an install, so nothing is deleted unless an item can really be read.
     */
    private fun clearOldInstall(): Int {
        if (installChecked) return errSecSuccess
        val status = if (installMarker.isFirstRun()) deleteOldItems() else errSecSuccess
        installChecked = status == errSecSuccess
        return status
    }

    private fun deleteOldItems(): Int {
        val readable = keychain.read(queries.reading(queries.all)).status
        val status = if (readable == errSecSuccess) delete(queries.all) else readable.unlessMissing()
        if (status == errSecSuccess) {
            installMarker.markRun()
        } else {
            log.w { "Keychain not cleared on the first run ($status); trying again on the next call" }
        }
        return status
    }

    private fun delete(query: Map<String, Any>): Int = keychain.delete(query).unlessMissing()

    private fun requireSuccess(
        action: String,
        status: Int,
    ) {
        if (status == errSecSuccess) return
        log.w { "Keychain $action failed ($status)" }
        throw LurkException(LurkError.Unexpected, IllegalStateException("Keychain $action failed ($status)"))
    }

    private suspend fun <T> exclusive(block: () -> T): T = withContext(Dispatchers.IO) { lock.withLock { block() } }

    private companion object {
        val log = Logger.withTag("SecureStore")
    }
}

private fun Int.unlessMissing(): Int = if (this == errSecItemNotFound) errSecSuccess else this
