package be.marche.travaux.ui.task

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import be.marche.travaux.core.ApiFailure
import be.marche.travaux.core.ApiResult
import be.marche.travaux.data.remote.dto.PlanningEntry
import be.marche.travaux.data.repository.PlanningRepository
import be.marche.travaux.ui.navigation.TaskRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class TaskUiState(
    val entry: PlanningEntry? = null,
    val failure: ApiFailure? = null,
    val isDeleting: Boolean = false,
    val isDeleted: Boolean = false,
)

@HiltViewModel
class TaskViewModel @Inject constructor(
    private val planning: PlanningRepository,
    savedState: SavedStateHandle,
) : ViewModel() {

    private val id = savedState.toRoute<TaskRoute>().id

    private val _uiState = MutableStateFlow(TaskUiState(entry = planning.known(id)))
    val uiState: StateFlow<TaskUiState> = _uiState.asStateFlow()

    fun refresh() {
        _uiState.update { it.copy(failure = null) }
        viewModelScope.launch {
            when (val result = planning.entry(id)) {
                is ApiResult.Success -> _uiState.update { it.copy(entry = result.data) }
                is ApiResult.Failure -> onFailure(result.error)
            }
        }
    }

    fun delete() {
        if (_uiState.value.isDeleting) return
        _uiState.update { it.copy(isDeleting = true, failure = null) }
        viewModelScope.launch {
            when (val result = planning.delete(id)) {
                is ApiResult.Success -> _uiState.update { it.copy(isDeleted = true) }
                is ApiResult.Failure -> {
                    _uiState.update { it.copy(isDeleting = false) }
                    onFailure(result.error)
                }
            }
        }
    }

    private fun onFailure(failure: ApiFailure) = _uiState.update {
        // Do not keep showing a task that is gone.
        it.copy(failure = failure, entry = if (failure == ApiFailure.NotFound) null else it.entry)
    }
}
