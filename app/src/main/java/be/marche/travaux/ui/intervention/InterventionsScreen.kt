package be.marche.travaux.ui.intervention

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import be.marche.travaux.R
import be.marche.travaux.data.repository.InterventionFilters
import be.marche.travaux.data.repository.InterventionSort
import be.marche.travaux.ui.common.LoadingBox
import be.marche.travaux.ui.common.MessageBox
import be.marche.travaux.ui.common.Notice
import be.marche.travaux.ui.common.readableWidth
import be.marche.travaux.ui.common.text

/** The interventions the user can see, with the filters of the panel. */
@Composable
fun InterventionsScreen(
    state: InterventionsUiState,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onPreset: (InterventionPreset) -> Unit,
    onOpenFilters: () -> Unit,
    onDraftChange: (InterventionFilters) -> Unit,
    onDraftSortChange: (InterventionSort) -> Unit,
    onResetDraft: () -> Unit,
    onApplyDraft: () -> Unit,
    onCloseFilters: () -> Unit,
    onRetryOptions: () -> Unit,
    onOpenIntervention: (Long) -> Unit,
    canCreate: Boolean,
    onCreate: () -> Unit,
) {
    val draft = state.draft
    if (draft != null) {
        BackHandler(onBack = onCloseFilters)
        InterventionFiltersEditor(
            draft = draft,
            sort = state.draftSort,
            options = state.options,
            optionsFailure = state.optionsFailure,
            onChange = onDraftChange,
            onSortChange = onDraftSortChange,
            onReset = onResetDraft,
            onApply = onApplyDraft,
            onClose = onCloseFilters,
            onRetryOptions = onRetryOptions,
        )
    } else {
        InterventionList(state, onRefresh, onLoadMore, onPreset, onOpenFilters, onOpenIntervention, canCreate, onCreate)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InterventionList(
    state: InterventionsUiState,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onPreset: (InterventionPreset) -> Unit,
    onOpenFilters: () -> Unit,
    onOpenIntervention: (Long) -> Unit,
    canCreate: Boolean,
    onCreate: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.interventions_title)) },
                actions = {
                    IconButton(onClick = onOpenFilters) {
                        val count = state.filters?.count ?: 0
                        BadgedBox(badge = { if (count > 0) Badge { Text(count.toString()) } }) {
                            Icon(Icons.Filled.FilterList, stringResource(R.string.interventions_filters))
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            if (canCreate) {
                FloatingActionButton(onClick = onCreate, containerColor = MaterialTheme.colorScheme.primary) {
                    Icon(Icons.Filled.Add, stringResource(R.string.interventions_add))
                }
            }
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Presets(
                state.preset,
                onPreset,
                Modifier
                    .padding(horizontal = 16.dp)
                    .readableWidth(),
            )
            PullToRefreshBox(
                isRefreshing = state.isRefreshing && state.items != null,
                onRefresh = onRefresh,
                modifier = Modifier.fillMaxSize(),
            ) {
                val items = state.items
                val failure = state.failure
                when {
                    items == null && failure != null && !state.isRefreshing -> MessageBox(
                        Icons.Filled.CloudOff,
                        title = null,
                        text = failure.text(),
                        action = stringResource(R.string.action_retry),
                        onAction = onRefresh,
                    )

                    items == null -> LoadingBox()

                    items.isEmpty() && failure == null -> MessageBox(
                        Icons.Outlined.Inbox,
                        title = stringResource(R.string.interventions_empty_title),
                        text = stringResource(R.string.interventions_empty_text),
                    )

                    else -> LazyColumn(
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = if (canCreate) 96.dp else 24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        if (failure != null) {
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
                                pluralStringResource(R.plurals.interventions_count, state.total, state.total),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.readableWidth(),
                            )
                        }
                        items(items, key = { it.id }) { intervention ->
                            InterventionCard(
                                intervention,
                                onOpen = { onOpenIntervention(intervention.id) },
                                modifier = Modifier.readableWidth(),
                            )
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
}

/** Like the tabs of the panel's list. */
@Composable
private fun Presets(selected: InterventionPreset, onSelect: (InterventionPreset) -> Unit, modifier: Modifier) {
    Row(
        modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        listOf(
            InterventionPreset.MAIN to R.string.interventions_preset_main,
            InterventionPreset.AWAITING_VALIDATION to R.string.interventions_preset_awaiting,
            InterventionPreset.POSTPONED to R.string.interventions_preset_postponed,
            InterventionPreset.CUSTOM to R.string.interventions_preset_custom,
        ).forEach { (preset, label) ->
            FilterChip(
                selected = selected == preset,
                onClick = { onSelect(preset) },
                label = { Text(stringResource(label)) },
                modifier = Modifier.heightIn(min = 48.dp),
            )
        }
    }
}
