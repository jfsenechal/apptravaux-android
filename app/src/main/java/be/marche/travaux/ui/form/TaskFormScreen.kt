package be.marche.travaux.ui.form

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import be.marche.travaux.R
import be.marche.travaux.core.ApiFailure
import be.marche.travaux.data.remote.dto.PlanningOptions
import be.marche.travaux.data.remote.dto.TeamOption
import be.marche.travaux.ui.common.BackButton
import be.marche.travaux.ui.common.ConfirmDialog
import be.marche.travaux.ui.common.DateField
import be.marche.travaux.ui.common.FieldError
import be.marche.travaux.ui.common.LoadingBox
import be.marche.travaux.ui.common.MessageBox
import be.marche.travaux.ui.common.Notice
import be.marche.travaux.ui.common.SubmitButton
import be.marche.travaux.ui.common.WarningsDialog
import be.marche.travaux.ui.common.readableWidth
import be.marche.travaux.ui.common.text

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskFormScreen(onDone: () -> Unit, viewModel: TaskFormViewModel = hiltViewModel()) {
    val state = viewModel.uiState
    var confirmingDiscard by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val savedMessage = stringResource(R.string.form_saved)
    val leave = { if (state.hasChanges) confirmingDiscard = true else onDone() }

    BackHandler(enabled = state.hasChanges) { confirmingDiscard = true }
    LaunchedEffect(state.isSaved) {
        if (state.isSaved && state.warnings.isEmpty()) {
            Toast.makeText(context, savedMessage, Toast.LENGTH_SHORT).show()
            onDone()
        }
    }
    if (state.isSaved && state.warnings.isNotEmpty()) WarningsDialog(state.warnings, onDismiss = onDone)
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
                title = { Text(stringResource(if (state.isNew) R.string.form_create_title else R.string.form_edit_title)) },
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
            ) { TaskForm(state, options, viewModel) }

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

@Composable
private fun TaskForm(state: TaskFormUiState, options: PlanningOptions, viewModel: TaskFormViewModel) {
    val draft = state.draft
    val invalid = state.failure as? ApiFailure.Invalid

    Column(
        Modifier
            .readableWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        Section(stringResource(R.string.form_date)) {
            DateField(draft.date, { date -> viewModel.edit { it.copy(date = date) } }, placeholder = "")
        }

        Section(stringResource(R.string.form_period)) {
            Choice(
                choices = options.periods.map { it.value to it.label },
                selected = draft.period,
                onSelect = { period -> viewModel.edit { it.copy(period = period) } },
            )
            // Overlap with another task: the message of the server names the worker and the task.
            invalid?.first("period")?.let { FieldError(it) }
        }

        Section(stringResource(R.string.form_team)) {
            TeamField(options.teams, draft.teamId, viewModel::chooseTeam)
        }

        Section(stringResource(R.string.form_employees)) {
            EmployeesField(options, draft.employeeIds) { ids -> viewModel.edit { it.copy(employeeIds = ids) } }
            if (state.showErrors && draft.employeeIds.isEmpty() || invalid?.has("employee_ids") == true) {
                FieldError(stringResource(R.string.form_employees_error))
            }
        }

        Section(stringResource(R.string.form_eligible)) {
            Choice(
                choices = listOf(
                    true to stringResource(R.string.form_eligible_yes),
                    false to stringResource(R.string.form_eligible_no),
                ),
                selected = draft.isEligible,
                onSelect = { eligible -> viewModel.edit { it.copy(isEligible = eligible) } },
            )
            Text(
                stringResource(R.string.form_eligible_help),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (state.showErrors && draft.isEligible == null) FieldError(stringResource(R.string.form_eligible_error))
        }

        Section(stringResource(R.string.form_description)) {
            val isError = state.showErrors && !draft.isDescriptionValid || invalid?.has("description") == true
            OutlinedTextField(
                value = draft.description,
                onValueChange = { text -> viewModel.edit { it.copy(description = text) } },
                minLines = 3,
                isError = isError,
                supportingText = if (isError) {
                    { Text(stringResource(R.string.form_description_error)) }
                } else {
                    null
                },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Section(stringResource(R.string.form_locations)) {
            LocationsField(options.locations, draft.locations) { locations ->
                viewModel.edit { it.copy(locations = locations) }
            }
            if (invalid?.has("locations") == true) FieldError(stringResource(R.string.form_locations_error))
        }

        // Next to the button: the field concerned may be out of sight.
        val problem = when {
            state.failure != null -> invalid?.first("period") ?: state.failure.text()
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
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        content()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> Choice(choices: List<Pair<T, String>>, selected: T?, onSelect: (T) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        choices.forEachIndexed { index, (value, label) ->
            SegmentedButton(
                selected = value == selected,
                onClick = { onSelect(value) },
                shape = SegmentedButtonDefaults.itemShape(index, choices.size),
                icon = {},
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text(label, style = MaterialTheme.typography.labelLarge) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TeamField(teams: List<TeamOption>, selected: Long?, onSelect: (TeamOption?) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val none = stringResource(R.string.form_team_none)

    ExposedDropdownMenuBox(expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = teams.find { it.id == selected }?.name ?: none,
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            (listOf<TeamOption?>(null) + teams).forEach { team ->
                DropdownMenuItem(
                    text = { Text(team?.name ?: none, style = MaterialTheme.typography.bodyLarge) },
                    onClick = {
                        onSelect(team)
                        expanded = false
                    },
                    contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding,
                )
            }
        }
    }
}

@Composable
private fun EmployeesField(options: PlanningOptions, selected: List<Long>, onChange: (List<Long>) -> Unit) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val chosen = options.employees.filter { it.id in selected }

    RemovableChips(chosen, label = { it.name }, onRemove = { onChange(selected - it.id) })
    PickButton(stringResource(R.string.form_employees_choose)) { picking = true }
    if (picking) {
        EmployeePicker(options.employees, selected, onChange, onDismiss = { picking = false })
    }
}

@Composable
private fun LocationsField(suggestions: List<String>, selected: List<String>, onChange: (List<String>) -> Unit) {
    var picking by rememberSaveable { mutableStateOf(false) }

    RemovableChips(selected, label = { it }, onRemove = { onChange(selected - it) })
    PickButton(stringResource(R.string.form_locations_add)) { picking = true }
    if (picking) {
        LocationPicker(
            suggestions = suggestions.filterNot { it in selected },
            onPick = { location ->
                onChange((selected + location).distinct())
                picking = false
            },
            onDismiss = { picking = false },
        )
    }
}

@Composable
private fun PickButton(text: String, onClick: () -> Unit) {
    OutlinedButton(
        onClick,
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
    ) {
        Icon(Icons.Filled.Add, contentDescription = null)
        Text(text, Modifier.padding(start = 8.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> RemovableChips(items: List<T>, label: (T) -> String, onRemove: (T) -> Unit) {
    if (items.isEmpty()) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { item ->
            InputChip(
                selected = true,
                onClick = { onRemove(item) },
                label = { Text(label(item)) },
                trailingIcon = {
                    Icon(
                        Icons.Filled.Close,
                        stringResource(R.string.form_remove, label(item)),
                        Modifier.size(InputChipDefaults.IconSize),
                    )
                },
            )
        }
    }
}
