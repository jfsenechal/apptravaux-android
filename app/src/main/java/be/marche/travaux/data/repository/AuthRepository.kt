package be.marche.travaux.data.repository

import android.os.Build
import be.marche.travaux.core.ApiFailure
import be.marche.travaux.core.ApiResult
import be.marche.travaux.data.auth.AuthState
import be.marche.travaux.data.auth.SessionManager
import be.marche.travaux.data.remote.TaskApi
import be.marche.travaux.data.remote.dto.NamedRef
import be.marche.travaux.data.remote.dto.PasswordLogin
import be.marche.travaux.data.remote.dto.Session
import be.marche.travaux.data.remote.dto.WorkerCode
import be.marche.travaux.data.remote.dto.WorkerLogin
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AuthRepository @Inject constructor(
    private val api: TaskApi,
    private val sessions: SessionManager,
    private val tasks: TaskRepository,
    private val interventions: InterventionRepository,
) {
    val state: StateFlow<AuthState> = sessions.state

    /**
     * The code shared by all the workers, once the server accepted it. Kept in memory only, never on
     * disk (API.md), so that another worker can pick their name on this phone without typing it again.
     */
    @Volatile
    private var workerCode: String? = null

    val knowsWorkerCode: Boolean get() = workerCode != null

    /** The list of workers, and remembers [code] if the server accepts it. */
    suspend fun workers(code: String): ApiResult<List<NamedRef>> {
        val result = safeApiCall { api.workers(WorkerCode(code)).data }
        when {
            result is ApiResult.Success -> workerCode = code
            result.rejectsCode() -> workerCode = null
        }
        return result
    }

    /** The list of workers with the code already accepted. */
    suspend fun workers(): ApiResult<List<NamedRef>> {
        val code = workerCode ?: return codeRequired()
        return workers(code)
    }

    suspend fun loginAsWorker(employeeId: Long): ApiResult<Session> {
        val code = workerCode ?: return codeRequired()
        val result = login { api.loginAsWorker(WorkerLogin(code, employeeId, Build.MODEL)) }
        if (result.rejectsCode()) workerCode = null
        return result
    }

    fun forgetWorkerCode() {
        workerCode = null
    }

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
        forgetWorkerCode()
        endSession()
    }

    /** Signs the worker out but keeps the team code, so that the next one only picks their name. */
    suspend fun switchWorker() = endSession()

    private suspend fun endSession() {
        safeApiCall { api.logout().throwIfFailed() }
        sessions.signOut()
        tasks.forget()
        interventions.forget()
    }

    private suspend fun login(block: suspend () -> Session): ApiResult<Session> {
        val result = safeApiCall(block)
        if (result is ApiResult.Success) {
            tasks.forget()
            interventions.forget()
            sessions.signIn(result.data)
        }
        return result
    }

    private fun ApiResult<*>.rejectsCode(): Boolean =
        ((this as? ApiResult.Failure)?.error as? ApiFailure.Invalid)?.has("code") == true

    /** The code was forgotten, for example when Android stopped the app: it must be typed again. */
    private fun codeRequired() = ApiResult.Failure(ApiFailure.Invalid(mapOf("code" to emptyList())))
}
