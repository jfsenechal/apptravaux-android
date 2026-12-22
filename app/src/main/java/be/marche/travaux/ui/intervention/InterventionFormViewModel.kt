package be.marche.travaux.ui.intervention

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import be.marche.travaux.core.ApiFailure
import be.marche.travaux.core.ApiResult
import be.marche.travaux.data.remote.dto.Intervention
import be.marche.travaux.data.remote.dto.InterventionOptions
import be.marche.travaux.data.remote.dto.NamedRef
import be.marche.travaux.data.remote.dto.SaveIntervention
import be.marche.travaux.data.remote.dto.StatusOption
import be.marche.travaux.data.repository.InterventionRepository
import be.marche.travaux.ui.navigation.InterventionFormRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.launch

const val MIN_INTERVENTION_TITLE = 5
const val MAX_INTERVENTION_TITLE = 255

/** Up to 9999999.99, with a dot or a comma. */
private val COST = Regex("""\d{1,7}([.,]\d{1,2})?""")

/** What the person types. The costs are kept as typed, with a comma. */
data class InterventionDraft(
    val title: String = "",
    val description: String = "",
    val categoryId: Long? = null,
    val priorityId: Long? = null,
    val statusId: Long? = null,
    val domainId: Long? = null,
    val buildingId: Long? = null,
    val serviceId: Long? = null,
    val introducedOn: LocalDate = LocalDate.now(),
    val reminderOn: LocalDate? = null,
    val assignment: String = "",
    val executionOn: LocalDate? = null,
    val submittedOn: LocalDate? = null,
    val isTransmitted: Boolean = false,
    val isAssignedToPrivate: Boolean = false,
    val needsVisit: Boolean = false,
    val solution: String = "",
    val solvedOn: LocalDate? = null,
    val labourCost: String = "",
    val materialCost: String = "",
) {
    val isTitleValid: Boolean get() = title.trim().length in MIN_INTERVENTION_TITLE..MAX_INTERVENTION_TITLE
    val isDescriptionValid: Boolean get() = description.isNotBlank()
    val isLabourCostValid: Boolean get() = isCostValid(labourCost)
    val isMaterialCostValid: Boolean get() = isCostValid(materialCost)

    /** Null while a required field is missing or a cost is not a valid amount. */
    fun toRequest(): SaveIntervention? {
        val category = categoryId ?: return null
        val priority = priorityId ?: return null
        val status = statusId ?: return null
        if (!isTitleValid || !isDescriptionValid || !isLabourCostValid || !isMaterialCostValid) return null
        return SaveIntervention(
            title = title.trim(),
            description = description.trim(),
            categoryId = category,
            priorityId = priority,
            statusId = status,
            domainId = domainId,
            buildingId = buildingId,
            serviceId = serviceId,
            introducedOn = introducedOn,
            reminderOn = reminderOn,
            assignment = assignment.trim().ifEmpty { null },
            executionOn = executionOn,
            submittedOn = submittedOn,
            isTransmitted = isTransmitted,
            isAssignedToPrivate = isAssignedToPrivate,
            needsVisit = needsVisit,
            solution = solution.trim().ifEmpty { null },
            solvedOn = solvedOn,
            labourCost = labourCost.toCost(),
            materialCost = materialCost.toCost(),
        )
    }

    companion object {
        /** The panel's preselected values. */
        fun new(options: InterventionOptions) = InterventionDraft(
            categoryId = options.defaults.categoryId,
            priorityId = options.defaults.priorityId,
            statusId = options.defaults.statusId,
        )

        fun of(intervention: Intervention) = InterventionDraft(
            title = intervention.title,
            description = intervention.description.orEmpty(),
            categoryId = intervention.category?.id,
            priorityId = intervention.priority?.id,
            statusId = intervention.status?.id,
            domainId = intervention.domain?.id,
            buildingId = intervention.building?.id,
            serviceId = intervention.service?.id,
            introducedOn = intervention.introducedOn,
            reminderOn = intervention.reminderOn,
            assignment = intervention.assignment.orEmpty(),
            executionOn = intervention.executionOn,
            submittedOn = intervention.submittedOn,
            isTransmitted = intervention.isTransmitted,
            isAssignedToPrivate = intervention.isAssignedToPrivate,
            needsVisit = intervention.needsVisit,
            solution = intervention.solution.orEmpty(),
            solvedOn = intervention.solvedOn,
            labourCost = intervention.labourCost.orEmpty().replace('.', ','),
            materialCost = intervention.materialCost.orEmpty().replace('.', ','),
        )
    }
}

private fun isCostValid(text: String): Boolean = text.isBlank() || COST.matches(text.trim())

/** Empty: no cost. Sent with a dot, as the server expects. */
private fun String.toCost(): String? = trim().ifEmpty { null }?.replace(',', '.')

data class InterventionFormUiState(
    val isNew: Boolean,
    val draft: InterventionDraft = InterventionDraft(),
    /** Draft as it was when the form opened. */
    val initial: InterventionDraft = draft,
    /** Null until the form is ready. */
    val options: InterventionOptions? = null,
    val isSaving: Boolean = false,
    val showErrors: Boolean = false,
    val failure: ApiFailure? = null,
    val isSaved: Boolean = false,
) {
    val hasChanges: Boolean get() = !isSaved && options != null && draft != initial
}

@HiltViewModel
class InterventionFormViewModel @Inject constructor(
    private val interventions: InterventionRepository,
    savedState: SavedStateHandle,
) : ViewModel() {

    private val id = savedState.toRoute<InterventionFormRoute>().id

    /** Compose state, not a flow: a text field must get back what is typed at once, or fast typing is scrambled. */
    var uiState by mutableStateOf(InterventionFormUiState(isNew = id == null))
        private set

    private inline fun update(change: (InterventionFormUiState) -> InterventionFormUiState) {
        uiState = change(uiState)
    }

    init {
        load()
    }

    fun load() {
        update { it.copy(failure = null) }
        viewModelScope.launch {
            // Read again: someone else may have changed it.
            val intervention = id?.let { id ->
                when (val result = interventions.intervention(id)) {
                    is ApiResult.Success -> result.data
                    is ApiResult.Failure -> return@launch fail(result.error)
                }
            }
            when (val result = interventions.options()) {
                is ApiResult.Failure -> fail(result.error)
                is ApiResult.Success -> update {
                    val draft = intervention?.let(InterventionDraft::of) ?: InterventionDraft.new(result.data)
                    it.copy(draft = draft, initial = draft, options = result.data.including(intervention))
                }
            }
        }
    }

    fun edit(change: (InterventionDraft) -> InterventionDraft) =
        update { if (it.isSaving) it else it.copy(draft = change(it.draft), failure = null) }

    fun save() {
        val state = uiState
        if (state.isSaving || state.isSaved || state.options == null) return
        val request = state.draft.toRequest()
        if (request == null) {
            update { it.copy(showErrors = true) }
            return
        }
        update { it.copy(isSaving = true, failure = null) }
        viewModelScope.launch {
            when (val result = interventions.save(id, request)) {
                is ApiResult.Success -> update { it.copy(isSaving = false, isSaved = true) }
                is ApiResult.Failure -> fail(result.error)
            }
        }
    }

    private fun fail(failure: ApiFailure) = update { it.copy(isSaving = false, failure = failure) }

    /**
     * Only the statuses this user may pick, and the current choices of the intervention, even those
     * the server no longer offers.
     */
    private fun InterventionOptions.including(intervention: Intervention?): InterventionOptions {
        intervention ?: return copy(statuses = statusesFor(null))
        val status = intervention.status
        val priority = intervention.priority
        val withCurrent = if (status == null || statuses.any { it.id == status.id }) {
            this
        } else {
            copy(statuses = statuses + StatusOption(status.id, status.name))
        }
        return copy(
            statuses = withCurrent.statusesFor(status?.id),
            priorities = if (priority == null || priorities.any { it.id == priority.id }) priorities else priorities + priority,
            categories = categories.with(intervention.category),
            domains = domains.with(intervention.domain),
            buildings = buildings.with(intervention.building),
            services = services.with(intervention.service),
        )
    }

    private fun List<NamedRef>.with(ref: NamedRef?): List<NamedRef> =
        if (ref == null || any { it.id == ref.id }) this else listOf(ref) + this
}
