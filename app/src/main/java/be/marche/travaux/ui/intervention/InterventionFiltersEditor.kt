package be.marche.travaux.ui.intervention

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import be.marche.travaux.R
import be.marche.travaux.core.ApiFailure
import be.marche.travaux.data.remote.dto.InterventionOptions
import be.marche.travaux.data.remote.dto.NamedRef
import be.marche.travaux.data.repository.InterventionFilters
import be.marche.travaux.data.repository.InterventionSort
import be.marche.travaux.data.repository.PostponedFilter
import be.marche.travaux.data.repository.Ternary
import be.marche.travaux.ui.common.Choice
import be.marche.travaux.ui.common.DateField
import be.marche.travaux.ui.common.FieldError
import be.marche.travaux.ui.common.LoadingBox
import be.marche.travaux.ui.common.MessageBox
import be.marche.travaux.ui.common.SubmitButton
import be.marche.travaux.ui.common.readableWidth
import be.marche.travaux.ui.common.text
import be.marche.travaux.ui.form.OptionPicker
import java.time.LocalDate

/** The lists too long to be shown as chips. */
private enum class Picking { CATEGORY, DOMAIN, BUILDING, CREATOR }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InterventionFiltersEditor(
    draft: InterventionFilters,
    sort: InterventionSort,
    options: InterventionOptions?,
    optionsFailure: ApiFailure?,
    onChange: (InterventionFilters) -> Unit,
    onSortChange: (InterventionSort) -> Unit,
    onReset: () -> Unit,
    onApply: () -> Unit,
    onClose: () -> Unit,
    onRetryOptions: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.interventions_filters)) },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.Filled.Close, stringResource(R.string.interventions_filters_close))
                    }
                },
                actions = {
                    if (options != null) TextButton(onClick = onReset) { Text(stringResource(R.string.interventions_reset)) }
                },
            )
        },
        bottomBar = {
            if (options != null) {
                Surface(tonalElevation = 3.dp) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        SubmitButton(
                            text = stringResource(R.string.interventions_apply),
                            loading = false,
                            onClick = onApply,
                            modifier = Modifier.readableWidth(),
                        )
                    }
                }
            }
        },
    ) { padding ->
        when {
            options != null -> Box(
                Modifier
                    .padding(padding)
                    .fillMaxSize()
                    .imePadding(),
                contentAlignment = Alignment.TopCenter,
            ) {
                FilterFields(draft, sort, options, onChange, onSortChange, onApply)
            }

            optionsFailure != null -> MessageBox(
                Icons.Filled.CloudOff,
                title = null,
                text = optionsFailure.text(),
                modifier = Modifier.padding(padding),
                action = stringResource(R.string.action_retry),
                onAction = onRetryOptions,
            )

            else -> LoadingBox(Modifier.padding(padding))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterFields(
    draft: InterventionFilters,
    sort: InterventionSort,
    options: InterventionOptions,
    onChange: (InterventionFilters) -> Unit,
    onSortChange: (InterventionSort) -> Unit,
    onApply: () -> Unit,
) {
    var picking by rememberSaveable { mutableStateOf<Picking?>(null) }
    val all = stringResource(R.string.interventions_all)
    val focusManager = LocalFocusManager.current

    Column(
        Modifier
            .readableWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        OutlinedTextField(
            value = draft.keyword,
            onValueChange = { onChange(draft.copy(keyword = it.take(MAX_KEYWORD))) },
            label = { Text(stringResource(R.string.interventions_keyword)) },
            supportingText = { Text(stringResource(R.string.interventions_keyword_help)) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onApply() }),
            modifier = Modifier.fillMaxWidth(),
        )

        Section(stringResource(R.string.interventions_sort)) {
            Chips(
                listOf(
                    InterventionSort.DEFAULT to stringResource(R.string.interventions_sort_default),
                    InterventionSort.NEWEST to stringResource(R.string.interventions_sort_newest),
                    InterventionSort.OLDEST to stringResource(R.string.interventions_sort_oldest),
                    InterventionSort.NUMBER_DESC to stringResource(R.string.interventions_sort_number),
                    InterventionSort.TITLE to stringResource(R.string.interventions_sort_title),
                    InterventionSort.EXECUTION to stringResource(R.string.interventions_sort_execution),
                ),
                isSelected = { it == sort },
                onClick = onSortChange,
            )
        }

        Section(stringResource(R.string.interventions_status)) {
            Chips(
                options.statuses.map { it.id to it.name },
                isSelected = { it in draft.statusIds },
                onClick = { id ->
                    val ids = if (id in draft.statusIds) draft.statusIds - id else draft.statusIds + id
                    onChange(draft.copy(statusIds = ids))
                },
            )
        }

        Section(stringResource(R.string.interventions_priority)) {
            Chips(
                listOf(null to all) + options.priorities.map { it.id to it.name },
                isSelected = { it == draft.priorityId },
                onClick = { onChange(draft.copy(priorityId = it)) },
            )
        }

        Section(stringResource(R.string.intervention_workflow)) {
            Chips(
                listOf(null to all) + options.workflowStates.map { it.value to it.label },
                isSelected = { it == draft.workflowState },
                onClick = { onChange(draft.copy(workflowState = it)) },
            )
        }

        PickerField(stringResource(R.string.intervention_category), options.categories, draft.categoryId) {
            picking = Picking.CATEGORY
        }
        PickerField(stringResource(R.string.intervention_domain), options.domains, draft.domainId) {
            picking = Picking.DOMAIN
        }
        PickerField(stringResource(R.string.intervention_building), options.buildings, draft.buildingId) {
            picking = Picking.BUILDING
        }
        PickerField(stringResource(R.string.intervention_creator), options.creators, draft.creatorId) {
            picking = Picking.CREATOR
        }

        Section(stringResource(R.string.intervention_is_archived)) {
            TernaryChoice(draft.archived) { onChange(draft.copy(archived = it)) }
        }
        Section(stringResource(R.string.intervention_assigned_private)) {
            TernaryChoice(draft.assignedToPrivate) { onChange(draft.copy(assignedToPrivate = it)) }
        }
        Section(stringResource(R.string.interventions_postponed)) {
            Choice(
                listOf(
                    PostponedFilter.ANY to all,
                    PostponedFilter.ONLY to stringResource(R.string.interventions_postponed_only),
                    PostponedFilter.WITHOUT to stringResource(R.string.interventions_postponed_without),
                ),
                selected = draft.postponed,
                onSelect = { onChange(draft.copy(postponed = it)) },
            )
        }

        Section(stringResource(R.string.interventions_introduced)) {
            ClearableDate(
                draft.introducedFrom,
                stringResource(R.string.interventions_introduced_from),
                onChange = { from ->
                    // The server refuses an end before the start.
                    val until = draft.introducedUntil?.takeUnless { from != null && it.isBefore(from) }
                    onChange(draft.copy(introducedFrom = from, introducedUntil = until))
                },
            )
            ClearableDate(
                draft.introducedUntil,
                stringResource(R.string.interventions_introduced_until),
                onChange = { until ->
                    val from = draft.introducedFrom?.takeUnless { until != null && it.isAfter(until) }
                    onChange(draft.copy(introducedFrom = from, introducedUntil = until))
                },
            )
        }

        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .toggleable(draft.awaitingValidation, role = Role.Switch) {
                    focusManager.clearFocus()
                    onChange(draft.copy(awaitingValidation = it))
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.interventions_awaiting_validation),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 16.dp),
            )
            Switch(checked = draft.awaitingValidation, onCheckedChange = null)
        }
    }

    val current = picking
    if (current != null) {
        val (list, placeholder) = when (current) {
            Picking.CATEGORY -> options.categories to R.string.interventions_search_category
            Picking.DOMAIN -> options.domains to R.string.interventions_search_domain
            Picking.BUILDING -> options.buildings to R.string.interventions_search_building
            Picking.CREATOR -> options.creators to R.string.interventions_search_creator
        }
        OptionPicker(
            options = list,
            noneLabel = all,
            placeholder = stringResource(placeholder),
            onPick = { id ->
                onChange(
                    when (current) {
                        Picking.CATEGORY -> draft.copy(categoryId = id)
                        Picking.DOMAIN -> draft.copy(domainId = id)
                        Picking.BUILDING -> draft.copy(buildingId = id)
                        Picking.CREATOR -> draft.copy(creatorId = id)
                    },
                )
                picking = null
            },
            onDismiss = { picking = null },
        )
    }
}

private const val MAX_KEYWORD = 255

@Composable
internal fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        content()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun <T> Chips(choices: List<Pair<T, String>>, isSelected: (T) -> Boolean, onClick: (T) -> Unit) {
    // Choosing ends the typing in a text field: the keyboard would hide the rest of the form.
    val focusManager = LocalFocusManager.current
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        choices.forEach { (value, label) ->
            FilterChip(
                selected = isSelected(value),
                onClick = {
                    focusManager.clearFocus()
                    onClick(value)
                },
                label = { Text(label) },
                modifier = Modifier.heightIn(min = 48.dp),
            )
        }
    }
}

@Composable
private fun TernaryChoice(selected: Ternary, onSelect: (Ternary) -> Unit) {
    Choice(
        listOf(
            Ternary.ANY to stringResource(R.string.interventions_all),
            Ternary.YES to stringResource(R.string.intervention_yes),
            Ternary.NO to stringResource(R.string.intervention_no),
        ),
        selected = selected,
        onSelect = onSelect,
    )
}

@Composable
internal fun PickerField(
    label: String,
    options: List<NamedRef>,
    selected: Long?,
    noneLabel: String = stringResource(R.string.interventions_all),
    error: String? = null,
    onClick: () -> Unit,
) {
    val focusManager = LocalFocusManager.current
    Section(label) {
        OutlinedButton(
            onClick = {
                focusManager.clearFocus()
                onClick()
            },
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp),
        ) {
            Text(
                options.firstOrNull { it.id == selected }?.name ?: noneLabel,
                style = MaterialTheme.typography.titleMedium,
                color = if (selected == null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (error != null) FieldError(error)
    }
}

@Composable
internal fun ClearableDate(date: LocalDate?, placeholder: String, onChange: (LocalDate?) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        DateField(date, onDateChange = onChange, placeholder = placeholder, modifier = Modifier.weight(1f))
        if (date != null) {
            IconButton(onClick = { onChange(null) }) {
                Icon(Icons.Filled.Close, stringResource(R.string.interventions_clear_date, placeholder))
            }
        }
    }
}
