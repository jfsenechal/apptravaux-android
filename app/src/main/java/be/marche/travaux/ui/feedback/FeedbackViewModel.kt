package be.marche.travaux.ui.feedback

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import be.marche.travaux.core.ApiFailure
import be.marche.travaux.core.ApiResult
import be.marche.travaux.data.remote.dto.PlanningEntry
import be.marche.travaux.data.repository.PlanningRepository
import be.marche.travaux.ui.navigation.FeedbackRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.launch

const val MAX_MINUTES = 24 * 60
const val MAX_COMMENT = 2000

/** Total minutes, or null when what was typed is not a duration between 1 minute and 24 hours. */
fun parseDuration(hours: String, minutes: String): Int? {
    val h = if (hours.isEmpty()) 0 else hours.toIntOrNull() ?: return null
    val m = if (minutes.isEmpty()) 0 else minutes.toIntOrNull() ?: return null
    if (m !in 0..59) return null
    return (h * 60 + m).takeIf { it in 1..MAX_MINUTES }
}

data class FeedbackUiState(
    val entry: PlanningEntry? = null,
    /** Starts with the date of the task. It can be in the future then, but such a date is never sent. */
    val date: LocalDate? = null,
    val hours: String = "",
    val minutes: String = "",
    val comment: String = "",
    val isSending: Boolean = false,
    /** Set once the person tried to send an incomplete form. */
    val showErrors: Boolean = false,
    val failure: ApiFailure? = null,
    val warnings: List<String> = emptyList(),
    val isSent: Boolean = false,
) {
    val duration: Int? get() = parseDuration(hours, minutes)
}

@HiltViewModel
class FeedbackViewModel @Inject constructor(
    private val planning: PlanningRepository,
    savedState: SavedStateHandle,
) : ViewModel() {

    private val id = savedState.toRoute<FeedbackRoute>().id

    /** Compose state, not a flow: a text field must get back what is typed at once, or fast typing is scrambled. */
    var uiState by mutableStateOf(FeedbackUiState())
        private set

    private inline fun update(change: (FeedbackUiState) -> FeedbackUiState) {
        uiState = change(uiState)
    }

    init {
        load()
    }

    /** Always reads the task again: a coworker may have sent a feedback in the meantime. */
    fun load() {
        update { it.copy(failure = null) }
        viewModelScope.launch {
            when (val result = planning.entry(id)) {
                is ApiResult.Success -> {
                    val entry = result.data
                    val duration = entry.durationMinutes
                    update {
                        it.copy(
                            entry = entry,
                            date = entry.date,
                            hours = duration?.let { total -> (total / 60).toString() }.orEmpty(),
                            minutes = duration?.let { total -> (total % 60).toString() }.orEmpty(),
                            comment = entry.feedbackComment.orEmpty(),
                            // The task may have changed since its button was shown.
                            failure = ApiFailure.Forbidden.takeUnless { entry.can.giveFeedback },
                        )
                    }
                }

                is ApiResult.Failure -> update { it.copy(failure = result.error) }
            }
        }
    }

    fun onDateChange(date: LocalDate) = update { it.copy(date = date, failure = null) }

    fun onHoursChange(value: String) = onDurationChange { it.copy(hours = value.digits()) }

    fun onMinutesChange(value: String) = onDurationChange { it.copy(minutes = value.digits()) }

    fun onPreset(total: Int) =
        onDurationChange { it.copy(hours = (total / 60).toString(), minutes = (total % 60).toString()) }

    fun onCommentChange(value: String) = update { it.copy(comment = value.take(MAX_COMMENT), failure = null) }

    /** Adds what was dictated after what is already typed. */
    fun onDictated(text: String) {
        val spoken = text.trim()
        if (spoken.isEmpty()) return
        update {
            val typed = it.comment.trimEnd()
            val joined = if (typed.isEmpty()) spoken.replaceFirstChar(Char::uppercaseChar) else "$typed $spoken"
            it.copy(comment = joined.take(MAX_COMMENT), failure = null)
        }
    }

    fun send() {
        val state = uiState
        if (state.isSending) return
        val date = state.date?.takeUnless { it.isAfter(LocalDate.now()) }
        val duration = state.duration
        if (date == null || duration == null) {
            update { it.copy(showErrors = true) }
            return
        }
        update { it.copy(isSending = true, failure = null) }
        viewModelScope.launch {
            val result = planning.sendFeedback(id, date, duration, state.comment.trim().ifEmpty { null })
            update {
                when (result) {
                    is ApiResult.Success ->
                        it.copy(isSending = false, warnings = result.data.warnings, isSent = true)

                    is ApiResult.Failure -> it.copy(isSending = false, failure = result.error)
                }
            }
        }
    }

    private fun onDurationChange(change: (FeedbackUiState) -> FeedbackUiState) =
        update { change(it).copy(failure = null) }

    private fun String.digits() = filter { it in '0'..'9' }.take(2)
}
