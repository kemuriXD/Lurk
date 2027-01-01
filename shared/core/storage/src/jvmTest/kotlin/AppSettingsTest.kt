package io.github.kemurixd.lurk.core.storage

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.kemurixd.lurk.core.model.ChatHighlight
import io.github.kemurixd.lurk.core.model.ChatPlace
import io.github.kemurixd.lurk.core.model.ChatSettings
import io.github.kemurixd.lurk.core.model.ChatSize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okio.Path.Companion.toOkioPath
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class AppSettingsTest {
    private val dir: File = createTempDirectory("app-settings").toFile()
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val dataStore =
        PreferenceDataStoreFactory.createWithPath(scope = scope) { File(dir, "settings.preferences_pb").toOkioPath() }

    @AfterTest
    fun cleanUp() {
        scope.cancel()
        dir.deleteRecursively()
    }

    /** Writes [json] the way an older build stored it, under the key `SettingsStore` reads. */
    private suspend fun storeRaw(json: String) {
        dataStore.edit { it[stringPreferencesKey("app_settings")] = json }
    }

    @Test
    fun oldJsonWithoutNewFieldsReadsDefaults() =
        runBlocking {
            storeRaw("""{"crashReportsOptIn":true,"onboardingComplete":true}""")

            val settings = SettingsStore(dataStore).settings.first()

            assertEquals(
                AppSettings(
                    crashReportsOptIn = true,
                    onboardingComplete = true,
                    followingFilter = PlatformFilterSetting.ALL,
                    followingSort = FollowingSortSetting.VIEWERS,
                    followingOfflineCollapsed = false,
                ),
                settings,
            )
        }

    @Test
    fun offlineFoldRoundTrips() =
        runBlocking {
            storeRaw("""{"followingSort":"NAME","followingOfflineCollapsed":true}""")

            val settings = SettingsStore(dataStore).settings.first()

            assertEquals(
                AppSettings(followingSort = FollowingSortSetting.NAME, followingOfflineCollapsed = true),
                settings,
            )
        }

    @Test
    fun unknownEnumValueFallsBackToItsDefaultAndKeepsTheRest() =
        runBlocking {
            storeRaw("""{"onboardingComplete":true,"followingFilter":"KICK","followingSort":"SOMETHING_NEW"}""")

            val settings = SettingsStore(dataStore).settings.first()

            assertEquals(
                AppSettings(
                    onboardingComplete = true,
                    followingFilter = PlatformFilterSetting.KICK,
                    followingSort = FollowingSortSetting.VIEWERS,
                ),
                settings,
            )
        }

    @Test
    fun oldJsonReadsPlaybackDefaults() =
        runBlocking {
            storeRaw("""{"crashReportsOptIn":true,"onboardingComplete":true,"followingSort":"NAME"}""")

            val settings = SettingsStore(dataStore).settings.first()

            assertEquals(QualitySetting.AUTO, settings.qualityWifi)
            assertEquals(QualitySetting.P480, settings.qualityMobile)
            assertEquals(true, settings.lowLatency)
            assertEquals(1.05f, settings.catchUpCap)
            assertEquals(1f, settings.defaultSpeed)
            assertEquals(BufferProfileSetting.BALANCED, settings.bufferProfile)
        }

    @Test
    fun automaticQualityOnMobileDataIsKeptWhenChosen() =
        runBlocking {
            val store = SettingsStore(dataStore)

            store.update { it.copy(qualityMobile = QualitySetting.AUTO) }

            assertEquals(QualitySetting.AUTO, store.settings.first().qualityMobile)
        }

    @Test
    fun aSavedQualityOnMobileDataStaysAsItWas() =
        runBlocking {
            storeRaw("""{"qualityMobile":"P720"}""")
            val store = SettingsStore(dataStore)
            assertEquals(QualitySetting.P720, store.settings.first().qualityMobile)

            // Still there after something else is saved.
            store.update { it.copy(onboardingComplete = true) }

            assertEquals(QualitySetting.P720, store.settings.first().qualityMobile)
        }

    @Test
    fun oldJsonReadsChatDefaults() =
        runBlocking {
            storeRaw("""{"onboardingComplete":true}""")
            val store = SettingsStore(dataStore)
            assertEquals(ChatSettings(), store.settings.first().chat)

            val chat =
                ChatSettings(textSize = ChatSize.LARGE, background = 40, docked = true, place = ChatPlace.FREE)
                    .withHighlight(ChatHighlight.RAIDS, false)
            store.update { it.copy(chat = chat) }
            assertEquals(AppSettings(onboardingComplete = true, chat = chat), store.settings.first())
        }

    @Test
    fun chatValuesOfALaterBuildDoNotResetTheRest() =
        runBlocking {
            storeRaw(
                """{"onboardingComplete":true,"chat":{"textSize":"HUGE","showTimes":true,"shape":"round",""" +
                    """"highlights":{"FIREWORKS":true,"RAIDS":false}}}""",
            )
            val settings = SettingsStore(dataStore).settings.first()
            assertEquals(true, settings.onboardingComplete)
            assertEquals(ChatSize.NORMAL, settings.chat.textSize)
            assertEquals(true, settings.chat.showTimes)
            assertEquals(false, settings.chat.isOn(ChatHighlight.RAIDS))
            assertEquals(true, settings.chat.isOn(ChatHighlight.BITS))
        }

    /** So that a build with another default doesn't change what was chosen, and does change what never was. */
    @Test
    fun aChoiceIsSavedEvenWhenItIsTheDefault() =
        runBlocking {
            val store = SettingsStore(dataStore)
            store.update { it.copy(qualityMobile = QualitySetting.AUTO, chat = it.chat.copy(showTimes = true)) }
            store.update { it.copy(qualityMobile = QualitySetting.P480, chat = it.chat.copy(showTimes = false)) }
            store.update { it.copy(chat = it.chat.withHighlight(ChatHighlight.BITS, true)) }
            assertEquals(
                """{"qualityMobile":"P480","chat":{"showTimes":false,"highlights":{"BITS":true}}}""",
                dataStore.data.first()[stringPreferencesKey("app_settings")],
            )
        }

    @Test
    fun playbackFieldsRoundTrip() =
        runBlocking {
            val custom =
                AppSettings(
                    qualityWifi = QualitySetting.P1080,
                    qualityMobile = QualitySetting.AUDIO_ONLY,
                    lowLatency = false,
                    catchUpCap = 1.1f,
                    defaultSpeed = 1.5f,
                    bufferProfile = BufferProfileSetting.LOW_LATENCY,
                )
            val store = SettingsStore(dataStore)

            store.update { custom }

            assertEquals(custom, store.settings.first())
        }
}
