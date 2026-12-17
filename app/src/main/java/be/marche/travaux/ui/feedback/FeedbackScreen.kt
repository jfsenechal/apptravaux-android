package be.marche.travaux.ui.feedback

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import be.marche.travaux.R
import be.marche.travaux.core.ApiFailure
import be.marche.travaux.core.formatDay
import be.marche.travaux.core.formatDuration
import be.marche.travaux.data.remote.dto.PlanningEntry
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
private fun FeedbackForm(entry: PlanningEntry, state: FeedbackUiState, viewModel: FeedbackViewModel) {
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
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            presets.forEach { minutes ->
                FilterChip(
                    selected = state.duration == minutes,
                    onClick = { viewModel.onPreset(minutes) },
                    label = { Text(formatDuration(minutes), style = MaterialTheme.typography.titleSmall) },
                )
            }
        }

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
