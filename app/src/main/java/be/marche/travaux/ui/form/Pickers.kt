package be.marche.travaux.ui.form

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import be.marche.travaux.R
import be.marche.travaux.core.searchKey
import be.marche.travaux.data.remote.dto.NamedRef

/** Enough to find a street by typing a few letters; the list has thousands of them. */
private const val MAX_RESULTS = 100

/** Keeps the [items] that contain every word of [query], whatever the case and the accents. */
fun <T> search(items: List<Pair<T, String>>, query: String): List<T> {
    val words = query.searchKey().split(' ').filter { it.isNotEmpty() }
    return items.asSequence()
        .filter { (_, key) -> words.all(key::contains) }
        .map { it.first }
        .take(MAX_RESULTS)
        .toList()
}

@Composable
fun EmployeePicker(
    employees: List<NamedRef>,
    selected: List<Long>,
    onChange: (List<Long>) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val keyed = remember(employees) { employees.map { it to it.name.searchKey() } }
    val results = remember(keyed, query) { search(keyed, query) }

    PickerSheet(query, { query = it }, stringResource(R.string.form_employees_search), onDismiss) {
        items(results, key = { it.id }) { employee ->
            val checked = employee.id in selected
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .toggleable(checked, role = Role.Checkbox) {
                        onChange(if (checked) selected - employee.id else selected + employee.id)
                    }
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Checkbox(checked, onCheckedChange = null)
                Text(employee.name, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

@Composable
fun LocationPicker(suggestions: List<String>, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val keyed = remember(suggestions) { suggestions.map { it to it.searchKey() } }
    val results = remember(keyed, query) { search(keyed, query) }
    val typed = query.trim()

    PickerSheet(
        query,
        { query = it.take(MAX_LOCATION) },
        stringResource(R.string.form_locations_search),
        onDismiss,
    ) {
        // Any text is accepted, for example a street with its number.
        if (typed.isNotEmpty() && results.none { it.searchKey() == typed.searchKey() }) {
            item(key = "custom") {
                PickRow(stringResource(R.string.form_locations_custom, typed), isCustom = true) { onPick(typed) }
            }
        }
        items(results) { location -> PickRow(location) { onPick(location) } }
    }
}

/** One item of [options], or none with [noneLabel]. */
@Composable
fun OptionPicker(
    options: List<NamedRef>,
    noneLabel: String,
    placeholder: String,
    onPick: (Long?) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val keyed = remember(options) { options.map { it to it.name.searchKey() } }
    val results = remember(keyed, query) { search(keyed, query) }

    PickerSheet(query, { query = it }, placeholder, onDismiss) {
        if (query.isBlank()) item(key = "none") { PickRow(noneLabel, isCustom = true) { onPick(null) } }
        items(results, key = { it.id }) { option -> PickRow(option.name) { onPick(option.id) } }
    }
}

@Composable
private fun PickRow(text: String, isCustom: Boolean = false, onClick: () -> Unit) {
    TextButton(
        onClick,
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodyLarge,
            color = if (isCustom) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PickerSheet(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    onDismiss: () -> Unit,
    content: LazyListScope.() -> Unit,
) {
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier
                .fillMaxHeight(0.9f)
                .imePadding(),
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = { Text(placeholder) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Search,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )
            LazyColumn(Modifier.weight(1f), content = content)
            TextButton(
                onDismiss,
                Modifier
                    .align(Alignment.End)
                    .padding(8.dp),
            ) { Text(stringResource(R.string.action_close)) }
        }
    }
}
