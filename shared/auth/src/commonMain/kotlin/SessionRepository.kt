package io.github.kemurixd.lurk.auth

import co.touchlab.kermit.Logger
import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.common.LurkException
import io.github.kemurixd.lurk.core.common.Outcome
import io.github.kemurixd.lurk.core.model.Account
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.core.storage.SecureStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private val log = Logger.withTag("Session")

/**
 * Keeps one signed-in session per platform. The token and the account (as JSON) live in [SecureStore] under
 * `<platform.id>.token` and `<platform.id>.account` (see [SessionVault]).
 *
 * Profile checks for a platform run one at a time under that platform's lock. Each finished check bumps a generation
 * counter, so callers that were already waiting when a check started reuse its result instead of running another.
 */
class SessionRepository(
    secure: SecureStore,
    fetchers: List<ProfileFetcher>,
    private val scope: CoroutineScope,
) {
    private class Session {
        val state = MutableStateFlow<AccountState>(AccountState.SignedOut)
        val lock = Mutex()
        val generation = MutableStateFlow(0L)
    }

    private val vault = SessionVault(secure)
    private val fetchers = fetchers.associateBy { it.platform }
    private val sessions = Platform.entries.associateWith { Session() }

    fun state(platform: Platform): StateFlow<AccountState> = session(platform).state.asStateFlow()

    /**
     * Publishes the cached account of every platform that has a stored token, then validates each token on the app
     * scope. A rejected token gives [AccountState.Expired]; an offline or slow check keeps the cached state.
     */
    suspend fun restore() {
        for (platform in Platform.entries) {
            if (vault.token(platform) == null) continue
            val session = session(platform)
            vault.account(platform)?.let { session.state.value = AccountState.SignedIn(it) }
            val seen = session.generation.value
            scope.launch { checkOnce(platform, seen) }
        }
    }

    /**
     * Signs in with the session cookie from the login page. Nothing is stored unless the profile check succeeds. Once
     * it has, the token, the account and the state are written together and cancellation waits for them, so a
     * cancelled sign-in leaves the whole session or none of it.
     */
    suspend fun signIn(
        platform: Platform,
        cookieValue: String,
    ): Outcome<Account> {
        val fetcher = fetchers[platform] ?: return Outcome.Failure(LurkError.Unsupported)
        val token = LoginSpec.forPlatform(platform).tokenFrom(cookieValue)
        val session = session(platform)
        return session.lock.withLock {
            val result = fetcher.profile(token)
            if (result is Outcome.Success) {
                withContext(NonCancellable) {
                    vault.putToken(platform, token)
                    vault.putAccount(platform, result.value)
                    session.state.value = AccountState.SignedIn(result.value)
                }
            }
            result
        }
    }

    /**
     * Removes the token and the account and marks the platform signed out. Once it has the lock, cancellation waits for
     * all three, as in [signIn], so a sign-out cut short never leaves the account behind or a removed token marked
     * signed in.
     *
     * Throws when the store refuses to remove the token; nothing has changed then. Without its token the session is
     * over, so an account that can't be removed doesn't undo the sign-out. The next sign-in writes over it.
     */
    suspend fun signOut(platform: Platform) {
        val session = session(platform)
        session.lock.withLock {
            withContext(NonCancellable) {
                vault.removeToken(platform)
                session.state.value = AccountState.SignedOut
                try {
                    vault.removeAccount(platform)
                } catch (e: LurkException) {
                    log.w { "account of ${platform.id} left behind after sign-out: ${e.error}" }
                }
            }
        }
    }

    /** The session token, or null unless the platform is [AccountState.SignedIn]. */
    suspend fun token(platform: Platform): String? =
        if (session(platform).state.value is AccountState.SignedIn) vault.token(platform) else null

    /**
     * How many profile checks for [platform] have finished. A caller reads it before [token] and hands it to
     * [reportUnauthorized], so a 401 that lands after a check already finished doesn't start another one.
     */
    fun checksFinished(platform: Platform): Long = session(platform).generation.value

    /**
     * Called when a request came back 401. Re-checks the token once; callers that arrive while a check is pending wait
     * for it and share its result. Only a rejected token moves the state to [AccountState.Expired].
     *
     * Nothing is checked when the platform is no longer signed in, when [usedToken] is no longer the stored token, or
     * when a check finished after the caller read its token ([checksSeen], from [checksFinished]; without it, the
     * count at this call).
     */
    suspend fun reportUnauthorized(
        platform: Platform,
        usedToken: String? = null,
        checksSeen: Long? = null,
    ) {
        val session = session(platform)
        val seen = checksSeen ?: session.generation.value
        if (session.state.value !is AccountState.SignedIn) return
        if (usedToken != null && usedToken != vault.token(platform)) return
        checkOnce(platform, seen)
    }

    private suspend fun checkOnce(
        platform: Platform,
        seen: Long,
    ) {
        val session = session(platform)
        session.lock.withLock {
            if (session.generation.value != seen) return
            try {
                validate(platform, session)
            } finally {
                session.generation.value = seen + 1
            }
        }
    }

    private suspend fun validate(
        platform: Platform,
        session: Session,
    ) {
        val fetcher = fetchers[platform] ?: return
        val token = vault.token(platform) ?: return
        when (val result = fetcher.profile(token)) {
            is Outcome.Success -> {
                vault.putAccount(platform, result.value)
                session.state.value = AccountState.SignedIn(result.value)
            }

            is Outcome.Failure -> {
                if (result.error == LurkError.AuthExpired) markExpired(session)
            }
        }
    }

    private fun markExpired(session: Session) {
        val account =
            when (val current = session.state.value) {
                is AccountState.SignedIn -> current.account
                is AccountState.Expired -> current.account
                AccountState.SignedOut -> return
            }
        session.state.value = AccountState.Expired(account)
    }

    private fun session(platform: Platform): Session = sessions.getValue(platform)
}
