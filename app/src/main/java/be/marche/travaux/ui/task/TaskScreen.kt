package be.marche.travaux.ui.task

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import be.marche.travaux.R
import be.marche.travaux.core.ApiFailure
import be.marche.travaux.core.formatDayWithYear
import be.marche.travaux.data.remote.dto.PlanningEntry
import be.marche.travaux.ui.common.BackButton
import be.marche.travaux.ui.common.ConfirmDialog
import be.marche.travaux.ui.common.DayBar
import be.marche.travaux.ui.common.DoneBadge
import be.marche.travaux.ui.common.LoadingBox
import be.marche.travaux.ui.common.MessageBox
import be.marche.travaux.ui.common.Notice
import be.marche.travaux.ui.common.SubmitButton
import be.marche.travaux.ui.common.readableWidth
import be.marche.travaux.ui.common.text
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskScreen(
    onBack: () -> Unit,
    onDeleted: () -> Unit,
    onFeedback: (Long) -> Unit,
    onEdit: (Long) -> Unit,
    viewModel: TaskViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val entry = state.entry
    var confirmingDelete by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val deletedMessage = stringResource(R.string.task_deleted)

    LifecycleResumeEffect(Unit) {
        viewModel.refresh()
        onPauseOrDispose {}
    }
    LaunchedEffect(state.isDeleted) {
        if (state.isDeleted) {
            Toast.makeText(context, deletedMessage, Toast.LENGTH_SHORT).show()
            onDeleted()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.task_title)) },
                navigationIcon = { BackButton(onBack) },
                actions = {
                    if (entry?.can?.update == true) {
                        IconButton(onClick = { onEdit(entry.id) }, enabled = !state.isDeleting) {
                            Icon(Icons.Outlined.Edit, stringResource(R.string.task_edit))
                        }
                    }
                    if (entry?.can?.delete == true) {
                        IconButton(onClick = { confirmingDelete = true }, enabled = !state.isDeleting) {
                            Icon(Icons.Outlined.Delete, stringResource(R.string.task_delete))
                        }
                    }
                },
            )
        },
    ) { padding ->
        val failure = state.failure
        when {
            entry != null -> Box(
                Modifier
                    .padding(padding)
                    .fillMaxSize(),
                contentAlignment = Alignment.TopCenter,
            ) {
                Column(
                    Modifier
                        .readableWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    if (failure != null) {
                        Notice(failure.text(), action = stringResource(R.string.action_retry), onAction = viewModel::refresh)
                    }
                    TaskDetails(entry, onFeedback = { onFeedback(entry.id) })
                }
            }

            failure == ApiFailure.NotFound -> MessageBox(
                Icons.Filled.SearchOff,
                title = null,
                text = failure.text(),
                modifier = Modifier.padding(padding),
                action = stringResource(R.string.action_close),
                onAction = onBack,
            )

            failure != null -> MessageBox(
                Icons.Filled.CloudOff,
                title = null,
                text = failure.text(),
                modifier = Modifier.padding(padding),
                action = stringResource(R.string.action_retry),
                onAction = viewModel::refresh,
            )

            else -> LoadingBox(Modifier.padding(padding))
        }
    }

    if (confirmingDelete) {
        ConfirmDialog(
            title = stringResource(R.string.task_delete_title),
            text = stringResource(R.string.task_delete_text),
            confirm = stringResource(R.string.task_delete_confirm),
            onConfirm = {
                confirmingDelete = false
                viewModel.delete()
            },
            onDismiss = { confirmingDelete = false },
        )
    }
}

@Composable
private fun TaskDetails(entry: PlanningEntry, onFeedback: () -> Unit) {
    Row(Modifier.height(IntrinsicSize.Min)) {
        DayBar(entry.period)
        Column(Modifier.padding(start = 16.dp)) {
            Text(
                entry.date.formatDayWithYear().replaceFirstChar { it.titlecase(Locale.FRENCH) },
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                entry.periodLabel,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
    Text(entry.description, style = MaterialTheme.typography.headlineSmall)

    if (entry.locations.isNotEmpty()) Field(stringResource(R.string.task_locations), entry.locations)
    Field(stringResource(R.string.task_employees), entry.employees.map { it.name })
    entry.team?.let { Field(stringResource(R.string.task_team), listOf(it.name)) }
    entry.category?.let { Field(stringResource(R.string.task_category), listOf(it.name)) }

    HorizontalDivider()
    FeedbackSection(entry, onFeedback)
}

@Composable
private fun Field(label: String, values: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        values.forEach { Text(it, style = MaterialTheme.typography.bodyLarge) }
    }
}

@Composable
private fun FeedbackSection(entry: PlanningEntry, onFeedback: () -> Unit) {
    Text(stringResource(R.string.task_feedback_section), style = MaterialTheme.typography.titleMedium)

    val duration = entry.durationMinutes
    if (duration != null) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            DoneBadge(duration)
            Text(
                entry.feedbackBy?.let { stringResource(R.string.task_feedback_by, it.name) }
                    ?: stringResource(R.string.task_feedback_by_planner),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        entry.feedbackComment?.takeIf { it.isNotBlank() }?.let { comment ->
            Text(comment, style = MaterialTheme.typography.bodyLarge)
        }
    } else {
        Text(
            stringResource(if (entry.isEligible) R.string.task_feedback_none else R.string.task_not_eligible),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (entry.can.giveFeedback) {
        SubmitButton(
            text = stringResource(if (entry.hasFeedback) R.string.task_feedback_fix else R.string.task_feedback),
            loading = false,
            onClick = onFeedback,
        )
    }
}
