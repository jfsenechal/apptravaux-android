package be.marche.travaux.ui.intervention

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import be.marche.travaux.core.ApiFailure
import be.marche.travaux.core.ApiResult
import be.marche.travaux.data.files.DocumentFiles
import be.marche.travaux.data.files.PickedFile
import be.marche.travaux.data.remote.dto.InterventionDocument
import be.marche.travaux.data.repository.DocumentRepository
import be.marche.travaux.ui.navigation.InterventionRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** What the screen tells once, then forgets. */
sealed interface DocumentMessage {
    data object Uploaded : DocumentMessage
    data object Deleted : DocumentMessage
    data object TooLarge : DocumentMessage
    data object WrongType : DocumentMessage
    data object Unreadable : DocumentMessage

    /** The server refused the file: wrong type or too large, read from its content. */
    data object Refused : DocumentMessage
    data class Failure(val error: ApiFailure) : DocumentMessage
}

/** A downloaded document, to hand to another app. */
data class OpenDocument(val uri: Uri, val mimeType: String)

data class DocumentsUiState(
    val documents: List<InterventionDocument>? = null,
    val failure: ApiFailure? = null,
    val isUploading: Boolean = false,
    val openingId: Long? = null,
    val deletingId: Long? = null,
    val message: DocumentMessage? = null,
    val open: OpenDocument? = null,
)

/** The "Pièces jointes" tab of the intervention screen. */
@HiltViewModel
class DocumentsViewModel @Inject constructor(
    private val repository: DocumentRepository,
    private val files: DocumentFiles,
    private val savedState: SavedStateHandle,
) : ViewModel() {

    private val interventionId = savedState.toRoute<InterventionRoute>().id

    private val _uiState = MutableStateFlow(DocumentsUiState())
    val uiState: StateFlow<DocumentsUiState> = _uiState.asStateFlow()

    /** A list read before a change must not replace the list after it. */
    private var generation = 0

    fun refresh() {
        val current = ++generation
        _uiState.update { it.copy(failure = null) }
        viewModelScope.launch {
            val result = repository.list(interventionId)
            if (current != generation) return@launch
            when (result) {
                is ApiResult.Success -> _uiState.update { it.copy(documents = result.data) }
                is ApiResult.Failure -> _uiState.update { it.copy(failure = result.error) }
            }
        }
    }

    /** Where the camera app writes the photo. Kept if Android stops the app meanwhile. */
    fun newPhoto(): Uri = files.newPhoto().also { savedState[PENDING_PHOTO] = it.toString() }

    fun onPhotoTaken(taken: Boolean) {
        val uri = savedState.get<String>(PENDING_PHOTO)?.let(Uri::parse) ?: return
        savedState.remove<String>(PENDING_PHOTO)
        if (taken) upload(uri)
    }

    fun upload(uri: Uri) {
        if (_uiState.value.isUploading) return
        _uiState.update { it.copy(isUploading = true, message = null) }
        viewModelScope.launch {
            val message = when (val picked = files.read(uri)) {
                PickedFile.TooLarge -> DocumentMessage.TooLarge
                PickedFile.WrongType -> DocumentMessage.WrongType
                PickedFile.Unreadable -> DocumentMessage.Unreadable
                is PickedFile.Ready -> when (val result = repository.upload(interventionId, picked.upload)) {
                    is ApiResult.Success -> {
                        generation++
                        _uiState.update { it.copy(documents = listOf(result.data) + it.documents.orEmpty()) }
                        DocumentMessage.Uploaded
                    }

                    is ApiResult.Failure -> {
                        val error = result.error
                        if (error is ApiFailure.Invalid && error.has("file")) {
                            DocumentMessage.Refused
                        } else {
                            DocumentMessage.Failure(error)
                        }
                    }
                }
            }
            _uiState.update { it.copy(isUploading = false, message = message) }
        }
    }

    fun open(document: InterventionDocument) {
        if (_uiState.value.openingId != null) return
        _uiState.update { it.copy(openingId = document.id, message = null) }
        viewModelScope.launch {
            val result = repository.download(interventionId, document, files.downloadTarget(document))
            _uiState.update {
                when (result) {
                    is ApiResult.Success -> it.copy(
                        openingId = null,
                        open = OpenDocument(files.shareable(result.data), document.mimeType),
                    )

                    is ApiResult.Failure -> it.copy(openingId = null, message = DocumentMessage.Failure(result.error))
                }
            }
            if (result is ApiResult.Failure && result.error == ApiFailure.NotFound) refresh()
        }
    }

    fun delete(document: InterventionDocument) {
        if (_uiState.value.deletingId != null) return
        _uiState.update { it.copy(deletingId = document.id, message = null) }
        viewModelScope.launch {
            val result = repository.delete(interventionId, document.id)
            // Already gone counts as deleted.
            val gone = result is ApiResult.Success || (result as? ApiResult.Failure)?.error == ApiFailure.NotFound
            if (gone) generation++
            _uiState.update {
                it.copy(
                    deletingId = null,
                    documents = if (gone) it.documents?.filterNot { d -> d.id == document.id } else it.documents,
                    message = if (gone) DocumentMessage.Deleted else DocumentMessage.Failure((result as ApiResult.Failure).error),
                )
            }
        }
    }

    fun messageShown() = _uiState.update { it.copy(message = null) }

    fun opened() = _uiState.update { it.copy(open = null) }

    private companion object {
        const val PENDING_PHOTO = "pendingPhoto"
    }
}
