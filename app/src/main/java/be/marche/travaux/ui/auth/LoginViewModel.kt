package be.marche.travaux.ui.auth

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import be.marche.travaux.core.ApiFailure
import be.marche.travaux.core.ApiResult
import be.marche.travaux.data.remote.dto.Session
import be.marche.travaux.data.repository.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

const val PIN_LENGTH = 8
const val CODE_LENGTH = 6

enum class LoginStep { PIN, PASSWORD, CODE }

data class LoginUiState(
    val step: LoginStep = LoginStep.PIN,
    val pin: String = "",
    val username: String = "",
    val password: String = "",
    val code: String = "",
    val isLoading: Boolean = false,
    /** Message of the server about what was typed. */
    val rejection: String? = null,
    val failure: ApiFailure? = null,
    /** Seconds before the server accepts another attempt. */
    val waitSeconds: Int = 0,
) {
    val canSubmit: Boolean
        get() = !isLoading && waitSeconds == 0 && when (step) {
            LoginStep.PIN -> pin.length == PIN_LENGTH
            LoginStep.PASSWORD -> username.isNotBlank() && password.isNotEmpty()
            LoginStep.CODE -> code.length == CODE_LENGTH
        }
}

@HiltViewModel
class LoginViewModel @Inject constructor(private val auth: AuthRepository) : ViewModel() {

    /** Compose state, not a flow: a text field must get back what is typed at once, or fast typing is scrambled. */
    var uiState by mutableStateOf(LoginUiState())
        private set

    private inline fun update(change: (LoginUiState) -> LoginUiState) {
        uiState = change(uiState)
    }

    fun onPinChange(value: String) = edit { it.copy(pin = value.digits(PIN_LENGTH)) }

    fun onUsernameChange(value: String) = edit { it.copy(username = value) }

    fun onPasswordChange(value: String) = edit { it.copy(password = value) }

    fun onCodeChange(value: String) = edit { it.copy(code = value.digits(CODE_LENGTH)) }

    fun showStep(step: LoginStep) = edit { it.copy(step = step, pin = "", password = "", code = "") }

    fun submit() {
        val state = uiState
        if (!state.canSubmit) return
        update { it.copy(isLoading = true, rejection = null, failure = null) }
        viewModelScope.launch {
            val result = when (state.step) {
                LoginStep.PIN -> auth.loginWithPin(state.pin)
                LoginStep.PASSWORD -> auth.loginWithPassword(state.username.trim(), state.password, code = null)
                LoginStep.CODE -> auth.loginWithPassword(state.username.trim(), state.password, state.code)
            }
            when (result) {
                // The view model outlives the login screen: do not keep the PIN or the password.
                is ApiResult.Success<Session> -> uiState = LoginUiState()
                is ApiResult.Failure -> onFailure(state.step, result.error)
            }
        }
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
                // The password is right, the account is protected by a second factor.
                step == LoginStep.PASSWORD && invalid?.has("code") == true ->
                    it.copy(isLoading = false, step = LoginStep.CODE)

                step == LoginStep.CODE && invalid?.has("username") == true ->
                    it.copy(isLoading = false, step = LoginStep.PASSWORD, code = "", rejection = invalid.first("username"))

                else -> {
                    val field = when (step) {
                        LoginStep.PIN -> "pin"
                        LoginStep.PASSWORD -> "username"
                        LoginStep.CODE -> "code"
                    }
                    val rejection = invalid?.first(field)
                    it.copy(
                        isLoading = false,
                        code = "",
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

    private fun String.digits(length: Int) = filter { it in '0'..'9' }.take(length)
}
