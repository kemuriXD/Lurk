package io.github.kemurixd.lurk.feature.accounts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import io.github.kemurixd.lurk.auth.AccountState
import io.github.kemurixd.lurk.auth.SessionRepository
import io.github.kemurixd.lurk.core.common.DispatcherProvider
import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.common.LurkException
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.feature.common.AccountsState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val log = Logger.withTag("SignOut")

/**
 * The Accounts section of Settings: each platform's sign-in state, read from [AccountsState].
 *
 * Signing in only asks the screen to open the login ([AccountsEffect.OpenLogin]); the login screen does the rest.
 * Signing out asks first ([AccountsEffect.AskConfirmSignOut]) and acts on [AccountsIntent.ConfirmSignOut].
 * One that fails leaves the account signed in, with [AccountRow.signOutError] set until the user acts on it again.
 *
 * [effects] hands each effect to one collector, once. Call [onIntent] from the main thread.
 */
class AccountsViewModel(
    private val accounts: AccountsState,
    private val sessions: SessionRepository,
    private val dispatchers: DispatcherProvider,
) : ViewModel() {
    private val effectChannel = Channel<AccountsEffect>(Channel.BUFFERED)

    /** One-shot effects. Never replayed: a collector that returns sees only what is sent after it. */
    val effects: Flow<AccountsEffect> = effectChannel.receiveAsFlow()

    private val signOutErrors = MutableStateFlow<Map<Platform, LurkError>>(emptyMap())

    val state: StateFlow<AccountsUiState> =
        combine(accounts.states, signOutErrors, ::uiState).stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS, replayExpirationMillis = 0),
            initialValue = uiState(accounts.states.value, signOutErrors.value),
        )

    fun onIntent(intent: AccountsIntent) {
        when (intent) {
            is AccountsIntent.SignIn -> {
                signOutErrors.update { it - intent.platform }
                effectChannel.trySend(AccountsEffect.OpenLogin(intent.platform))
            }

            is AccountsIntent.SignOut -> {
                if (accounts.signedIn(intent.platform)) {
                    effectChannel.trySend(AccountsEffect.AskConfirmSignOut(intent.platform))
                }
            }

            is AccountsIntent.ConfirmSignOut -> {
                signOut(intent.platform)
            }
        }
    }

    private fun signOut(platform: Platform) {
        signOutErrors.update { it - platform }
        viewModelScope.launch {
            val error = withContext(dispatchers.io) { guardedSignOut(platform) } ?: return@launch
            signOutErrors.update { it + (platform to error) }
        }
    }

    /** Null when it worked. Any exception but cancellation becomes an error; only its class is logged. */
    private suspend fun guardedSignOut(platform: Platform): LurkError? =
        try {
            sessions.signOut(platform)
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: LurkException) {
            e.error
        } catch (
            @Suppress("TooGenericExceptionCaught") e: Exception,
        ) {
            log.w { "sign-out failed unexpectedly: ${e::class.simpleName}" }
            LurkError.Unexpected
        }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L

        fun uiState(
            states: Map<Platform, AccountState>,
            signOutErrors: Map<Platform, LurkError>,
        ): AccountsUiState =
            AccountsUiState(Platform.entries.map { AccountRow(it, states[it].toStatus(), signOutErrors[it]) })

        fun AccountState?.toStatus(): AccountStatus =
            when (this) {
                null, AccountState.SignedOut -> AccountStatus.SignedOut
                is AccountState.SignedIn -> AccountStatus.SignedIn(account.displayName, account.avatarUrl)
                is AccountState.Expired -> AccountStatus.Expired(account.displayName)
            }
    }
}
