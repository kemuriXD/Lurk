package io.github.kemurixd.lurk.core.storage

import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.native.NativeSqliteDriver
import co.touchlab.sqliter.DatabaseConfiguration
import io.github.kemurixd.lurk.core.storage.db.LurkDatabase
import okio.FileSystem
import okio.Path.Companion.toPath
import okio.SYSTEM
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSUserDefaults
import platform.Foundation.NSUserDomainMask
import kotlin.experimental.ExperimentalNativeApi

internal const val SETTINGS_KEY = "lurk_settings"

/** A SQLite driver for the file [name], with the schema created. On Apple TV the system may delete the file. */
fun createAppleDriver(name: String): SqlDriver {
    val folder = databaseFolder()
    FileSystem.SYSTEM.createDirectories(folder.toPath())
    return NativeSqliteDriver(
        schema = LurkDatabase.Schema,
        name = name,
        onConfiguration = {
            it.copy(extendedConfig = DatabaseConfiguration.Extended(basePath = folder))
        },
    )
}

/** The settings store. It must outlive a cleared file system, so it is kept in the user defaults on both systems. */
fun createAppleDataStore(): DataStore<Preferences> =
    PreferenceDataStoreFactory.create(
        storage = UserDefaultsStorage(NSUserDefaults.standardUserDefaults, SETTINGS_KEY),
        corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
    )

/**
 * Application Support on iPhone. Apple TV apps may only write to Caches, which the system empties when it needs the
 * space, so nothing in the database may be the only copy.
 */
@OptIn(ExperimentalNativeApi::class)
internal fun databaseFolder(): String {
    val directory = if (Platform.osFamily == OsFamily.TVOS) NSCachesDirectory else NSApplicationSupportDirectory
    val parent = NSSearchPathForDirectoriesInDomains(directory, NSUserDomainMask, true).first() as String
    return "$parent/databases"
}
