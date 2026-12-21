package be.marche.travaux.ui.auth

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import be.marche.travaux.R
import be.marche.travaux.core.ApiFailure
import be.marche.travaux.core.searchKey
import be.marche.travaux.ui.common.Notice
import be.marche.travaux.ui.common.SubmitButton
import be.marche.travaux.ui.common.text
import be.marche.travaux.ui.form.search

@Composable
fun LoginScreen(sessionExpired: Boolean, viewModel: LoginViewModel = hiltViewModel()) {
    val state = viewModel.uiState

    LaunchedEffect(Unit) { viewModel.start() }
    BackHandler(enabled = state.step == LoginStep.PASSWORD || state.step == LoginStep.TWO_FACTOR) {
        if (state.step == LoginStep.TWO_FACTOR) viewModel.showPassword() else viewModel.showWorkerLogin()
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

                val isWorker = state.step == LoginStep.TEAM_CODE || state.step == LoginStep.WORKERS
                when (state.step) {
                    LoginStep.TEAM_CODE -> TeamCodeStep(state, viewModel)
                    LoginStep.WORKERS -> WorkersStep(state, viewModel)
                    LoginStep.PASSWORD -> PasswordStep(state, viewModel)
                    LoginStep.TWO_FACTOR -> TwoFactorStep(state, viewModel)
                }

                if (state.step != LoginStep.WORKERS) {
                    state.message()?.let { Notice(it) }
                    SubmitButton(
                        text = stringResource(R.string.login_submit),
                        loading = state.isLoading,
                        enabled = state.canSubmit,
                        onClick = viewModel::submit,
                    )
                }
                TextButton(
                    onClick = if (isWorker) viewModel::showPassword else viewModel::showWorkerLogin,
                    enabled = !state.isLoading,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .heightIn(min = 48.dp),
                ) {
                    Text(stringResource(if (isWorker) R.string.login_use_password else R.string.login_use_worker))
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
private fun TeamCodeStep(state: LoginUiState, viewModel: LoginViewModel) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    Heading(stringResource(R.string.login_team_title), stringResource(R.string.login_team_help))
    SecretField(
        value = state.teamCode,
        onValueChange = viewModel::onTeamCodeChange,
        label = stringResource(R.string.login_team_code),
        show = stringResource(R.string.login_show_code),
        hide = stringResource(R.string.login_hide_code),
        isError = state.rejection != null,
        onDone = viewModel::submit,
        modifier = Modifier.focusRequester(focus),
    )
}

/** The names of all the workers: each one taps their own. */
@Composable
private fun WorkersStep(state: LoginUiState, viewModel: LoginViewModel) {
    val keys = remember(state.workers) { state.workers.map { it to it.name.searchKey() } }
    val shown = remember(keys, state.search) { if (state.search.isBlank()) state.workers else search(keys, state.search) }

    Heading(stringResource(R.string.login_workers_title), stringResource(R.string.login_workers_help))
    if (state.workers.size > SEARCH_FROM) {
        OutlinedTextField(
            value = state.search,
            onValueChange = viewModel::onSearchChange,
            label = { Text(stringResource(R.string.login_workers_search)) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
            modifier = Modifier.fillMaxWidth(),
        )
    }
    state.message()?.let { message ->
        val canRetry = state.workers.isEmpty() && state.failure != null
        Notice(
            message,
            action = stringResource(R.string.action_retry).takeIf { canRetry },
            onAction = { viewModel.loadWorkers() },
        )
    }

    when {
        state.workers.isEmpty() && state.isLoading -> Box(
            Modifier
                .fillMaxWidth()
                .padding(32.dp),
            contentAlignment = Alignment.Center,
        ) { CircularProgressIndicator() }

        state.workers.isEmpty() && state.failure == null -> Hint(stringResource(R.string.login_workers_empty))

        state.workers.isNotEmpty() && shown.isEmpty() -> Hint(stringResource(R.string.login_workers_no_match))

        shown.isNotEmpty() -> Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column {
                shown.forEachIndexed { index, worker ->
                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    WorkerRow(
                        name = worker.name,
                        signingIn = state.pickedId == worker.id,
                        enabled = state.canPick,
                        onClick = { viewModel.pick(worker) },
                    )
                }
            }
        }
    }
}

@Composable
private fun WorkerRow(name: String, signingIn: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val signingInText = stringResource(R.string.login_signing_in)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .semantics(mergeDescendants = true) { if (signingIn) stateDescription = signingInText },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        if (signingIn) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun PasswordStep(state: LoginUiState, viewModel: LoginViewModel) {
    val focusManager = LocalFocusManager.current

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
    SecretField(
        value = state.password,
        onValueChange = viewModel::onPasswordChange,
        label = stringResource(R.string.login_password),
        show = stringResource(R.string.login_show_password),
        hide = stringResource(R.string.login_hide_password),
        isError = state.rejection != null,
        onDone = {
            focusManager.clearFocus()
            viewModel.submit()
        },
        modifier = Modifier.semantics { contentType = ContentType.Password },
    )
}

/** A hidden text, with a button to show it. */
@Composable
private fun SecretField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    show: String,
    hide: String,
    isError: Boolean,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        isError = isError,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(if (visible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, if (visible) hide else show)
            }
        },
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Password,
            autoCorrectEnabled = false,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
private fun TwoFactorStep(state: LoginUiState, viewModel: LoginViewModel) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    Heading(stringResource(R.string.login_code_title), stringResource(R.string.login_code_help))
    OutlinedTextField(
        value = state.twoFactorCode,
        onValueChange = viewModel::onTwoFactorChange,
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

/** Above this number of workers, a field helps to find a name. */
private const val SEARCH_FROM = 8
