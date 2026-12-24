package io.github.kemurixd.lurk.core.storage

import co.touchlab.kermit.LogWriter
import co.touchlab.kermit.Logger
import co.touchlab.kermit.Severity
import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.common.LurkException
import kotlinx.coroutines.test.runTest
import platform.Security.errSecInteractionNotAllowed
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class KeychainFailureTest {
    private val keychain = FakeKeychain()
    private val marker = FakeMarker()

    private fun store() = KeychainSecureStore(SERVICE, marker, keychain)

    @Test
    fun aLockedDeviceReadsAsNothingButKeepsTheItem() =
        runTest {
            store().put(KEY, VALUE)
            keychain.calls.clear()
            keychain.failures["read"] = errSecInteractionNotAllowed

            assertNull(store().get(KEY))

            assertEquals(listOf("read"), keychain.calls)
            keychain.failures.clear()
            assertEquals(VALUE, store().get(KEY))
        }

    /** Before the first unlock the user defaults can look empty too, which reads as a first run. */
    @Test
    fun aLockedDeviceIsNeverClearedAsAFirstRun() =
        runTest {
            store().put(KEY, VALUE)
            marker.firstRun = true
            keychain.failures["read"] = errSecInteractionNotAllowed
            val store = store()

            assertNull(store.get(KEY))
            assertFailsWith<LurkException> { store.put(KEY, "new") }

            assertEquals(VALUE, keychain.stored(SERVICE, KEY))
            assertTrue(marker.firstRun)

            keychain.failures.clear()
            marker.firstRun = false
            assertEquals(VALUE, store.get(KEY))
        }

    @Test
    fun oldItemsStayHiddenWhenTheyCannotBeCleared() =
        runTest {
            store().put(KEY, "left behind")
            marker.firstRun = true
            keychain.failures["delete"] = errSecInteractionNotAllowed

            assertNull(store().get(KEY))
            assertTrue(marker.firstRun)

            keychain.failures.clear()
            assertNull(store().get(KEY))
            assertNull(keychain.stored(SERVICE, KEY))
        }

    @Test
    fun failedWritesAreReported() =
        runTest {
            store().put(KEY, VALUE)
            listOf("update", "delete").forEach { keychain.failures[it] = errSecInteractionNotAllowed }

            val errors =
                listOf(
                    assertFailsWith<LurkException> { store().put(KEY, "new") },
                    assertFailsWith<LurkException> { store().remove(KEY) },
                    assertFailsWith<LurkException> { store().clear() },
                )

            assertTrue(errors.all { it.error == LurkError.Unexpected })
            assertEquals(VALUE, keychain.stored(SERVICE, KEY))
        }

    @Test
    fun failuresNeverNameTheKeyOrTheValue() =
        runTest {
            val logged = mutableListOf<String>()
            val writers = Logger.config.logWriterList
            Logger.setLogWriters(
                object : LogWriter() {
                    override fun log(
                        severity: Severity,
                        message: String,
                        tag: String,
                        throwable: Throwable?,
                    ) {
                        logged += "$tag $message ${throwable?.stackTraceToString()}"
                    }
                },
            )
            try {
                listOf("read", "update", "delete").forEach { keychain.failures[it] = errSecInteractionNotAllowed }
                store().get(KEY)
                logged += assertFailsWith<LurkException> { store().put(KEY, VALUE) }.stackTraceToString()
                logged += assertFailsWith<LurkException> { store().remove(KEY) }.stackTraceToString()
            } finally {
                Logger.setLogWriters(writers)
            }

            assertTrue(logged.isNotEmpty())
            assertTrue(logged.any { "$errSecInteractionNotAllowed" in it }, "the status helps to find the cause")
            logged.forEach { line ->
                assertFalse(KEY in line, line)
                assertFalse(VALUE in line, line)
            }
        }
}
