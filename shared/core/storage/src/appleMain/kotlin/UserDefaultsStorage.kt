package io.github.kemurixd.lurk.core.storage

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.InterProcessCoordinator
import androidx.datastore.core.ReadScope
import androidx.datastore.core.Storage
import androidx.datastore.core.StorageConnection
import androidx.datastore.core.WriteScope
import androidx.datastore.core.createSingleProcessCoordinator
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.PreferencesSerializer
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okio.Buffer
import platform.Foundation.NSUserDefaults
import kotlin.io.encoding.Base64

/** Keeps DataStore preferences as one Base64 string under [key]. Meant for small data such as the settings. */
internal class UserDefaultsStorage(
    private val defaults: NSUserDefaults,
    private val key: String,
) : Storage<Preferences> {
    override fun createConnection(): StorageConnection<Preferences> = Connection()

    private inner class Connection : StorageConnection<Preferences> {
        private val writes = Mutex()

        override val coordinator: InterProcessCoordinator = createSingleProcessCoordinator(key)

        override suspend fun <R> readScope(block: suspend ReadScope<Preferences>.(locked: Boolean) -> R): R {
            val locked = writes.tryLock()
            try {
                return Scope().block(locked)
            } finally {
                if (locked) writes.unlock()
            }
        }

        override suspend fun writeScope(block: suspend WriteScope<Preferences>.() -> Unit) =
            writes.withLock { Scope().block() }

        override fun close() = Unit
    }

    private inner class Scope : WriteScope<Preferences> {
        override suspend fun readData(): Preferences {
            val stored = defaults.stringForKey(key) ?: return PreferencesSerializer.defaultValue
            val bytes =
                try {
                    Base64.decode(stored)
                } catch (e: IllegalArgumentException) {
                    throw CorruptionException("Stored settings are not Base64", e)
                }
            return PreferencesSerializer.readFrom(Buffer().write(bytes))
        }

        override suspend fun writeData(value: Preferences) {
            val buffer = Buffer()
            PreferencesSerializer.writeTo(value, buffer)
            defaults.setObject(Base64.encode(buffer.readByteArray()), forKey = key)
        }

        override fun close() = Unit
    }
}
