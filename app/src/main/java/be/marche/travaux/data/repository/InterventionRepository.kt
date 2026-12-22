package be.marche.travaux.data.repository

import be.marche.travaux.core.ApiFailure
import be.marche.travaux.core.ApiResult
import be.marche.travaux.data.remote.TaskApi
import be.marche.travaux.data.remote.dto.Intervention
import be.marche.travaux.data.remote.dto.InterventionOptions
import be.marche.travaux.data.remote.dto.Page
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/** Read-only: the API does not create, change or delete interventions. */
@Singleton
class InterventionRepository @Inject constructor(private val api: TaskApi) {

    /** Interventions already received, to open one at once while it is read again. */
    private val known = ConcurrentHashMap<Long, Intervention>()

    @Volatile
    private var options: InterventionOptions? = null

    fun known(id: Long): Intervention? = known[id]

    /** Each account sees other interventions. */
    fun forget() = known.clear()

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

    suspend fun intervention(id: Long): ApiResult<Intervention> {
        val result = safeApiCall { api.intervention(id).data.also { known[it.id] = it } }
        if (result is ApiResult.Failure && (result.error == ApiFailure.NotFound || result.error == ApiFailure.Forbidden)) {
            known.remove(id)
        }
        return result
    }

    /** Read once per session of the app: the lists of the panel change rarely. */
    suspend fun options(): ApiResult<InterventionOptions> {
        options?.let { return ApiResult.Success(it) }
        return safeApiCall { api.interventionOptions().data.also { options = it } }
    }
}
