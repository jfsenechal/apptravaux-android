package be.marche.travaux.ui.intervention

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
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
import be.marche.travaux.core.formatDate
import be.marche.travaux.data.remote.dto.Intervention
import be.marche.travaux.ui.common.BackButton
import be.marche.travaux.ui.common.ConfirmDialog
import be.marche.travaux.ui.common.LoadingBox
import be.marche.travaux.ui.common.MessageBox
import be.marche.travaux.ui.common.Notice
import be.marche.travaux.ui.common.readableWidth
import be.marche.travaux.ui.common.text

/** Validation decisions and archiving stay in the admin panel. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InterventionScreen(
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    onDeleted: () -> Unit,
    viewModel: InterventionViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val intervention = state.intervention
    var confirmingDelete by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val deletedMessage = stringResource(R.string.intervention_deleted)

    // Also on the way back from the form.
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
    if (confirmingDelete) {
        ConfirmDialog(
            title = stringResource(R.string.intervention_delete_title),
            text = stringResource(R.string.intervention_delete_text),
            confirm = stringResource(R.string.task_delete_confirm),
            onConfirm = {
                confirmingDelete = false
                viewModel.delete()
            },
            onDismiss = { confirmingDelete = false },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        intervention?.let { stringResource(R.string.intervention_number, it.id) }
                            ?: stringResource(R.string.intervention_title),
                    )
                },
                navigationIcon = { BackButton(onBack) },
                actions = {
                    if (intervention?.canUpdate == true) {
                        IconButton(onClick = { onEdit(intervention.id) }, enabled = !state.isDeleting) {
                            Icon(Icons.Outlined.Edit, stringResource(R.string.intervention_edit))
                        }
                    }
                    if (intervention?.canDelete == true) {
                        IconButton(onClick = { confirmingDelete = true }, enabled = !state.isDeleting) {
                            Icon(Icons.Outlined.Delete, stringResource(R.string.intervention_delete))
                        }
                    }
                },
            )
        },
    ) { padding ->
        val failure = state.failure
        when {
            intervention != null -> Box(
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
                    InterventionDetails(intervention)
                }
            }

            failure == ApiFailure.NotFound || failure == ApiFailure.Forbidden -> MessageBox(
                Icons.Filled.SearchOff,
                title = null,
                text = stringResource(R.string.intervention_gone),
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
}

@Composable
private fun InterventionDetails(intervention: Intervention) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(intervention.title, style = MaterialTheme.typography.headlineSmall)
        InterventionTags(intervention)
    }

    intervention.description.present()?.let { Field(stringResource(R.string.intervention_description), it) }
    intervention.assignment.present()?.let { Field(stringResource(R.string.intervention_assignment), it) }
    intervention.solution.present()?.let { Field(stringResource(R.string.intervention_solution), it) }

    HorizontalDivider()

    intervention.building?.let { Field(stringResource(R.string.intervention_building), it.name) }
    intervention.domain?.let { Field(stringResource(R.string.intervention_domain), it.name) }
    intervention.category?.let { Field(stringResource(R.string.intervention_category), it.name) }
    intervention.service?.let { Field(stringResource(R.string.intervention_service), it.name) }
    Field(stringResource(R.string.intervention_workflow), intervention.workflowStateLabel)
    intervention.creator?.let { Field(stringResource(R.string.intervention_creator), it.name) }

    HorizontalDivider()

    Field(stringResource(R.string.intervention_introduced_on), intervention.introducedOn.formatDate())
    intervention.reminderOn?.let { Field(stringResource(R.string.intervention_reminder_on), it.formatDate()) }
    intervention.executionOn?.let { Field(stringResource(R.string.intervention_execution_on), it.formatDate()) }
    intervention.submittedOn?.let { Field(stringResource(R.string.intervention_submitted_on), it.formatDate()) }
    intervention.solvedOn?.let { Field(stringResource(R.string.intervention_solved_on), it.formatDate()) }
    intervention.labourCost?.let {
        Field(stringResource(R.string.intervention_labour_cost), stringResource(R.string.intervention_cost, it.replace('.', ',')))
    }
    intervention.materialCost?.let {
        Field(stringResource(R.string.intervention_material_cost), stringResource(R.string.intervention_cost, it.replace('.', ',')))
    }

    val yes = stringResource(R.string.intervention_yes)
    val no = stringResource(R.string.intervention_no)
    Field(stringResource(R.string.intervention_transmitted), if (intervention.isTransmitted) yes else no)
    Field(stringResource(R.string.intervention_needs_visit), if (intervention.needsVisit) yes else no)
    Field(stringResource(R.string.intervention_assigned_private), if (intervention.isAssignedToPrivate) yes else no)
    Field(stringResource(R.string.intervention_is_archived), if (intervention.isArchived) yes else no)
}

private fun String?.present(): String? = this?.trim()?.takeIf { it.isNotEmpty() }

@Composable
private fun Field(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}
