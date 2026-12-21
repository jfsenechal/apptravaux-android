package be.marche.travaux.data.repository

import be.marche.travaux.core.ApiFailure
import be.marche.travaux.core.ApiResult
import be.marche.travaux.data.remote.PlanningApi
import be.marche.travaux.data.remote.dto.Envelope
import be.marche.travaux.data.remote.dto.Feedback
import be.marche.travaux.data.remote.dto.Page
import be.marche.travaux.data.remote.dto.PlanningEntry
import be.marche.travaux.data.remote.dto.PlanningOptions
import be.marche.travaux.data.remote.dto.SaveEntry
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PlanningRepository @Inject constructor(private val api: PlanningApi) {

    /** Tasks already received, to open a task at once while it is read again. */
    private val known = ConcurrentHashMap<Long, PlanningEntry>()

    fun known(id: Long): PlanningEntry? = known[id]

    fun forget() = known.clear()

    /** All the tasks of the week, whatever the number of pages. */
    suspend fun week(monday: LocalDate): ApiResult<List<PlanningEntry>> = safeApiCall {
        val entries = mutableListOf<PlanningEntry>()
        var page = 1
        do {
            val result = api.entries(from = monday, to = monday.plusDays(6), page = page)
            entries += result.data
            page++
        } while (result.meta.currentPage < result.meta.lastPage)
        // A task added while reading the pages can shift another one to the next page.
        entries.distinctBy { it.id }.onEach(::remember)
    }

    suspend fun awaitingFeedback(page: Int): ApiResult<Page<PlanningEntry>> = safeApiCall {
        api.entriesAwaitingFeedback(page).also { it.data.forEach(::remember) }
    }

    suspend fun entry(id: Long): ApiResult<PlanningEntry> =
        safeApiCall { api.entry(id).data.also(::remember) }.forgetIfGone(id)

    suspend fun sendFeedback(
        id: Long,
        date: LocalDate,
        minutes: Int,
        comment: String?,
    ): ApiResult<Envelope<PlanningEntry>> = safeApiCall {
        api.sendFeedback(id, Feedback(date, minutes, comment)).also { remember(it.data) }
    }.forgetIfGone(id)

    suspend fun options(): ApiResult<PlanningOptions> = safeApiCall { api.options().data }

    /** Creates the task when [id] is null. */
    suspend fun save(id: Long?, entry: SaveEntry): ApiResult<Envelope<PlanningEntry>> = safeApiCall {
        val saved = if (id == null) api.create(entry) else api.update(id, entry)
        saved.also { remember(it.data) }
    }

    suspend fun delete(id: Long): ApiResult<Unit> {
        val result = safeApiCall { api.delete(id).throwIfFailed() }.forgetIfGone(id)
        if (result is ApiResult.Success) known.remove(id)
        return result
    }

    private fun remember(entry: PlanningEntry) {
        known[entry.id] = entry
    }

    private fun <T> ApiResult<T>.forgetIfGone(id: Long): ApiResult<T> = also {
        if (it is ApiResult.Failure && it.error == ApiFailure.NotFound) known.remove(id)
    }
}
