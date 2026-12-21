package be.marche.travaux.data.auth

import android.content.Context
import androidx.core.content.edit
import be.marche.travaux.data.remote.TokenSource
import be.marche.travaux.data.remote.dto.Account
import be.marche.travaux.data.remote.dto.Session
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

sealed interface AuthState {
    /** [expired] when the server refused the token, as opposed to a sign-out or a first start. */
    data class SignedOut(val expired: Boolean = false) : AuthState
    data class SignedIn(val session: Session) : AuthState
}

/**
 * The session, in memory and in the private storage of the app (excluded from the backups).
 * The team code and the password are never stored.
 */
@Singleton
class SessionManager @Inject constructor(
    @ApplicationContext context: Context,
    private val json: Json,
) : TokenSource {

    private val preferences = context.getSharedPreferences("session", Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(restore())
    val state: StateFlow<AuthState> = _state.asStateFlow()

    override val token: String?
        get() = (_state.value as? AuthState.SignedIn)?.session?.token

    fun signIn(session: Session) = save(session)

    @Synchronized
    fun updateAccount(token: String, account: Account) {
        if (token == this.token) save(Session(token, account))
    }

    fun signOut() = clear(expired = false)

    /** Ignores the late answer to a request sent with a previous token. */
    @Synchronized
    override fun onTokenRejected(token: String) {
        if (token == this.token) clear(expired = true)
    }

    @Synchronized
    private fun save(session: Session) {
        preferences.edit { putString(KEY, json.encodeToString(session)) }
        _state.value = AuthState.SignedIn(session)
    }

    @Synchronized
    private fun clear(expired: Boolean) {
        preferences.edit { remove(KEY) }
        _state.value = AuthState.SignedOut(expired)
    }

    private fun restore(): AuthState {
        val stored = preferences.getString(KEY, null) ?: return AuthState.SignedOut()
        return runCatching { AuthState.SignedIn(json.decodeFromString<Session>(stored)) }
            .getOrDefault(AuthState.SignedOut())
    }

    private companion object {
        const val KEY = "session"
    }
}
