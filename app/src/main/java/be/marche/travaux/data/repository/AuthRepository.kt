package be.marche.travaux.data.repository

import android.os.Build
import be.marche.travaux.core.ApiResult
import be.marche.travaux.data.auth.AuthState
import be.marche.travaux.data.auth.SessionManager
import be.marche.travaux.data.remote.PlanningApi
import be.marche.travaux.data.remote.dto.PasswordLogin
import be.marche.travaux.data.remote.dto.PinLogin
import be.marche.travaux.data.remote.dto.Session
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AuthRepository @Inject constructor(
    private val api: PlanningApi,
    private val sessions: SessionManager,
    private val planning: PlanningRepository,
) {
    val state: StateFlow<AuthState> = sessions.state

    suspend fun loginWithPin(pin: String): ApiResult<Session> =
        login { api.loginWithPin(PinLogin(pin, Build.MODEL)) }

    suspend fun loginWithPassword(username: String, password: String, code: String?): ApiResult<Session> =
        login { api.loginWithPassword(PasswordLogin(username, password, Build.MODEL, code)) }

    /**
     * Checks that the token still works and updates the account. A refused token signs out through the
     * interceptor; without network, the stored account stays usable.
     */
    suspend fun checkSession() {
        val token = sessions.token ?: return
        val result = safeApiCall { api.me().data }
        if (result is ApiResult.Success) sessions.updateAccount(token, result.data)
    }

    /** Signs out of this phone even if the server cannot be told. */
    suspend fun logout() {
        safeApiCall { api.logout().throwIfFailed() }
        sessions.signOut()
        planning.forget()
    }

    private suspend fun login(block: suspend () -> Session): ApiResult<Session> {
        val result = safeApiCall(block)
        if (result is ApiResult.Success) {
            planning.forget()
            sessions.signIn(result.data)
        }
        return result
    }
}
