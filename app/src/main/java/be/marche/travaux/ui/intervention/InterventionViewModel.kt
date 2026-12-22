package be.marche.travaux.ui.intervention

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import be.marche.travaux.core.ApiFailure
import be.marche.travaux.core.ApiResult
import be.marche.travaux.data.remote.dto.Intervention
import be.marche.travaux.data.repository.InterventionRepository
import be.marche.travaux.ui.navigation.InterventionRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class InterventionUiState(
    val intervention: Intervention? = null,
    val failure: ApiFailure? = null,
    val isDeleting: Boolean = false,
    val isDeleted: Boolean = false,
)

@HiltViewModel
class InterventionViewModel @Inject constructor(
    private val interventions: InterventionRepository,
    savedState: SavedStateHandle,
) : ViewModel() {

    private val id = savedState.toRoute<InterventionRoute>().id

    private val _uiState = MutableStateFlow(InterventionUiState(intervention = interventions.known(id)))
    val uiState: StateFlow<InterventionUiState> = _uiState.asStateFlow()

    fun refresh() {
        _uiState.update { it.copy(failure = null) }
        viewModelScope.launch {
            when (val result = interventions.intervention(id)) {
                is ApiResult.Success -> _uiState.update { it.copy(intervention = result.data) }
                is ApiResult.Failure -> onFailure(result.error)
            }
        }
    }

    fun delete() {
        if (_uiState.value.isDeleting) return
        _uiState.update { it.copy(isDeleting = true, failure = null) }
        viewModelScope.launch {
            when (val result = interventions.delete(id)) {
                is ApiResult.Success -> _uiState.update { it.copy(isDeleted = true) }
                is ApiResult.Failure -> {
                    _uiState.update { it.copy(isDeleting = false) }
                    // 403 here means this user may not delete it: it is still visible.
                    if (result.error == ApiFailure.Forbidden) {
                        _uiState.update { it.copy(failure = result.error) }
                    } else {
                        onFailure(result.error)
                    }
                }
            }
        }
    }

    private fun onFailure(failure: ApiFailure) = _uiState.update {
        // Deleted, or no longer visible to this user: do not keep showing it.
        val gone = failure == ApiFailure.NotFound || failure == ApiFailure.Forbidden
        it.copy(failure = failure, intervention = if (gone) null else it.intervention)
    }
}
