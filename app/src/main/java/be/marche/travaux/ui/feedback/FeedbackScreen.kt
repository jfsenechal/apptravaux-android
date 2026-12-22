package be.marche.travaux.ui.feedback

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import be.marche.travaux.R
import be.marche.travaux.core.ApiFailure
import be.marche.travaux.core.formatDay
import be.marche.travaux.core.formatDuration
import be.marche.travaux.data.remote.dto.Task
import be.marche.travaux.ui.common.BackButton
import be.marche.travaux.ui.common.DateField
import be.marche.travaux.ui.common.FieldError
import be.marche.travaux.ui.common.LoadingBox
import be.marche.travaux.ui.common.MessageBox
import be.marche.travaux.ui.common.Notice
import be.marche.travaux.ui.common.SubmitButton
import be.marche.travaux.ui.common.WarningsDialog
import be.marche.travaux.ui.common.readableWidth
import be.marche.travaux.ui.common.text
import java.time.LocalDate

private val presets = listOf(30, 60, 120, 240, 480)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedbackScreen(onDone: () -> Unit, viewModel: FeedbackViewModel = hiltViewModel()) {
    val state = viewModel.uiState
    val context = LocalContext.current
    val sentMessage = stringResource(R.string.feedback_sent)

    LaunchedEffect(state.isSent) {
        if (state.isSent && state.warnings.isEmpty()) {
            Toast.makeText(context, sentMessage, Toast.LENGTH_SHORT).show()
            onDone()
        }
    }
    if (state.isSent && state.warnings.isNotEmpty()) WarningsDialog(state.warnings, onDismiss = onDone)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.feedback_title)) },
                navigationIcon = { BackButton(onDone) },
            )
        },
    ) { padding ->
        val entry = state.entry
        val failure = state.failure
        when {
            failure == ApiFailure.NotFound || failure == ApiFailure.Forbidden -> MessageBox(
                Icons.Filled.SearchOff,
                title = null,
                text = failure.text(),
                modifier = Modifier.padding(padding),
                action = stringResource(R.string.action_close),
                onAction = onDone,
            )

            entry != null -> Box(
                Modifier
                    .padding(padding)
                    .consumeWindowInsets(padding)
                    .imePadding()
                    .fillMaxSize(),
                contentAlignment = Alignment.TopCenter,
            ) { FeedbackForm(entry, state, viewModel) }

            failure != null -> MessageBox(
                Icons.Filled.CloudOff,
                title = null,
                text = failure.text(),
                modifier = Modifier.padding(padding),
                action = stringResource(R.string.action_retry),
                onAction = viewModel::load,
            )

            else -> LoadingBox(Modifier.padding(padding))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FeedbackForm(entry: Task, state: FeedbackUiState, viewModel: FeedbackViewModel) {
    val today = LocalDate.now()
    val attention = MaterialTheme.colorScheme.tertiaryContainer
    val invalid = state.failure as? ApiFailure.Invalid

    Column(
        Modifier
            .readableWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            entry.description,
            style = MaterialTheme.typography.titleLarge,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        entry.durationMinutes?.let { minutes ->
            val duration = formatDuration(minutes)
            Notice(
                entry.feedbackBy?.let { stringResource(R.string.feedback_replace_by, it.name, duration) }
                    ?: stringResource(R.string.feedback_replace, duration),
                container = attention,
            )
        }

        Text(
            stringResource(R.string.feedback_date),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(top = 8.dp),
        )
        DateField(
            date = state.date,
            onDateChange = viewModel::onDateChange,
            placeholder = stringResource(R.string.feedback_date_choose),
            latest = today,
        )
        val isFuture = state.date?.isAfter(today) == true
        when {
            isFuture && state.showErrors || invalid?.has("date") == true ->
                FieldError(stringResource(R.string.feedback_date_error))

            isFuture ->
                Notice(stringResource(R.string.feedback_date_future, entry.date.formatDay()), container = attention)

            state.date != null && state.date != entry.date ->
                Notice(stringResource(R.string.feedback_date_moved, state.date.formatDay()), container = attention)
        }

        Text(
            stringResource(R.string.feedback_duration),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(top = 8.dp),
        )
        val durationError = state.showErrors && state.duration == null || invalid?.has("duration_minutes") == true
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            NumberField(
                state.hours,
                viewModel::onHoursChange,
                stringResource(R.string.feedback_hours),
                durationError,
                ImeAction.Next,
                Modifier.weight(1f),
            )
            NumberField(
                state.minutes,
                viewModel::onMinutesChange,
                stringResource(R.string.feedback_minutes),
                durationError,
                ImeAction.Done,
                Modifier.weight(1f),
            )
        }
        if (durationError) FieldError(stringResource(R.string.feedback_duration_error))
        val focusManager = LocalFocusManager.current
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            presets.forEach { minutes ->
                FilterChip(
                    selected = state.duration == minutes,
                    onClick = {
                        // The chip fills the duration: the keyboard has nothing left to type.
                        focusManager.clearFocus()
                        viewModel.onPreset(minutes)
                    },
                    label = { Text(formatDuration(minutes), style = MaterialTheme.typography.titleSmall) },
                )
            }
        }

        Text(
            stringResource(R.string.feedback_comment),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(top = 8.dp),
        )
        CommentField(
            value = state.comment,
            onValueChange = viewModel::onCommentChange,
            onDictated = viewModel::onDictated,
            isError = invalid?.has("feedback_comment") == true,
        )
        if (invalid?.has("feedback_comment") == true) FieldError(stringResource(R.string.feedback_comment_error))

        if (state.failure != null && invalid == null) Notice(state.failure.text())
        SubmitButton(
            text = stringResource(R.string.feedback_submit),
            loading = state.isSending,
            enabled = !state.isSent,
            onClick = viewModel::send,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

@Composable
private fun NumberField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    isError: Boolean,
    imeAction: ImeAction,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        isError = isError,
        textStyle = MaterialTheme.typography.headlineSmall,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = imeAction),
        modifier = modifier,
    )
}

/** A free text field. The microphone opens the speech recognition of the phone, whose text is added at the end. */
@Composable
private fun CommentField(
    value: String,
    onValueChange: (String) -> Unit,
    onDictated: (String) -> Unit,
    isError: Boolean,
) {
    val context = LocalContext.current
    val prompt = stringResource(R.string.feedback_comment_prompt)
    val noVoice = stringResource(R.string.feedback_comment_no_voice)
    val dictation = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let(onDictated)
        }
    }

    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(stringResource(R.string.feedback_comment_label)) },
        isError = isError,
        minLines = 3,
        supportingText = { Text("${value.length} / $MAX_COMMENT") },
        trailingIcon = {
            IconButton(
                onClick = {
                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fr-BE")
                        .putExtra(RecognizerIntent.EXTRA_PROMPT, prompt)
                    try {
                        dictation.launch(intent)
                    } catch (_: ActivityNotFoundException) {
                        Toast.makeText(context, noVoice, Toast.LENGTH_LONG).show()
                    }
                },
            ) { Icon(Icons.Filled.Mic, contentDescription = stringResource(R.string.feedback_comment_dictate)) }
        },
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        modifier = Modifier.fillMaxWidth(),
    )
}
