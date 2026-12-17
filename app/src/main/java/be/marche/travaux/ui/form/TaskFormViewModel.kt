package be.marche.travaux.ui.form

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import be.marche.travaux.core.ApiFailure
import be.marche.travaux.core.ApiResult
import be.marche.travaux.data.remote.dto.NamedRef
import be.marche.travaux.data.remote.dto.Period
import be.marche.travaux.data.remote.dto.PlanningEntry
import be.marche.travaux.data.remote.dto.PlanningOptions
import be.marche.travaux.data.remote.dto.SaveEntry
import be.marche.travaux.data.remote.dto.TeamOption
import be.marche.travaux.data.repository.PlanningRepository
import be.marche.travaux.ui.navigation.TaskFormRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.launch

const val MIN_DESCRIPTION = 5
const val MAX_LOCATION = 255

/** What the person types. */
data class TaskDraft(
    val date: LocalDate,
    val period: Period = Period.FULL_DAY,
    /** Null until chosen, as on the admin panel. */
    val isEligible: Boolean? = null,
    val description: String = "",
    val locations: List<String> = emptyList(),
    val teamId: Long? = null,
    val employeeIds: List<Long> = emptyList(),
) {
    val isDescriptionValid: Boolean get() = description.trim().length >= MIN_DESCRIPTION

    /** Null while a required field is missing. */
    fun toRequest(): SaveEntry? {
        val eligible = isEligible ?: return null
        if (!isDescriptionValid || employeeIds.isEmpty()) return null
        return SaveEntry(date, period, eligible, description.trim(), locations, teamId, employeeIds)
    }
}

data class TaskFormUiState(
    val isNew: Boolean,
    val draft: TaskDraft,
    /** Draft as it was when the form opened. */
    val initial: TaskDraft = draft,
    /** Null until the form is ready. */
    val options: PlanningOptions? = null,
    val isSaving: Boolean = false,
    val showErrors: Boolean = false,
    val failure: ApiFailure? = null,
    val warnings: List<String> = emptyList(),
    val isSaved: Boolean = false,
) {
    val hasChanges: Boolean get() = !isSaved && draft != initial
}

@HiltViewModel
class TaskFormViewModel @Inject constructor(
    private val planning: PlanningRepository,
    savedState: SavedStateHandle,
) : ViewModel() {

    private val route = savedState.toRoute<TaskFormRoute>()

    /** Compose state, not a flow: a text field must get back what is typed at once, or fast typing is scrambled. */
    var uiState by mutableStateOf(
        TaskFormUiState(
            isNew = route.id == null,
            draft = TaskDraft(date = route.date?.let(LocalDate::parse) ?: LocalDate.now()),
        ),
    )
        private set

    private inline fun update(change: (TaskFormUiState) -> TaskFormUiState) {
        uiState = change(uiState)
    }

    init {
        load()
    }

    fun load() {
        update { it.copy(failure = null) }
        viewModelScope.launch {
            val entry = route.id?.let { id ->
                when (val result = planning.entry(id)) {
                    is ApiResult.Success -> result.data
                    is ApiResult.Failure -> return@launch fail(result.error)
                }
            }
            when (val result = planning.options()) {
                is ApiResult.Failure -> fail(result.error)
                is ApiResult.Success -> update {
                    val draft = entry?.toDraft() ?: it.draft
                    it.copy(draft = draft, initial = draft, options = result.data.including(entry))
                }
            }
        }
    }

    fun edit(change: (TaskDraft) -> TaskDraft) =
        update { if (it.isSaving) it else it.copy(draft = change(it.draft), failure = null) }

    /** A team brings its workers and its usual need for feedback; both can still be changed. */
    fun chooseTeam(team: TeamOption?) = edit {
        if (team == null) {
            it.copy(teamId = null)
        } else {
            it.copy(teamId = team.id, isEligible = team.defaultEligible, employeeIds = team.employeeIds)
        }
    }

    fun save() {
        val state = uiState
        if (state.isSaving || state.isSaved) return
        val request = state.draft.toRequest()
        if (request == null) {
            update { it.copy(showErrors = true) }
            return
        }
        update { it.copy(isSaving = true, failure = null) }
        viewModelScope.launch {
            when (val result = planning.save(route.id, request)) {
                is ApiResult.Success ->
                    update { it.copy(isSaving = false, isSaved = true, warnings = result.data.warnings) }

                is ApiResult.Failure -> fail(result.error)
            }
        }
    }

    private fun fail(failure: ApiFailure) = update { it.copy(isSaving = false, failure = failure) }

    private fun PlanningEntry.toDraft() = TaskDraft(
        date = date,
        period = period,
        isEligible = isEligible,
        description = description,
        locations = locations,
        teamId = team?.id,
        employeeIds = employees.map { it.id },
    )

    /** Keeps the workers of the task in the choices, whatever the server offers. */
    private fun PlanningOptions.including(entry: PlanningEntry?): PlanningOptions {
        val missing: List<NamedRef> = entry?.employees.orEmpty().filter { worker -> employees.none { it.id == worker.id } }
        return if (missing.isEmpty()) this else copy(employees = missing + employees)
    }
}
