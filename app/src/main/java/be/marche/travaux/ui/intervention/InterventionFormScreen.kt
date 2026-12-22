package be.marche.travaux.ui.intervention

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import be.marche.travaux.R
import be.marche.travaux.core.ApiFailure
import be.marche.travaux.data.remote.dto.InterventionOptions
import be.marche.travaux.ui.common.BackButton
import be.marche.travaux.ui.common.ConfirmDialog
import be.marche.travaux.ui.common.DateField
import be.marche.travaux.ui.common.FieldError
import be.marche.travaux.ui.common.LoadingBox
import be.marche.travaux.ui.common.MessageBox
import be.marche.travaux.ui.common.Notice
import be.marche.travaux.ui.common.SubmitButton
import be.marche.travaux.ui.common.readableWidth
import be.marche.travaux.ui.common.text
import be.marche.travaux.ui.form.OptionPicker
import java.time.LocalDate

/** Same fields and labels as the panel's form. Validation and archiving stay in the panel. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InterventionFormScreen(onDone: () -> Unit, viewModel: InterventionFormViewModel = hiltViewModel()) {
    val state = viewModel.uiState
    var confirmingDiscard by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val savedMessage = stringResource(R.string.intervention_form_saved)
    val leave = { if (state.hasChanges) confirmingDiscard = true else onDone() }

    BackHandler(enabled = state.hasChanges) { confirmingDiscard = true }
    LaunchedEffect(state.isSaved) {
        if (state.isSaved) {
            Toast.makeText(context, savedMessage, Toast.LENGTH_SHORT).show()
            onDone()
        }
    }
    if (confirmingDiscard) {
        ConfirmDialog(
            title = stringResource(R.string.form_discard_title),
            text = stringResource(R.string.form_discard_text),
            confirm = stringResource(R.string.form_discard_confirm),
            dismiss = stringResource(R.string.form_discard_stay),
            onConfirm = {
                confirmingDiscard = false
                onDone()
            },
            onDismiss = { confirmingDiscard = false },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(
                            if (state.isNew) R.string.intervention_form_create_title else R.string.intervention_form_edit_title,
                        ),
                    )
                },
                navigationIcon = { BackButton(leave) },
            )
        },
    ) { padding ->
        val options = state.options
        val failure = state.failure
        when {
            options != null -> Box(
                Modifier
                    .padding(padding)
                    .consumeWindowInsets(padding)
                    .imePadding()
                    .fillMaxSize(),
                contentAlignment = Alignment.TopCenter,
            ) { InterventionForm(state, options, viewModel) }

            failure == ApiFailure.NotFound || failure == ApiFailure.Forbidden -> MessageBox(
                Icons.Filled.CloudOff,
                title = null,
                text = stringResource(R.string.intervention_gone),
                modifier = Modifier.padding(padding),
                action = stringResource(R.string.action_close),
                onAction = onDone,
            )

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

private enum class FormPicking { DOMAIN, BUILDING, SERVICE }

@Composable
private fun InterventionForm(state: InterventionFormUiState, options: InterventionOptions, viewModel: InterventionFormViewModel) {
    val draft = state.draft
    val invalid = state.failure as? ApiFailure.Invalid
    val rejected = { field: String -> invalid?.has(field) == true }
    val choiceError = stringResource(R.string.intervention_form_choice_error)
    val dateError = stringResource(R.string.intervention_form_date_error)
    val none = stringResource(R.string.intervention_form_none)
    var picking by rememberSaveable { mutableStateOf<FormPicking?>(null) }

    Column(
        Modifier
            .readableWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        Heading(stringResource(R.string.intervention_form_request))

        val titleError = state.showErrors && !draft.isTitleValid || rejected("title")
        OutlinedTextField(
            value = draft.title,
            onValueChange = { text -> viewModel.edit { it.copy(title = text.take(MAX_INTERVENTION_TITLE)) } },
            label = { Text(stringResource(R.string.intervention_form_title)) },
            isError = titleError,
            supportingText = if (titleError) {
                { Text(stringResource(R.string.intervention_form_title_error)) }
            } else {
                null
            },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth(),
        )

        val descriptionError = state.showErrors && !draft.isDescriptionValid || rejected("description")
        OutlinedTextField(
            value = draft.description,
            onValueChange = { text -> viewModel.edit { it.copy(description = text) } },
            label = { Text(stringResource(R.string.intervention_description)) },
            minLines = 3,
            isError = descriptionError,
            supportingText = if (descriptionError) {
                { Text(stringResource(R.string.intervention_form_description_error)) }
            } else {
                null
            },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth(),
        )

        Section(stringResource(R.string.intervention_category)) {
            Chips(options.categories.map { it.id to it.name }, { it == draft.categoryId }) { id ->
                viewModel.edit { it.copy(categoryId = id) }
            }
            when {
                state.showErrors && draft.categoryId == null -> FieldError(stringResource(R.string.intervention_form_category_error))
                rejected("category_id") -> FieldError(choiceError)
            }
        }

        Section(stringResource(R.string.interventions_priority)) {
            Chips(options.priorities.map { it.id to it.name }, { it == draft.priorityId }) { id ->
                viewModel.edit { it.copy(priorityId = id) }
            }
            when {
                state.showErrors && draft.priorityId == null -> FieldError(stringResource(R.string.intervention_form_priority_error))
                rejected("priority_id") -> FieldError(choiceError)
            }
        }

        Section(stringResource(R.string.interventions_status)) {
            Chips(options.statuses.map { it.id to it.name }, { it == draft.statusId }) { id ->
                viewModel.edit { it.copy(statusId = id) }
            }
            when {
                state.showErrors && draft.statusId == null -> FieldError(stringResource(R.string.intervention_form_status_error))
                // The choices are already limited (canPickAnyStatus), but the server has the last word.
                rejected("status_id") -> FieldError(stringResource(R.string.intervention_form_status_initial_error))
            }
        }

        PickerField(
            stringResource(R.string.intervention_domain),
            options.domains,
            draft.domainId,
            noneLabel = none,
            error = choiceError.takeIf { rejected("domain_id") },
        ) { picking = FormPicking.DOMAIN }
        PickerField(
            stringResource(R.string.intervention_building),
            options.buildings,
            draft.buildingId,
            noneLabel = none,
            error = choiceError.takeIf { rejected("building_id") },
        ) { picking = FormPicking.BUILDING }
        PickerField(
            stringResource(R.string.intervention_service),
            options.services,
            draft.serviceId,
            noneLabel = none,
            error = choiceError.takeIf { rejected("service_id") },
        ) { picking = FormPicking.SERVICE }

        Section(stringResource(R.string.intervention_form_introduced_on)) {
            DateField(draft.introducedOn, { date -> viewModel.edit { it.copy(introducedOn = date) } }, placeholder = "")
            if (rejected("introduced_on")) FieldError(dateError)
        }
        OptionalDate(
            stringResource(R.string.intervention_form_reminder_on),
            draft.reminderOn,
            error = dateError.takeIf { rejected("reminder_on") },
        ) { date -> viewModel.edit { it.copy(reminderOn = date) } }

        HorizontalDivider()
        Heading(stringResource(R.string.intervention_form_assignment))

        OutlinedTextField(
            value = draft.assignment,
            onValueChange = { text -> viewModel.edit { it.copy(assignment = text) } },
            label = { Text(stringResource(R.string.intervention_assignment)) },
            minLines = 2,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth(),
        )
        OptionalDate(
            stringResource(R.string.intervention_form_execution_on),
            draft.executionOn,
            error = dateError.takeIf { rejected("execution_on") },
        ) { date -> viewModel.edit { it.copy(executionOn = date) } }
        OptionalDate(
            stringResource(R.string.intervention_form_submitted_on),
            draft.submittedOn,
            error = dateError.takeIf { rejected("submitted_on") },
        ) { date -> viewModel.edit { it.copy(submittedOn = date) } }

        Column {
            SwitchRow(stringResource(R.string.intervention_form_transmitted), draft.isTransmitted) { on ->
                viewModel.edit { it.copy(isTransmitted = on) }
            }
            SwitchRow(stringResource(R.string.intervention_form_assigned_private), draft.isAssignedToPrivate) { on ->
                viewModel.edit { it.copy(isAssignedToPrivate = on) }
            }
            SwitchRow(
                stringResource(R.string.intervention_form_needs_visit),
                draft.needsVisit,
                help = stringResource(R.string.intervention_form_needs_visit_help),
            ) { on -> viewModel.edit { it.copy(needsVisit = on) } }
        }

        HorizontalDivider()
        Heading(stringResource(R.string.intervention_form_solution))

        OutlinedTextField(
            value = draft.solution,
            onValueChange = { text -> viewModel.edit { it.copy(solution = text) } },
            label = { Text(stringResource(R.string.intervention_solution)) },
            minLines = 2,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth(),
        )
        OptionalDate(
            stringResource(R.string.intervention_form_solved_on),
            draft.solvedOn,
            error = dateError.takeIf { rejected("solved_on") },
        ) { date -> viewModel.edit { it.copy(solvedOn = date) } }
        CostField(
            stringResource(R.string.intervention_labour_cost),
            draft.labourCost,
            isError = state.showErrors && !draft.isLabourCostValid || rejected("labour_cost"),
        ) { text -> viewModel.edit { it.copy(labourCost = text) } }
        CostField(
            stringResource(R.string.intervention_material_cost),
            draft.materialCost,
            isError = state.showErrors && !draft.isMaterialCostValid || rejected("material_cost"),
        ) { text -> viewModel.edit { it.copy(materialCost = text) } }

        // Next to the button: the field concerned may be out of sight.
        val problem = when {
            invalid != null -> stringResource(R.string.form_incomplete)
            state.failure != null -> state.failure.text()
            state.showErrors && draft.toRequest() == null -> stringResource(R.string.form_incomplete)
            else -> null
        }
        if (problem != null) Notice(problem)
        SubmitButton(
            text = stringResource(R.string.form_submit),
            loading = state.isSaving,
            enabled = !state.isSaved,
            onClick = viewModel::save,
        )
    }

    val current = picking
    if (current != null) {
        val (list, placeholder) = when (current) {
            FormPicking.DOMAIN -> options.domains to R.string.interventions_search_domain
            FormPicking.BUILDING -> options.buildings to R.string.interventions_search_building
            FormPicking.SERVICE -> options.services to R.string.intervention_form_search_service
        }
        OptionPicker(
            options = list,
            noneLabel = none,
            placeholder = stringResource(placeholder),
            onPick = { id ->
                viewModel.edit {
                    when (current) {
                        FormPicking.DOMAIN -> it.copy(domainId = id)
                        FormPicking.BUILDING -> it.copy(buildingId = id)
                        FormPicking.SERVICE -> it.copy(serviceId = id)
                    }
                }
                picking = null
            },
            onDismiss = { picking = null },
        )
    }
}

@Composable
private fun Heading(text: String) {
    Text(text, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
}

@Composable
private fun OptionalDate(label: String, date: LocalDate?, error: String?, onChange: (LocalDate?) -> Unit) {
    Section(label) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            DateField(
                date,
                onDateChange = onChange,
                placeholder = stringResource(R.string.intervention_form_no_date),
                modifier = Modifier.weight(1f),
            )
            if (date != null) {
                IconButton(onClick = { onChange(null) }) {
                    Icon(Icons.Filled.Close, stringResource(R.string.interventions_clear_date, label))
                }
            }
        }
        if (error != null) FieldError(error)
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, help: String? = null, onChange: (Boolean) -> Unit) {
    val focusManager = LocalFocusManager.current
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(checked, role = Role.Switch) {
                focusManager.clearFocus()
                onChange(it)
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            Modifier
                .weight(1f)
                .padding(end = 16.dp),
        ) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            if (help != null) {
                Text(help, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun CostField(label: String, value: String, isError: Boolean, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        suffix = { Text("€") },
        singleLine = true,
        isError = isError,
        supportingText = if (isError) {
            { Text(stringResource(R.string.intervention_form_cost_error)) }
        } else {
            null
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth(),
    )
}
