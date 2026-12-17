package be.marche.travaux.ui.report

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import be.marche.travaux.R
import be.marche.travaux.core.formatDayWithYear
import be.marche.travaux.ui.common.LoadingBox
import be.marche.travaux.ui.common.MessageBox
import be.marche.travaux.ui.common.Notice
import be.marche.travaux.ui.common.TaskCard
import be.marche.travaux.ui.common.readableWidth
import be.marche.travaux.ui.common.text
import java.util.Locale

/** Eligible tasks, dated today or earlier, that still have no feedback. The oldest come first. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportScreen(
    state: ReportUiState,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onOpenTask: (Long) -> Unit,
    onFeedback: (Long) -> Unit,
) {
    val days = remember(state.entries) { state.entries.orEmpty().groupBy { it.date } }

    Scaffold(topBar = { TopAppBar(title = { Text(stringResource(R.string.report_title)) }) }) { padding ->
        PullToRefreshBox(
            isRefreshing = state.isRefreshing && state.entries != null,
            onRefresh = onRefresh,
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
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

                state.entries.isEmpty() && state.failure == null -> MessageBox(
                    Icons.Outlined.TaskAlt,
                    title = stringResource(R.string.report_empty_title),
                    text = stringResource(R.string.report_empty_text),
                )

                else -> LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    state.failure?.let { failure ->
                        item(key = "failure") {
                            Notice(
                                failure.text(),
                                Modifier.readableWidth(),
                                action = stringResource(R.string.action_retry),
                                onAction = onRefresh,
                            )
                        }
                    }
                    item(key = "count") {
                        Text(
                            pluralStringResource(R.plurals.report_count, state.total, state.total),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.readableWidth(),
                        )
                    }
                    days.forEach { (date, entries) ->
                        item(key = date.toString()) {
                            Text(
                                date.formatDayWithYear().replaceFirstChar { it.titlecase(Locale.FRENCH) },
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier
                                    .readableWidth()
                                    .padding(top = 8.dp),
                            )
                        }
                        items(entries, key = { it.id }) { entry ->
                            TaskCard(
                                entry = entry,
                                today = state.today,
                                onOpen = { onOpenTask(entry.id) },
                                onFeedback = { onFeedback(entry.id) },
                                modifier = Modifier.readableWidth(),
                            )
                        }
                    }
                    if (state.nextPage != null) {
                        item(key = "more") {
                            OutlinedButton(
                                onClick = onLoadMore,
                                enabled = !state.isLoadingMore && !state.isRefreshing,
                                modifier = Modifier
                                    .readableWidth()
                                    .heightIn(min = 56.dp),
                            ) { Text(stringResource(R.string.report_more)) }
                        }
                    }
                }
            }
        }
    }
}
