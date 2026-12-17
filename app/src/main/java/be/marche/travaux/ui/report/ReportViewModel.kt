package be.marche.travaux.ui.report

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import be.marche.travaux.core.ApiFailure
import be.marche.travaux.core.ApiResult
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

data class ReportUiState(
    val today: LocalDate = LocalDate.now(),
    /** Null until the list has been read once. */
    val entries: List<PlanningEntry>? = null,
    val total: Int = 0,
    val nextPage: Int? = null,
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val failure: ApiFailure? = null,
)

@HiltViewModel
class ReportViewModel @Inject constructor(private val planning: PlanningRepository) : ViewModel() {

    private var loading: Job? = null

    private val _uiState = MutableStateFlow(ReportUiState())
    val uiState: StateFlow<ReportUiState> = _uiState.asStateFlow()

    fun refresh() {
        _uiState.update { it.copy(today = LocalDate.now(), isRefreshing = true, isLoadingMore = false) }
        load(page = 1)
    }

    fun loadMore() {
        val state = _uiState.value
        val page = state.nextPage ?: return
        if (state.isRefreshing || state.isLoadingMore) return
        _uiState.update { it.copy(isLoadingMore = true) }
        load(page)
    }

    private fun load(page: Int) {
        loading?.cancel()
        loading = viewModelScope.launch {
            val result = planning.awaitingFeedback(page)
            _uiState.update { state ->
                when (result) {
                    is ApiResult.Success -> {
                        val previous = if (page == 1) emptyList() else state.entries.orEmpty()
                        val meta = result.data.meta
                        state.copy(
                            entries = (previous + result.data.data).distinctBy { it.id },
                            total = meta.total,
                            nextPage = (meta.currentPage + 1).takeIf { meta.currentPage < meta.lastPage },
                            failure = null,
                        )
                    }

                    is ApiResult.Failure -> state.copy(failure = result.error)
                }.copy(isRefreshing = false, isLoadingMore = false)
            }
        }
    }
}
