package be.marche.travaux.ui.week

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import be.marche.travaux.core.ApiFailure
import be.marche.travaux.core.ApiResult
import be.marche.travaux.core.startOfWeek
import be.marche.travaux.data.remote.dto.PlanningEntry
import be.marche.travaux.data.repository.PlanningRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

data class WeekUiState(
    val monday: LocalDate,
    val today: LocalDate,
    /** Null until the week has been read once. */
    val entries: List<PlanningEntry>? = null,
    val isRefreshing: Boolean = false,
    val failure: ApiFailure? = null,
)

@HiltViewModel
class WeekViewModel @Inject constructor(
    private val planning: PlanningRepository,
    private val savedState: SavedStateHandle,
) : ViewModel() {

    /** Weeks already read, shown at once when coming back to them. */
    private val weeks = mutableMapOf<LocalDate, List<PlanningEntry>>()
    private var loading: Job? = null

    private val _uiState = MutableStateFlow(
        LocalDate.now().let { today ->
            WeekUiState(savedState.get<String>(MONDAY)?.let(LocalDate::parse) ?: today.startOfWeek(), today)
        },
    )
    val uiState: StateFlow<WeekUiState> = _uiState.asStateFlow()

    /** The app can stay open for days: follow the current week unless another one was chosen. */
    fun onResume() {
        val state = _uiState.value
        val today = LocalDate.now()
        val wasCurrentWeek = state.monday == state.today.startOfWeek()
        _uiState.update { it.copy(today = today) }
        if (wasCurrentWeek && state.monday != today.startOfWeek()) showWeek(today) else refresh()
    }

    fun showWeek(day: LocalDate) {
        val monday = day.startOfWeek()
        savedState[MONDAY] = monday.toString()
        _uiState.update { it.copy(monday = monday, entries = weeks[monday], failure = null) }
        refresh()
    }

    fun refresh() {
        val monday = _uiState.value.monday
        loading?.cancel()
        _uiState.update { it.copy(isRefreshing = true) }
        loading = viewModelScope.launch {
            val result = planning.week(monday)
            if (result is ApiResult.Success) weeks[monday] = result.data
            _uiState.update {
                it.copy(
                    entries = weeks[monday],
                    isRefreshing = false,
                    failure = (result as? ApiResult.Failure)?.error,
                )
            }
        }
    }

    private companion object {
        const val MONDAY = "monday"
    }
}
