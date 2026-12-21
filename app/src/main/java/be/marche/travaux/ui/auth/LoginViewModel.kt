package be.marche.travaux.ui.auth

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import be.marche.travaux.core.ApiFailure
import be.marche.travaux.core.ApiResult
import be.marche.travaux.data.remote.dto.NamedRef
import be.marche.travaux.data.remote.dto.Session
import be.marche.travaux.data.repository.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

const val TWO_FACTOR_LENGTH = 6

enum class LoginStep {
    /** The code shared by all the workers. */
    TEAM_CODE,

    /** The worker taps their name. */
    WORKERS,
    PASSWORD,

    /** Second factor of a planner. */
    TWO_FACTOR,
}

data class LoginUiState(
    val step: LoginStep = LoginStep.TEAM_CODE,
    val teamCode: String = "",
    val workers: List<NamedRef> = emptyList(),
    val search: String = "",
    /** The worker being signed in. */
    val pickedId: Long? = null,
    val username: String = "",
    val password: String = "",
    val twoFactorCode: String = "",
    val isLoading: Boolean = false,
    /** Message of the server about what was typed. */
    val rejection: String? = null,
    val failure: ApiFailure? = null,
    /** Seconds before the server accepts another attempt. */
    val waitSeconds: Int = 0,
) {
    val canSubmit: Boolean
        get() = !isLoading && waitSeconds == 0 && when (step) {
            // An empty code would count as a failure for every phone on the same Wi-Fi.
            LoginStep.TEAM_CODE -> teamCode.isNotBlank()
            LoginStep.WORKERS -> false
            LoginStep.PASSWORD -> username.isNotBlank() && password.isNotEmpty()
            LoginStep.TWO_FACTOR -> twoFactorCode.length == TWO_FACTOR_LENGTH
        }

    val canPick: Boolean get() = !isLoading && waitSeconds == 0
}

@HiltViewModel
class LoginViewModel @Inject constructor(private val auth: AuthRepository) : ViewModel() {

    /** Compose state, not a flow: a text field must get back what is typed at once, or fast typing is scrambled. */
    var uiState by mutableStateOf(LoginUiState())
        private set

    /** The view model outlives the login screen: [start] prepares each new display of it. */
    private var started = false

    private inline fun update(change: (LoginUiState) -> LoginUiState) {
        uiState = change(uiState)
    }

    /** After a change of worker, the team code is still known: go straight to the names. */
    fun start() {
        if (started) return
        started = true
        if (auth.knowsWorkerCode) {
            uiState = LoginUiState(step = LoginStep.WORKERS)
            loadWorkers()
        }
    }

    fun onTeamCodeChange(value: String) = edit { it.copy(teamCode = value) }

    fun onSearchChange(value: String) = update { it.copy(search = value) }

    fun onUsernameChange(value: String) = edit { it.copy(username = value) }

    fun onPasswordChange(value: String) = edit { it.copy(password = value) }

    fun onTwoFactorChange(value: String) =
        edit { it.copy(twoFactorCode = value.filter { c -> c in '0'..'9' }.take(TWO_FACTOR_LENGTH)) }

    /** The workers' login, with the names if the team code is known. */
    fun showWorkerLogin() {
        if (uiState.isLoading) return
        if (auth.knowsWorkerCode) {
            uiState = LoginUiState(step = LoginStep.WORKERS, waitSeconds = uiState.waitSeconds)
            loadWorkers()
        } else {
            showTeamCode()
        }
    }

    /** Forgets the team code, for example when it changed. */
    fun showTeamCode() {
        if (uiState.isLoading) return
        auth.forgetWorkerCode()
        uiState = LoginUiState(step = LoginStep.TEAM_CODE, waitSeconds = uiState.waitSeconds)
    }

    fun showPassword() = edit {
        it.copy(step = LoginStep.PASSWORD, password = "", twoFactorCode = "", teamCode = "", workers = emptyList())
    }

    /** [notice]: a message of the server that stays above the new list. */
    fun loadWorkers(notice: String? = null) {
        if (uiState.isLoading) return
        update { it.copy(isLoading = true, rejection = notice, failure = null) }
        viewModelScope.launch {
            when (val result = auth.workers()) {
                is ApiResult.Success -> update { it.copy(isLoading = false, workers = result.data) }
                is ApiResult.Failure -> onFailure(LoginStep.WORKERS, result.error)
            }
        }
    }

    fun pick(worker: NamedRef) {
        if (!uiState.canPick) return
        update { it.copy(isLoading = true, pickedId = worker.id, rejection = null, failure = null) }
        viewModelScope.launch {
            when (val result = auth.loginAsWorker(worker.id)) {
                is ApiResult.Success -> signedIn()
                is ApiResult.Failure -> {
                    update { it.copy(pickedId = null) }
                    val invalid = result.error as? ApiFailure.Invalid
                    if (invalid?.has("employee_id") == true) {
                        // The worker was removed in the meantime.
                        update { it.copy(isLoading = false) }
                        loadWorkers(notice = invalid.first("employee_id"))
                    } else {
                        onFailure(LoginStep.WORKERS, result.error)
                    }
                }
            }
        }
    }

    fun submit() {
        val state = uiState
        if (!state.canSubmit) return
        update { it.copy(isLoading = true, rejection = null, failure = null) }
        viewModelScope.launch {
            when (state.step) {
                LoginStep.TEAM_CODE -> when (val result = auth.workers(state.teamCode.trim())) {
                    // The code is now in the repository only.
                    is ApiResult.Success -> update {
                        it.copy(isLoading = false, step = LoginStep.WORKERS, teamCode = "", workers = result.data)
                    }
                    is ApiResult.Failure -> onFailure(state.step, result.error)
                }

                LoginStep.WORKERS -> Unit

                LoginStep.PASSWORD, LoginStep.TWO_FACTOR -> {
                    val code = state.twoFactorCode.takeIf { state.step == LoginStep.TWO_FACTOR }
                    when (val result = auth.loginWithPassword(state.username.trim(), state.password, code)) {
                        is ApiResult.Success<Session> -> signedIn()
                        is ApiResult.Failure -> onFailure(state.step, result.error)
                    }
                }
            }
        }
    }

    /** The password is not kept; the team code stays in the repository for the next worker. */
    private fun signedIn() {
        uiState = LoginUiState()
        started = false
    }

    private fun onFailure(step: LoginStep, failure: ApiFailure) {
        if (failure is ApiFailure.TooManyAttempts) {
            update { it.copy(isLoading = false) }
            countDown(failure.retryAfterSeconds)
            return
        }
        val invalid = failure as? ApiFailure.Invalid
        update {
            when {
                // The team code changed on the server, or was forgotten: type it again.
                step == LoginStep.WORKERS && invalid?.has("code") == true -> LoginUiState(
                    step = LoginStep.TEAM_CODE,
                    rejection = invalid.first("code"),
                )

                // The password is right, the account is protected by a second factor.
                step == LoginStep.PASSWORD && invalid?.has("code") == true ->
                    it.copy(isLoading = false, step = LoginStep.TWO_FACTOR)

                step == LoginStep.TWO_FACTOR && invalid?.has("username") == true -> it.copy(
                    isLoading = false,
                    step = LoginStep.PASSWORD,
                    twoFactorCode = "",
                    rejection = invalid.first("username"),
                )

                else -> {
                    val field = when (step) {
                        LoginStep.TEAM_CODE, LoginStep.TWO_FACTOR -> "code"
                        LoginStep.WORKERS -> null
                        LoginStep.PASSWORD -> "username"
                    }
                    val rejection = field?.let { name -> invalid?.first(name) }
                    it.copy(
                        isLoading = false,
                        twoFactorCode = "",
                        rejection = rejection,
                        failure = failure.takeIf { rejection == null },
                    )
                }
            }
        }
    }

    private fun countDown(seconds: Int) {
        viewModelScope.launch {
            for (left in seconds downTo 0) {
                update { it.copy(waitSeconds = left) }
                if (left > 0) delay(1_000)
            }
        }
    }

    private fun edit(change: (LoginUiState) -> LoginUiState) =
        update { if (it.isLoading) it else change(it).copy(rejection = null, failure = null) }
}
