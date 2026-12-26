package io.github.kemurixd.lurk.apple

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import app.cash.sqldelight.db.SqlDriver
import io.github.kemurixd.lurk.core.network.AlwaysOnline
import io.github.kemurixd.lurk.core.network.ChallengeKind
import io.github.kemurixd.lurk.core.network.ChallengeResult
import io.github.kemurixd.lurk.core.network.ChallengeSolver
import io.github.kemurixd.lurk.core.network.NetworkStatus
import io.github.kemurixd.lurk.core.storage.KeychainSecureStore
import io.github.kemurixd.lurk.core.storage.SecureStore
import io.github.kemurixd.lurk.core.storage.UserDefaultsInstallMarker
import io.github.kemurixd.lurk.core.storage.createAppleDataStore
import io.github.kemurixd.lurk.core.storage.createAppleDriver
import io.github.kemurixd.lurk.feature.browse.RefreshStyle
import io.github.kemurixd.lurk.platform.api.StreamingPlatform
import kotlinx.coroutines.CoroutineScope
import org.koin.core.module.Module
import org.koin.core.qualifier.named
import org.koin.dsl.module
import org.koin.dsl.onClose

private const val DATABASE = "lurk.db"
private const val KEYCHAIN_SERVICE = "io.github.kemurixd.lurk"

/** What the shared modules need from the platform. */
internal fun appleModule(
    scope: CoroutineScope,
    secureStore: SecureStore?,
): Module =
    module {
        single(named("appScope")) { scope }
        single<SecureStore> { secureStore ?: KeychainSecureStore(KEYCHAIN_SERVICE, UserDefaultsInstallMarker()) }
        single<SqlDriver> { createAppleDriver(DATABASE) } onClose { it?.close() }
        single<DataStore<Preferences>> { createAppleDataStore(scope) }
        single<NetworkStatus> { AlwaysOnline }
        single<ChallengeSolver> { NoWebView }
        single { RefreshStyle.NEW_ORDER }
        single<List<StreamingPlatform>> { getAll() }
    }

/** Apple TV has no web view that could pass a check, so a blocked request fails at once. */
internal object NoWebView : ChallengeSolver {
    override suspend fun solve(
        kind: ChallengeKind,
        url: String,
    ): ChallengeResult = ChallengeResult.Failed
}
