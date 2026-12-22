package be.marche.travaux.ui.common

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import be.marche.travaux.R
import be.marche.travaux.core.formatDayWithYear
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Keeps the text lines readable on a tablet. */
fun Modifier.readableWidth(): Modifier = widthIn(max = 640.dp).fillMaxWidth()

/** Main button of a screen, large enough to be pressed with gloves. */
@Composable
fun SubmitButton(
    text: String,
    loading: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Button(
        onClick = onClick,
        enabled = enabled && !loading,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp),
    ) {
        if (loading) {
            CircularProgressIndicator(Modifier.size(24.dp), color = LocalContentColor.current, strokeWidth = 2.5.dp)
        } else {
            Text(text, style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
fun FieldError(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
}

/** One choice among a few, all visible. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> Choice(choices: List<Pair<T, String>>, selected: T?, onSelect: (T) -> Unit) {
    // Choosing ends the typing in a text field: the keyboard would hide the rest of the form.
    val focusManager = LocalFocusManager.current
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        choices.forEachIndexed { index, (value, label) ->
            SegmentedButton(
                selected = value == selected,
                onClick = {
                    focusManager.clearFocus()
                    onSelect(value)
                },
                shape = SegmentedButtonDefaults.itemShape(index, choices.size),
                icon = {},
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text(label, style = MaterialTheme.typography.labelLarge) }
        }
    }
}

/** [latest] blocks the days after it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateField(
    date: LocalDate?,
    onDateChange: (LocalDate) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    latest: LocalDate? = null,
) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current

    OutlinedButton(
        onClick = {
            focusManager.clearFocus()
            picking = true
        },
        shape = MaterialTheme.shapes.medium,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp),
    ) {
        Icon(Icons.Filled.CalendarMonth, contentDescription = null)
        Box(
            Modifier
                .weight(1f)
                .padding(start = 12.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                date?.formatDayWithYear() ?: placeholder,
                style = MaterialTheme.typography.titleMedium,
                color = if (date == null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
        }
    }

    if (picking) {
        val limits = remember(latest) {
            object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) =
                    latest == null || !utcTimeMillis.toUtcDate().isAfter(latest)

                override fun isSelectableYear(year: Int) = latest == null || year <= latest.year
            }
        }
        val state = rememberDatePickerState(
            initialSelectedDateMillis = date?.toUtcMillis(),
            initialDisplayedMonthMillis = (date ?: latest ?: LocalDate.now()).toUtcMillis(),
            selectableDates = limits,
        )
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(
                    enabled = state.selectedDateMillis != null,
                    onClick = {
                        state.selectedDateMillis?.let { onDateChange(it.toUtcDate()) }
                        picking = false
                    },
                ) { Text(stringResource(R.string.action_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { picking = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        ) { DatePicker(state) }
    }
}

private fun LocalDate.toUtcMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private fun Long.toUtcDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()
