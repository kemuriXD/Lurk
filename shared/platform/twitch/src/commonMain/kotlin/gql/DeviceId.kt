package io.github.kemurixd.lurk.platform.twitch.gql

import co.touchlab.kermit.Logger
import io.github.kemurixd.lurk.core.storage.SecureStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.random.Random

private const val KEY = "twitch.deviceId"
private const val DISCOVERY_KEY = "twitch.discoveryDeviceId"
private const val ID_BYTES = 16
private const val BYTE_MASK = 0xFF
private const val HEX_RADIX = 16
private val log = Logger.withTag("DeviceId")
private val validId = Regex("[0-9a-f]{32}")

/**
 * The `X-Device-Id` Twitch's web client sends: 32 lowercase hex characters, made once and kept in [secure] under
 * [key]. The anonymous browse lists use their own ([forDiscovery]), so they can't be tied to signed-in requests.
 *
 * A store that refuses never fails a request: the ID then lasts until the app closes, and the next start reads or saves
 * one again. After a failed read nothing is written, as that could replace a saved ID.
 */
class DeviceId(
    private val secure: SecureStore,
    private val key: String = KEY,
) {
    private val lock = Mutex()
    private var cached: String? = null

    suspend fun get(): String =
        lock.withLock {
            cached ?: load().also { cached = it }
        }

    /** The platforms' stores throw exceptions of their own, so any but cancellation counts as a refusal. */
    private suspend fun load(): String {
        val fresh = random()
        return try {
            secure.get(key)?.takeIf { validId.matches(it) } ?: fresh.also { secure.put(key, it) }
        } catch (e: CancellationException) {
            throw e
        } catch (
            @Suppress("TooGenericExceptionCaught") e: Exception,
        ) {
            log.w { "no saved device ID, using one for this run: ${e::class.simpleName}" }
            fresh
        }
    }

    private fun random(): String =
        Random.nextBytes(ID_BYTES).joinToString("") {
            (it.toInt() and BYTE_MASK).toString(HEX_RADIX).padStart(2, '0')
        }

    companion object {
        /** The device ID of the anonymous browse-list requests, kept apart from the signed-in one. */
        fun forDiscovery(secure: SecureStore): DeviceId = DeviceId(secure, DISCOVERY_KEY)
    }
}
