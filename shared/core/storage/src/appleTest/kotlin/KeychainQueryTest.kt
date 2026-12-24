package io.github.kemurixd.lurk.core.storage

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.test.runTest
import platform.Foundation.NSUserDefaults
import platform.Security.kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalForeignApi::class)
class KeychainQueryTest {
    private val keychain = FakeKeychain()
    private val marker = FakeMarker()

    private fun store(service: String = SERVICE) = KeychainSecureStore(service, marker, keychain)

    @Test
    fun itemsStayOnThisDevice() =
        runTest {
            store().put(KEY, "first")
            store().put(KEY, "second")

            assertTrue(keychain.writes.size >= 2)
            val expected = constant(kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly) to false
            keychain.writes.forEach { assertEquals<Pair<Any?, Any?>>(expected, it.protection()) }
        }

    @Test
    fun putThenGetReturnsTheValue() =
        runTest {
            store().put(KEY, VALUE)

            assertEquals(VALUE, store().get(KEY))
            assertNull(store().get("kick.token"))
        }

    @Test
    fun firstRunClearsOldItems() =
        runTest {
            store().put(KEY, "left behind")
            marker.firstRun = true

            assertNull(store().get(KEY))

            assertNull(keychain.stored(SERVICE, KEY))
            assertFalse(marker.firstRun)
        }

    @Test
    fun firstRunKeepsWhatIsStoredAfterwards() =
        runTest {
            store().put(KEY, "left behind")
            marker.firstRun = true

            store().put(KEY, "new")

            assertEquals("new", store().get(KEY))
        }

    @Test
    fun putReplacesExistingValue() =
        runTest {
            val store = store()
            store.put(KEY, "first")
            store.put(KEY, "second")

            assertEquals("second", store.get(KEY))
        }

    @Test
    fun removeMissingKeyIsFine() =
        runTest {
            store().put(KEY, VALUE)

            store().remove("kick.token")

            assertEquals(VALUE, store().get(KEY))
        }

    @Test
    fun removeForgetsOnlyThatKey() =
        runTest {
            store().put(KEY, VALUE)
            store().put("kick.token", "other")

            store().remove(KEY)

            assertNull(store().get(KEY))
            assertEquals("other", store().get("kick.token"))
        }

    @Test
    fun clearOnlyTouchesOwnService() =
        runTest {
            store().put(KEY, VALUE)
            store("someone.else").put(KEY, "theirs")

            store().clear()
            store().clear()

            assertNull(store().get(KEY))
            assertEquals("theirs", store("someone.else").get(KEY))
        }

    @Test
    fun theInstallMarkerIsKeptInTheUserDefaults() {
        val suite = "install-marker-test"
        val defaults = NSUserDefaults(suiteName = suite)
        defaults.removePersistentDomainForName(suite)
        try {
            assertTrue(UserDefaultsInstallMarker(defaults).isFirstRun())

            UserDefaultsInstallMarker(defaults).markRun()

            assertFalse(UserDefaultsInstallMarker(defaults).isFirstRun())
        } finally {
            defaults.removePersistentDomainForName(suite)
        }
    }
}
