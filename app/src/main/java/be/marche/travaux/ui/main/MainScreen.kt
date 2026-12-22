package be.marche.travaux.ui.main

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.PendingActions
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import be.marche.travaux.R
import be.marche.travaux.data.remote.dto.Account
import be.marche.travaux.ui.account.AccountScreen
import be.marche.travaux.ui.intervention.InterventionsScreen
import be.marche.travaux.ui.intervention.InterventionsViewModel
import be.marche.travaux.ui.report.ReportScreen
import be.marche.travaux.ui.report.ReportViewModel
import be.marche.travaux.ui.week.WeekScreen
import be.marche.travaux.ui.week.WeekViewModel
import java.time.LocalDate

private enum class Tab(@param:StringRes val label: Int, val icon: ImageVector) {
    WEEK(R.string.nav_week, Icons.Filled.CalendarMonth),
    REPORT(R.string.nav_report, Icons.Filled.PendingActions),
    INTERVENTIONS(R.string.nav_interventions, Icons.Filled.Build),
    ACCOUNT(R.string.nav_account, Icons.Filled.AccountCircle),
}

@Composable
fun MainScreen(
    account: Account,
    onOpenTask: (Long) -> Unit,
    onFeedback: (Long) -> Unit,
    onCreateTask: (LocalDate) -> Unit,
    onOpenIntervention: (Long) -> Unit,
    onCreateIntervention: () -> Unit,
    weekViewModel: WeekViewModel = hiltViewModel(),
    reportViewModel: ReportViewModel = hiltViewModel(),
    interventionsViewModel: InterventionsViewModel = hiltViewModel(),
) {
    // A user with only an intervention role gets 403 on the tasks, a worker on the interventions.
    val tabs = remember(account) {
        Tab.entries.filter {
            when (it) {
                Tab.WEEK, Tab.REPORT -> account.canSeeTasks
                Tab.INTERVENTIONS -> account.canViewInterventions
                Tab.ACCOUNT -> true
            }
        }
    }
    var selected by rememberSaveable { mutableStateOf(tabs.first()) }
    // The roles may have changed since the last start (GET /me).
    val tab = selected.takeIf { it in tabs } ?: tabs.first()
    val week by weekViewModel.uiState.collectAsStateWithLifecycle()
    val report by reportViewModel.uiState.collectAsStateWithLifecycle()

    // When the app opens, and on the way back from a task that may have changed.
    LifecycleResumeEffect(account) {
        if (account.canSeeTasks) {
            weekViewModel.onResume()
            reportViewModel.refresh()
        }
        if (account.canViewInterventions) interventionsViewModel.refresh()
        onPauseOrDispose {}
    }
    BackHandler(enabled = tab != tabs.first()) { selected = tabs.first() }

    Scaffold(
        contentWindowInsets = WindowInsets(0.dp),
        bottomBar = {
            // The filter screen of the interventions takes the whole screen.
            if (tab != Tab.INTERVENTIONS || interventionsViewModel.uiState.draft == null) NavigationBar {
                tabs.forEach { item ->
                    NavigationBarItem(
                        selected = tab == item,
                        onClick = { selected = item },
                        icon = {
                            BadgedBox(
                                badge = {
                                    if (item == Tab.REPORT && report.total > 0) {
                                        Badge { Text(if (report.total > 99) "99+" else report.total.toString()) }
                                    }
                                },
                            ) { Icon(item.icon, contentDescription = null) }
                        },
                        label = { Text(stringResource(item.label)) },
                    )
                }
            }
        },
    ) { padding ->
        Box(
            Modifier
                .padding(padding)
                .consumeWindowInsets(padding),
        ) {
            when (tab) {
                Tab.WEEK -> WeekScreen(
                    state = week,
                    canManage = account.canManageTasks,
                    onShowWeek = weekViewModel::showWeek,
                    onRefresh = weekViewModel::refresh,
                    onOpenTask = onOpenTask,
                    onFeedback = onFeedback,
                    onCreateTask = onCreateTask,
                )

                Tab.REPORT -> ReportScreen(
                    state = report,
                    onRefresh = reportViewModel::refresh,
                    onLoadMore = reportViewModel::loadMore,
                    onOpenTask = onOpenTask,
                    onFeedback = onFeedback,
                )

                Tab.INTERVENTIONS -> InterventionsScreen(
                    state = interventionsViewModel.uiState,
                    onRefresh = interventionsViewModel::refresh,
                    onLoadMore = interventionsViewModel::loadMore,
                    onPreset = interventionsViewModel::showPreset,
                    onOpenFilters = interventionsViewModel::openFilters,
                    onDraftChange = interventionsViewModel::updateDraft,
                    onDraftSortChange = interventionsViewModel::updateDraftSort,
                    onResetDraft = interventionsViewModel::resetDraft,
                    onApplyDraft = interventionsViewModel::applyDraft,
                    onCloseFilters = interventionsViewModel::closeFilters,
                    onRetryOptions = interventionsViewModel::loadOptions,
                    onOpenIntervention = onOpenIntervention,
                    canCreate = account.canCreateInterventions,
                    onCreate = onCreateIntervention,
                )

                Tab.ACCOUNT -> AccountScreen(account)
            }
        }
    }
}
