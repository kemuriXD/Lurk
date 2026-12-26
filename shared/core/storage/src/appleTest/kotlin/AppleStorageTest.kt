package io.github.kemurixd.lurk.core.storage

import io.github.kemurixd.lurk.core.common.DefaultDispatchers
import io.github.kemurixd.lurk.core.storage.db.LurkDatabase
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import okio.SYSTEM
import platform.Foundation.NSUserDefaults
import kotlin.experimental.ExperimentalNativeApi
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

private const val DB_NAME = "apple-storage-test.db"

@OptIn(ExperimentalNativeApi::class, ExperimentalForeignApi::class)
class AppleStorageTest {
    private val folder: Path = databaseFolder().toPath()
    private val fetchedAt = Instant.fromEpochMilliseconds(1_762_800_000_000)

    @BeforeTest
    @AfterTest
    fun removeEverything() {
        deleteDatabase()
        NSUserDefaults.standardUserDefaults.removeObjectForKey(SETTINGS_KEY)
    }

    private fun deleteDatabase() =
        FileSystem.SYSTEM
            .listOrNull(folder)
            .orEmpty()
            .filter { it.name.startsWith(DB_NAME) }
            .forEach { FileSystem.SYSTEM.delete(it) }

    /** Opens the database file, runs [block] on its cache and closes it again. */
    private fun <T> withCache(block: suspend (CacheStore) -> T): T {
        val driver = createAppleDriver(DB_NAME)
        return try {
            runBlocking { block(CacheStore(LurkDatabase(driver), DefaultDispatchers)) }
        } finally {
            driver.close()
        }
    }

    @Test
    fun databaseSurvivesReopening() {
        withCache { it.put("k", "v", fetchedAt) }

        assertEquals(CachedValue("v", fetchedAt), withCache { it.get("k") })
    }

    @Test
    fun databaseLivesWhereTheSystemAllowsIt() {
        withCache { it.put("k", "v", fetchedAt) }

        val parent = if (Platform.osFamily == OsFamily.TVOS) "Caches" else "Application Support"
        assertTrue(parent in folder.segments, "unexpected folder: $folder")
        assertTrue(FileSystem.SYSTEM.exists(folder / DB_NAME))
    }

    @Test
    fun aClearedDatabaseStartsEmptyAgain() {
        withCache { it.put("k", "v", fetchedAt) }
        deleteDatabase()

        assertNull(withCache { it.get("k") })
    }

    @Test
    fun settingsStartAtTheDefaults() =
        runBlocking {
            assertEquals(AppSettings(), SettingsStore(createAppleDataStore()).settings.first())
        }

    @Test
    fun settingsSurviveAFreshStore() =
        runBlocking {
            SettingsStore(createAppleDataStore()).update { it.copy(onboardingComplete = true) }

            assertEquals(
                AppSettings(onboardingComplete = true),
                SettingsStore(createAppleDataStore()).settings.first(),
            )
        }

    @Test
    fun settingsOutliveTheDatabaseFolder() =
        runBlocking {
            SettingsStore(createAppleDataStore()).update { it.copy(onboardingComplete = true) }
            FileSystem.SYSTEM.deleteRecursively(folder)

            assertTrue(SettingsStore(createAppleDataStore()).settings.first().onboardingComplete)
        }

    @Test
    fun unreadableSettingsReadAsTheDefaults() =
        runBlocking {
            NSUserDefaults.standardUserDefaults.setObject("not settings", forKey = SETTINGS_KEY)

            assertEquals(AppSettings(), SettingsStore(createAppleDataStore()).settings.first())
        }
}
