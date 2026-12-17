package be.marche.travaux.ui.week

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import be.marche.travaux.R
import be.marche.travaux.core.formatDay
import be.marche.travaux.core.formatWeek
import be.marche.travaux.core.startOfWeek
import be.marche.travaux.data.remote.dto.PlanningEntry
import be.marche.travaux.ui.common.LoadingBox
import be.marche.travaux.ui.common.MessageBox
import be.marche.travaux.ui.common.Notice
import be.marche.travaux.ui.common.TaskCard
import be.marche.travaux.ui.common.text
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun WeekScreen(
    state: WeekUiState,
    canManage: Boolean,
    onShowWeek: (LocalDate) -> Unit,
    onRefresh: () -> Unit,
    onOpenTask: (Long) -> Unit,
    onFeedback: (Long) -> Unit,
    onCreateTask: (LocalDate) -> Unit,
) {
    val isCurrentWeek = state.monday == state.today.startOfWeek()
    val days = remember(state.entries) { state.entries.orEmpty().groupBy { it.date } }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    // Opens each week at the top, and the current one on today.
    var positioned by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(state.monday, state.entries != null) {
        if (state.entries != null && positioned != state.monday.toString()) {
            val firstDay = if (isCurrentWeek) days.keys.firstOrNull { it >= state.today } else null
            listState.scrollToItem(firstDay?.let { days.headerIndex(it) } ?: 0)
            positioned = state.monday.toString()
        }
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(state.monday.formatWeek(), style = MaterialTheme.typography.titleMedium) },
                navigationIcon = {
                    IconButton(onClick = { onShowWeek(state.monday.minusWeeks(1)) }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.week_previous))
                    }
                },
                actions = {
                    if (!isCurrentWeek) {
                        IconButton(onClick = { onShowWeek(state.today) }) {
                            Icon(Icons.Filled.Today, stringResource(R.string.week_go_today))
                        }
                    }
                    IconButton(onClick = { onShowWeek(state.monday.plusWeeks(1)) }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.week_next))
                    }
                },
            )
        },
        floatingActionButton = {
            if (canManage) {
                FloatingActionButton(
                    onClick = { onCreateTask(if (isCurrentWeek) state.today else state.monday) },
                    containerColor = MaterialTheme.colorScheme.primary,
                ) { Icon(Icons.Filled.Add, stringResource(R.string.week_add)) }
            }
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            DayStrip(
                monday = state.monday,
                today = state.today,
                counts = days.mapValues { it.value.size },
                onSelect = { day -> scope.launch { listState.animateScrollToItem(days.headerIndex(day)) } },
            )
            if (state.failure != null && state.entries != null) {
                Notice(
                    state.failure.text(),
                    Modifier
                        .widthIn(max = 640.dp)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    action = stringResource(R.string.action_retry),
                    onAction = onRefresh,
                )
            }
            PullToRefreshBox(
                isRefreshing = state.isRefreshing && state.entries != null,
                onRefresh = onRefresh,
                modifier = Modifier.fillMaxSize(),
            ) {
                when {
                    state.entries == null && state.failure != null && !state.isRefreshing -> MessageBox(
                        Icons.Filled.CloudOff,
                        title = null,
                        text = state.failure.text(),
                        action = stringResource(R.string.action_retry),
                        onAction = onRefresh,
                    )

                    state.entries == null -> LoadingBox()

                    state.entries.isEmpty() -> MessageBox(
                        Icons.Outlined.EventAvailable,
                        title = stringResource(R.string.week_empty_title),
                        text = stringResource(
                            if (canManage) R.string.week_empty_planner else R.string.week_empty_worker,
                        ),
                    )

                    else -> LazyColumn(
                        state = listState,
                        // The last card stays reachable under the + button.
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = if (canManage) 96.dp else 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        days.forEach { (date, entries) ->
                            stickyHeader(key = date.toString()) { DayHeader(date, isToday = date == state.today) }
                            items(entries, key = { it.id }) { entry ->
                                TaskCard(
                                    entry = entry,
                                    today = state.today,
                                    onOpen = { onOpenTask(entry.id) },
                                    onFeedback = { onFeedback(entry.id) },
                                    modifier = Modifier
                                        .widthIn(max = 640.dp)
                                        .padding(bottom = 12.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Position of the header of [day] in the list: one header per day, then its tasks. */
private fun Map<LocalDate, List<PlanningEntry>>.headerIndex(day: LocalDate): Int =
    entries.takeWhile { it.key < day }.sumOf { it.value.size + 1 }

@Composable
private fun DayHeader(date: LocalDate, isToday: Boolean) {
    Row(
        Modifier
            .widthIn(max = 640.dp)
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            date.formatDay().replaceFirstChar { it.titlecase(Locale.FRENCH) },
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.semantics { heading() },
        )
        if (isToday) {
            Text(
                stringResource(R.string.week_today),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun DayStrip(
    monday: LocalDate,
    today: LocalDate,
    counts: Map<LocalDate, Int>,
    onSelect: (LocalDate) -> Unit,
) {
    Row(
        Modifier
            .widthIn(max = 640.dp)
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        repeat(7) { offset ->
            val day = monday.plusDays(offset.toLong())
            val count = counts[day] ?: 0
            val isToday = day == today
            val description = pluralStringResource(R.plurals.week_day_tasks, count, day.formatDay(), count)
            Surface(
                onClick = { onSelect(day) },
                enabled = count > 0,
                shape = MaterialTheme.shapes.medium,
                color = if (isToday) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                contentColor = when {
                    isToday -> MaterialTheme.colorScheme.onPrimaryContainer
                    count > 0 -> MaterialTheme.colorScheme.onSurface
                    else -> MaterialTheme.colorScheme.outline
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 64.dp)
                    .semantics { contentDescription = description },
            ) {
                Column(
                    Modifier
                        .padding(vertical = 8.dp)
                        .clearAndSetSemantics {},
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.FRENCH).removeSuffix("."),
                        style = MaterialTheme.typography.labelMedium,
                    )
                    Text(day.dayOfMonth.toString(), style = MaterialTheme.typography.titleMedium)
                    Box(
                        Modifier
                            .size(6.dp)
                            .background(
                                if (count > 0) MaterialTheme.colorScheme.primary else Color.Transparent,
                                CircleShape,
                            ),
                    )
                }
            }
        }
    }
}
