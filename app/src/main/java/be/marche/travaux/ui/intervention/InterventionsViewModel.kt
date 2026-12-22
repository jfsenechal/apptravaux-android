package be.marche.travaux.ui.intervention

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import be.marche.travaux.core.ApiFailure
import be.marche.travaux.core.ApiResult
import be.marche.travaux.data.remote.dto.Intervention
import be.marche.travaux.data.remote.dto.InterventionOptions
import be.marche.travaux.data.repository.InterventionFilters
import be.marche.travaux.data.repository.InterventionRepository
import be.marche.travaux.data.repository.InterventionSort
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import javax.inject.Inject

/** The quick choices above the list, like the tabs of the panel. */
enum class InterventionPreset { MAIN, AWAITING_VALIDATION, POSTPONED, CUSTOM }

data class InterventionsUiState(
    /** Null: the panel's main list, filtered by the server's defaults. */
    val filters: InterventionFilters? = null,
    val sort: InterventionSort = InterventionSort.DEFAULT,
    /** Null until the list has been read once. */
    val items: List<Intervention>? = null,
    val total: Int = 0,
    val nextPage: Int? = null,
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val failure: ApiFailure? = null,
    /** The filters being edited, null when the list is shown. */
    val draft: InterventionFilters? = null,
    val draftSort: InterventionSort = InterventionSort.DEFAULT,
    val options: InterventionOptions? = null,
    val optionsFailure: ApiFailure? = null,
) {
    val preset: InterventionPreset
        get() = when (filters) {
            null -> InterventionPreset.MAIN
            InterventionFilters.AwaitingValidation -> InterventionPreset.AWAITING_VALIDATION
            InterventionFilters.Postponed -> InterventionPreset.POSTPONED
            else -> InterventionPreset.CUSTOM
        }
}

@HiltViewModel
class InterventionsViewModel @Inject constructor(
    private val interventions: InterventionRepository,
) : ViewModel() {

    // Not a StateFlow: the keyword field of the filters must get its value back at once.
    var uiState by mutableStateOf(InterventionsUiState())
        private set

    private var loading: Job? = null

    fun refresh() {
        uiState = uiState.copy(isRefreshing = true, isLoadingMore = false)
        load(page = 1)
    }

    fun loadMore() {
        val page = uiState.nextPage ?: return
        if (uiState.isRefreshing || uiState.isLoadingMore) return
        uiState = uiState.copy(isLoadingMore = true)
        load(page)
    }

    fun showPreset(preset: InterventionPreset) {
        val filters = when (preset) {
            InterventionPreset.MAIN -> null
            InterventionPreset.AWAITING_VALIDATION -> InterventionFilters.AwaitingValidation
            InterventionPreset.POSTPONED -> InterventionFilters.Postponed
            InterventionPreset.CUSTOM -> return openFilters()
        }
        show(filters, uiState.sort)
    }

    fun openFilters() {
        uiState = uiState.copy(draftSort = uiState.sort)
        val options = uiState.options
        if (options != null) {
            uiState = uiState.copy(draft = uiState.filters ?: InterventionFilters.mainList(options))
        } else {
            uiState = uiState.copy(draft = uiState.filters ?: InterventionFilters())
            loadOptions()
        }
    }

    fun loadOptions() {
        uiState = uiState.copy(optionsFailure = null)
        viewModelScope.launch {
            when (val result = interventions.options()) {
                is ApiResult.Success -> {
                    // Opened from the main list: start from its defaults, now that the category is known.
                    val draft = uiState.draft
                    val fromMainList = uiState.filters == null && draft == InterventionFilters()
                    uiState = uiState.copy(
                        options = result.data,
                        draft = if (fromMainList) InterventionFilters.mainList(result.data) else draft,
                    )
                }

                is ApiResult.Failure -> uiState = uiState.copy(optionsFailure = result.error)
            }
        }
    }

    fun updateDraft(draft: InterventionFilters) {
        if (uiState.draft != null) uiState = uiState.copy(draft = draft)
    }

    fun updateDraftSort(sort: InterventionSort) {
        uiState = uiState.copy(draftSort = sort)
    }

    /** Back to the filters of the main list. */
    fun resetDraft() {
        val options = uiState.options ?: return
        uiState = uiState.copy(draft = InterventionFilters.mainList(options), draftSort = InterventionSort.DEFAULT)
    }

    fun applyDraft() {
        val draft = uiState.draft ?: return
        val options = uiState.options
        // The same as the main list: let the server choose, so that the main-list chip is selected.
        val filters = if (options != null && draft == InterventionFilters.mainList(options)) null else draft
        show(filters, uiState.draftSort)
    }

    fun closeFilters() {
        uiState = uiState.copy(draft = null)
    }

    private fun show(filters: InterventionFilters?, sort: InterventionSort) {
        uiState = uiState.copy(filters = filters, sort = sort, draft = null, items = null, total = 0, nextPage = null)
        refresh()
    }

    private fun load(page: Int) {
        loading?.cancel()
        val filters = uiState.filters
        val sort = uiState.sort
        loading = viewModelScope.launch {
            val result = interventions.list(filters, sort, page)
            uiState = when (result) {
                is ApiResult.Success -> {
                    val previous = if (page == 1) emptyList() else uiState.items.orEmpty()
                    val meta = result.data.meta
                    uiState.copy(
                        items = (previous + result.data.data).distinctBy { it.id },
                        total = meta.total,
                        nextPage = (meta.currentPage + 1).takeIf { meta.currentPage < meta.lastPage },
                        failure = null,
                    )
                }

                is ApiResult.Failure -> uiState.copy(failure = result.error)
            }.copy(isRefreshing = false, isLoadingMore = false)
        }
    }
}
