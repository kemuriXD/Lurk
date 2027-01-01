package io.github.kemurixd.lurk.core.storage

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject

/**
 * [AppSettings] kept as one JSON value in Preferences DataStore. Missing or unreadable data reads as the defaults. Only
 * what somebody has changed is in it, so another default in a later build reaches everybody who never chose.
 */
class SettingsStore(
    private val dataStore: DataStore<Preferences>,
) {
    val settings: Flow<AppSettings> = dataStore.data.map { it.toSettings() }

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        dataStore.edit { prefs ->
            val before = prefs.toSettings()
            val after = json.encodeToJsonElement(transform(before)).jsonObject
            val chosen = prefs[KEY]?.let(::objectOrNull) ?: JsonObject(emptyMap())
            prefs[KEY] = after.onlyChosen(json.encodeToJsonElement(before).jsonObject, chosen).toString()
        }
    }

    suspend fun reset() {
        dataStore.edit { it.remove(KEY) }
    }

    private fun Preferences.toSettings(): AppSettings {
        val raw = this[KEY] ?: return AppSettings()
        return try {
            json.decodeFromString<AppSettings>(raw)
        } catch (_: SerializationException) {
            AppSettings()
        }
    }

    private fun objectOrNull(raw: String): JsonObject? =
        try {
            json.parseToJsonElement(raw) as? JsonObject
        } catch (_: SerializationException) {
            null
        }

    /** Leaves out what is still as it was [before] and has never been saved. */
    private fun JsonObject.onlyChosen(
        before: JsonObject,
        saved: JsonObject,
    ): JsonObject =
        buildJsonObject {
            for ((key, value) in this@onlyChosen) {
                val old = before[key]
                if (value is JsonObject && old is JsonObject) {
                    val inner = value.onlyChosen(old, saved[key] as? JsonObject ?: JsonObject(emptyMap()))
                    if (inner.isNotEmpty()) put(key, inner)
                } else if (key in saved || value != old) {
                    put(key, value)
                }
            }
        }

    private companion object {
        val KEY = stringPreferencesKey("app_settings")

        // An enum value this build doesn't know reads as that field's default instead of resetting every setting.
        val json =
            Json {
                ignoreUnknownKeys = true
                coerceInputValues = true
                encodeDefaults = true
            }
    }
}
