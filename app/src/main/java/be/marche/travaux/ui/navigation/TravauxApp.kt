package be.marche.travaux.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.lifecycle.viewModelScope
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import be.marche.travaux.data.auth.AuthState
import be.marche.travaux.data.remote.dto.Account
import be.marche.travaux.data.repository.AuthRepository
import be.marche.travaux.ui.auth.LoginScreen
import be.marche.travaux.ui.feedback.FeedbackScreen
import be.marche.travaux.ui.form.TaskFormScreen
import be.marche.travaux.ui.intervention.InterventionFormScreen
import be.marche.travaux.ui.intervention.InterventionScreen
import be.marche.travaux.ui.main.MainScreen
import be.marche.travaux.ui.task.TaskScreen
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import javax.inject.Inject

@Serializable
data object MainRoute

@Serializable
data class TaskRoute(val id: Long)

@Serializable
data class InterventionRoute(val id: Long)

/** Creates an intervention, or changes the intervention [id]. */
@Serializable
data class InterventionFormRoute(val id: Long? = null)

@Serializable
data class FeedbackRoute(val id: Long)

/** Creates a task on [date] (`YYYY-MM-DD`), or changes the task [id]. */
@Serializable
data class TaskFormRoute(val id: Long? = null, val date: String? = null)

@HiltViewModel
class AppViewModel @Inject constructor(auth: AuthRepository) : ViewModel() {
    val authState: StateFlow<AuthState> = auth.state

    init {
        viewModelScope.launch { auth.checkSession() }
    }
}

@Composable
fun TravauxApp(viewModel: AppViewModel = hiltViewModel()) {
    val authState by viewModel.authState.collectAsStateWithLifecycle()

    when (val state = authState) {
        is AuthState.SignedOut -> LoginScreen(sessionExpired = state.expired)
        // A new session starts with a new navigation, without the screens of the previous account.
        is AuthState.SignedIn -> key(state.session.token) { SignedInNavigation(state.session.account) }
    }
}

@Composable
private fun SignedInNavigation(account: Account) {
    val navController = rememberNavController()

    NavHost(navController, startDestination = MainRoute) {
        composable<MainRoute> {
            MainScreen(
                account = account,
                onOpenTask = { navController.navigate(TaskRoute(it)) { launchSingleTop = true } },
                onFeedback = { navController.navigate(FeedbackRoute(it)) { launchSingleTop = true } },
                onCreateTask = { date ->
                    navController.navigate(TaskFormRoute(date = date.toString())) { launchSingleTop = true }
                },
                onOpenIntervention = { navController.navigate(InterventionRoute(it)) { launchSingleTop = true } },
                onCreateIntervention = { navController.navigate(InterventionFormRoute()) { launchSingleTop = true } },
            )
        }
        composable<TaskRoute> {
            TaskScreen(
                onBack = dropUnlessResumed { navController.popBackStack() },
                onDeleted = { navController.popBackStack(MainRoute, inclusive = false) },
                onFeedback = { navController.navigate(FeedbackRoute(it)) { launchSingleTop = true } },
                onEdit = { navController.navigate(TaskFormRoute(id = it)) { launchSingleTop = true } },
            )
        }
        composable<InterventionRoute> {
            InterventionScreen(
                canAdd = account.canCreateInterventions,
                onBack = dropUnlessResumed { navController.popBackStack() },
                onEdit = { navController.navigate(InterventionFormRoute(id = it)) { launchSingleTop = true } },
                onDeleted = { navController.popBackStack(MainRoute, inclusive = false) },
            )
        }
        composable<InterventionFormRoute> {
            InterventionFormScreen(onDone = dropUnlessResumed { navController.popBackStack() })
        }
        composable<FeedbackRoute> {
            FeedbackScreen(onDone = dropUnlessResumed { navController.popBackStack() })
        }
        composable<TaskFormRoute> {
            TaskFormScreen(onDone = dropUnlessResumed { navController.popBackStack() })
        }
    }
}
