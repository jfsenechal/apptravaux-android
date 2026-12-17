package be.marche.travaux.ui.auth

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import be.marche.travaux.R
import be.marche.travaux.core.ApiFailure
import be.marche.travaux.ui.common.Notice
import be.marche.travaux.ui.common.SubmitButton
import be.marche.travaux.ui.common.text

@Composable
fun LoginScreen(sessionExpired: Boolean, viewModel: LoginViewModel = hiltViewModel()) {
    val state = viewModel.uiState

    BackHandler(enabled = state.step != LoginStep.PIN) {
        viewModel.showStep(if (state.step == LoginStep.CODE) LoginStep.PASSWORD else LoginStep.PIN)
    }

    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Box(Modifier.safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier
                    .widthIn(max = 480.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                Text(
                    stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 24.dp, bottom = 16.dp),
                )
                if (sessionExpired) Notice(stringResource(R.string.error_session))

                when (state.step) {
                    LoginStep.PIN -> PinStep(state, viewModel)
                    LoginStep.PASSWORD -> PasswordStep(state, viewModel)
                    LoginStep.CODE -> CodeStep(state, viewModel)
                }

                state.message()?.let { Notice(it) }

                SubmitButton(
                    text = stringResource(R.string.login_submit),
                    loading = state.isLoading,
                    enabled = state.canSubmit,
                    onClick = viewModel::submit,
                )
                TextButton(
                    onClick = {
                        viewModel.showStep(if (state.step == LoginStep.PIN) LoginStep.PASSWORD else LoginStep.PIN)
                    },
                    enabled = !state.isLoading,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .heightIn(min = 48.dp),
                ) {
                    val label = if (state.step == LoginStep.PIN) R.string.login_use_password else R.string.login_use_pin
                    Text(stringResource(label))
                }
            }
        }
    }
}

@Composable
private fun LoginUiState.message(): String? = when {
    waitSeconds > 0 -> pluralStringResource(R.plurals.error_too_many, waitSeconds, waitSeconds)
    rejection != null -> rejection
    failure == ApiFailure.Forbidden -> stringResource(R.string.login_no_access)
    else -> failure?.text()
}

@Composable
private fun Heading(title: String, help: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.headlineMedium)
        Text(help, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun PinStep(state: LoginUiState, viewModel: LoginViewModel) {
    Heading(stringResource(R.string.login_pin_title), stringResource(R.string.login_pin_help))
    PinField(
        pin = state.pin,
        onPinChange = viewModel::onPinChange,
        onSubmit = viewModel::submit,
        isError = state.rejection != null,
    )
}

/** Eight boxes in two groups of four, to compare with the code on paper. */
@Composable
private fun PinField(pin: String, onPinChange: (String) -> Unit, onSubmit: () -> Unit, isError: Boolean) {
    val focus = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    val description = stringResource(R.string.login_pin_progress, pin.length)
    LaunchedEffect(Unit) { focus.requestFocus() }

    BasicTextField(
        // The cursor is always at the end: the boxes do not show it elsewhere.
        value = TextFieldValue(pin, TextRange(pin.length)),
        onValueChange = { onPinChange(it.text) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onSubmit() }),
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focus)
            .onFocusChanged { focused = it.isFocused }
            .semantics { contentDescription = description },
        decorationBox = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(PIN_LENGTH) { index ->
                    if (index == PIN_LENGTH / 2) Spacer(Modifier.width(6.dp))
                    val isNext = focused && index == pin.length
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(
                            width = if (isNext || isError) 2.dp else 1.dp,
                            color = when {
                                isError -> MaterialTheme.colorScheme.error
                                isNext -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.outline
                            },
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(56.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(pin.getOrNull(index)?.toString().orEmpty(), style = MaterialTheme.typography.headlineSmall)
                        }
                    }
                }
            }
        },
    )
}

@Composable
private fun PasswordStep(state: LoginUiState, viewModel: LoginViewModel) {
    val focusManager = LocalFocusManager.current
    var visible by remember { mutableStateOf(false) }

    Heading(stringResource(R.string.login_password_title), stringResource(R.string.login_password_help))
    OutlinedTextField(
        value = state.username,
        onValueChange = viewModel::onUsernameChange,
        label = { Text(stringResource(R.string.login_username)) },
        singleLine = true,
        isError = state.rejection != null,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Email,
            autoCorrectEnabled = false,
            imeAction = ImeAction.Next,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentType = ContentType.Username },
    )
    OutlinedTextField(
        value = state.password,
        onValueChange = viewModel::onPasswordChange,
        label = { Text(stringResource(R.string.login_password)) },
        singleLine = true,
        isError = state.rejection != null,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(
                    if (visible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    stringResource(if (visible) R.string.login_hide_password else R.string.login_show_password),
                )
            }
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = {
            focusManager.clearFocus()
            viewModel.submit()
        }),
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentType = ContentType.Password },
    )
}

@Composable
private fun CodeStep(state: LoginUiState, viewModel: LoginViewModel) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    Heading(stringResource(R.string.login_code_title), stringResource(R.string.login_code_help))
    OutlinedTextField(
        value = state.code,
        onValueChange = viewModel::onCodeChange,
        label = { Text(stringResource(R.string.login_code)) },
        singleLine = true,
        isError = state.rejection != null,
        textStyle = MaterialTheme.typography.headlineSmall,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { viewModel.submit() }),
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focus),
    )
}
