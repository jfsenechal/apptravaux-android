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
import be.marche.travaux.data.remote.dto.FollowUp
import be.marche.travaux.data.repository.FollowUpRepository
import be.marche.travaux.ui.navigation.InterventionRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

/** The follow-up being written: new when [followUpId] is null. */
data class FollowUpEditor(
    val followUpId: Long?,
    val content: String,
    val showErrors: Boolean = false,
    val isSaving: Boolean = false,
    /** Refused by the server, other than the content. */
    val failure: ApiFailure? = null,
    val rejectedByServer: Boolean = false,
) {
    val contentError: Boolean
        get() = rejectedByServer || (showErrors && (content.isBlank() || content.trim().length > FollowUpRepository.MAX_LENGTH))
}

data class FollowUpsUiState(
    val followUps: List<FollowUp>? = null,
    val failure: ApiFailure? = null,
    /** A deletion that failed. */
    val actionFailure: ApiFailure? = null,
    val editor: FollowUpEditor? = null,
    val deletingId: Long? = null,
)

/** The "Suivis" tab of the intervention screen. A text field: see the conventions of CLAUDE.md. */
@HiltViewModel
class FollowUpsViewModel @Inject constructor(
    private val repository: FollowUpRepository,
    savedState: SavedStateHandle,
) : ViewModel() {

    private val interventionId = savedState.toRoute<InterventionRoute>().id

    var uiState by mutableStateOf(FollowUpsUiState())
        private set

    /** A list read before a change must not replace the list after it. */
    private var generation = 0

    fun refresh() {
        val current = ++generation
        uiState = uiState.copy(failure = null)
        viewModelScope.launch {
            val result = repository.list(interventionId)
            if (current != generation) return@launch
            uiState = when (result) {
                is ApiResult.Success -> uiState.copy(followUps = result.data)
                is ApiResult.Failure -> uiState.copy(failure = result.error)
            }
        }
    }

    fun startNew() {
        uiState = uiState.copy(editor = FollowUpEditor(followUpId = null, content = ""), actionFailure = null)
    }

    fun startEdit(followUp: FollowUp) {
        uiState = uiState.copy(editor = FollowUpEditor(followUp.id, followUp.content), actionFailure = null)
    }

    fun onContentChange(content: String) {
        val editor = uiState.editor ?: return
        uiState = uiState.copy(editor = editor.copy(content = content, rejectedByServer = false))
    }

    fun cancelEdit() {
        if (uiState.editor?.isSaving == true) return
        uiState = uiState.copy(editor = null)
    }

    fun save() {
        val editor = uiState.editor ?: return
        if (editor.isSaving) return
        val checked = editor.copy(showErrors = true, failure = null)
        if (checked.contentError) {
            uiState = uiState.copy(editor = checked)
            return
        }
        uiState = uiState.copy(editor = checked.copy(isSaving = true))
        viewModelScope.launch {
            when (val result = repository.save(interventionId, editor.followUpId, editor.content.trim())) {
                is ApiResult.Success -> {
                    generation++
                    val saved = result.data
                    val list = uiState.followUps.orEmpty()
                    uiState = uiState.copy(
                        editor = null,
                        followUps = if (editor.followUpId == null) {
                            listOf(saved) + list
                        } else {
                            list.map { if (it.id == saved.id) saved else it }
                        },
                    )
                }

                is ApiResult.Failure -> {
                    val error = result.error
                    val rejected = error is ApiFailure.Invalid && error.has("content")
                    uiState = uiState.copy(
                        editor = uiState.editor?.copy(
                            isSaving = false,
                            rejectedByServer = rejected,
                            failure = error.takeUnless { rejected },
                        ),
                    )
                    if (error == ApiFailure.NotFound) refresh()
                }
            }
        }
    }

    fun delete(followUp: FollowUp) {
        if (uiState.deletingId != null) return
        uiState = uiState.copy(deletingId = followUp.id, actionFailure = null)
        viewModelScope.launch {
            val result = repository.delete(interventionId, followUp.id)
            // Already gone counts as deleted.
            val gone = result is ApiResult.Success || (result as? ApiResult.Failure)?.error == ApiFailure.NotFound
            if (gone) generation++
            uiState = uiState.copy(
                deletingId = null,
                followUps = if (gone) uiState.followUps?.filterNot { it.id == followUp.id } else uiState.followUps,
                actionFailure = if (gone) null else (result as ApiResult.Failure).error,
            )
        }
    }

    fun dismissActionFailure() {
        uiState = uiState.copy(actionFailure = null)
    }
}
