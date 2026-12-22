package be.marche.travaux.data.repository

import be.marche.travaux.core.ApiResult
import be.marche.travaux.data.remote.TaskApi
import be.marche.travaux.data.remote.dto.FollowUp
import be.marche.travaux.data.remote.dto.SaveFollowUp
import javax.inject.Inject
import javax.inject.Singleton

/** The "Suivis" tab of an intervention. Adding one emails the administrators and rédacteurs. */
@Singleton
class FollowUpRepository @Inject constructor(private val api: TaskApi) {

    suspend fun list(interventionId: Long): ApiResult<List<FollowUp>> =
        safeApiCall { api.followUps(interventionId).data }

    /** Creates the follow-up when [followUpId] is null. */
    suspend fun save(interventionId: Long, followUpId: Long?, content: String): ApiResult<FollowUp> = safeApiCall {
        val body = SaveFollowUp(content)
        if (followUpId == null) {
            api.createFollowUp(interventionId, body).data
        } else {
            api.updateFollowUp(interventionId, followUpId, body).data
        }
    }

    suspend fun delete(interventionId: Long, followUpId: Long): ApiResult<Unit> =
        safeApiCall { api.deleteFollowUp(interventionId, followUpId).throwIfFailed() }

    companion object {
        /** `max:10000` on the server. */
        const val MAX_LENGTH = 10_000
    }
}
