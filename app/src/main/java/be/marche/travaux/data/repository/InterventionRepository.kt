package be.marche.travaux.data.repository

import be.marche.travaux.core.ApiFailure
import be.marche.travaux.core.ApiResult
import be.marche.travaux.data.remote.TaskApi
import be.marche.travaux.data.remote.dto.Intervention
import be.marche.travaux.data.remote.dto.InterventionOptions
import be.marche.travaux.data.remote.dto.Page
import be.marche.travaux.data.remote.dto.SaveIntervention
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/** Validation decisions and archiving stay in the admin panel: the API does not offer them. */
@Singleton
class InterventionRepository @Inject constructor(private val api: TaskApi) {

    /** Interventions already received, to open one at once while it is read again. */
    private val known = ConcurrentHashMap<Long, Intervention>()

    @Volatile
    private var options: InterventionOptions? = null

    fun known(id: Long): Intervention? = known[id]

    /** Each account sees other interventions, and may pick other statuses. */
    fun forget() {
        known.clear()
        options = null
    }

    /** [filters] null: the panel's main list, with the defaults chosen by the server. */
    suspend fun list(
        filters: InterventionFilters?,
        sort: InterventionSort,
        page: Int,
    ): ApiResult<Page<Intervention>> = safeApiCall {
        api.interventions(
            filters = filters?.toQuery().orEmpty(),
            statuses = filters?.statusIds.orEmpty().sorted(),
            sort = sort.value,
            page = page,
        ).also { result -> result.data.forEach { known[it.id] = it } }
    }

    suspend fun intervention(id: Long): ApiResult<Intervention> =
        safeApiCall { api.intervention(id).data.also { known[it.id] = it } }.forgetIfGone(id)

    /** Creates the intervention when [id] is null. */
    suspend fun save(id: Long?, body: SaveIntervention): ApiResult<Intervention> = safeApiCall {
        val saved = if (id == null) api.createIntervention(body) else api.updateIntervention(id, body)
        saved.data.also { known[it.id] = it }
    }

    suspend fun delete(id: Long): ApiResult<Unit> {
        val result = safeApiCall { api.deleteIntervention(id).throwIfFailed() }.forgetIfGone(id)
        if (result is ApiResult.Success) known.remove(id)
        return result
    }

    /** Read once per session of the app: the lists of the panel change rarely. */
    suspend fun options(): ApiResult<InterventionOptions> {
        options?.let { return ApiResult.Success(it) }
        return safeApiCall { api.interventionOptions().data.also { options = it } }
    }

    /** Deleted, or no longer visible to this user. */
    private fun <T> ApiResult<T>.forgetIfGone(id: Long): ApiResult<T> = also {
        if (it is ApiResult.Failure && (it.error == ApiFailure.NotFound || it.error == ApiFailure.Forbidden)) {
            known.remove(id)
        }
    }
}
