package be.marche.travaux.data.remote

import be.marche.travaux.data.remote.dto.Account
import be.marche.travaux.data.remote.dto.Envelope
import be.marche.travaux.data.remote.dto.Feedback
import be.marche.travaux.data.remote.dto.Intervention
import be.marche.travaux.data.remote.dto.InterventionOptions
import be.marche.travaux.data.remote.dto.NamedRef
import be.marche.travaux.data.remote.dto.Page
import be.marche.travaux.data.remote.dto.PasswordLogin
import be.marche.travaux.data.remote.dto.Task
import be.marche.travaux.data.remote.dto.TaskOptions
import be.marche.travaux.data.remote.dto.SaveEntry
import be.marche.travaux.data.remote.dto.SaveIntervention
import be.marche.travaux.data.remote.dto.Session
import be.marche.travaux.data.remote.dto.WorkerCode
import be.marche.travaux.data.remote.dto.WorkerLogin
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.QueryMap
import java.time.LocalDate

/** Documented in API.md of apptravaux-laravel. */
interface TaskApi {
    /** The workers, sorted by name, for the shared code. */
    @POST("login/workers")
    suspend fun workers(@Body body: WorkerCode): Envelope<List<NamedRef>>

    @POST("login/worker")
    suspend fun loginAsWorker(@Body body: WorkerLogin): Session

    @POST("login/password")
    suspend fun loginWithPassword(@Body body: PasswordLogin): Session

    @GET("me")
    suspend fun me(): Envelope<Account>

    @POST("logout")
    suspend fun logout(): Response<Unit>

    @GET("tasks")
    suspend fun entries(
        @Query("from") from: LocalDate,
        @Query("to") to: LocalDate,
        @Query("page") page: Int,
        @Query("per_page") perPage: Int = 100,
    ): Page<Task>

    /** [awaiting] must be 1: the API rejects `true`. */
    @GET("tasks")
    suspend fun entriesAwaitingFeedback(
        @Query("page") page: Int,
        @Query("awaiting_feedback") awaiting: Int = 1,
    ): Page<Task>

    @GET("tasks/{id}")
    suspend fun entry(@Path("id") id: Long): Envelope<Task>

    @PUT("tasks/{id}/feedback")
    suspend fun sendFeedback(@Path("id") id: Long, @Body body: Feedback): Envelope<Task>

    @GET("task-options")
    suspend fun options(): Envelope<TaskOptions>

    @POST("tasks")
    suspend fun create(@Body body: SaveEntry): Envelope<Task>

    @PUT("tasks/{id}")
    suspend fun update(@Path("id") id: Long, @Body body: SaveEntry): Envelope<Task>

    @DELETE("tasks/{id}")
    suspend fun delete(@Path("id") id: Long): Response<Unit>

    /**
     * [filters] as built by `InterventionFilters.toQuery()`: an empty map gives the panel's main list.
     * [statuses] are sent as `status[]=1&status[]=2`.
     */
    @GET("interventions")
    suspend fun interventions(
        @QueryMap filters: Map<String, String>,
        @Query("status[]") statuses: List<Long>,
        @Query("sort") sort: String?,
        @Query("page") page: Int,
    ): Page<Intervention>

    @GET("interventions/{id}")
    suspend fun intervention(@Path("id") id: Long): Envelope<Intervention>

    @GET("intervention-options")
    suspend fun interventionOptions(): Envelope<InterventionOptions>

    @POST("interventions")
    suspend fun createIntervention(@Body body: SaveIntervention): Envelope<Intervention>

    @PUT("interventions/{id}")
    suspend fun updateIntervention(@Path("id") id: Long, @Body body: SaveIntervention): Envelope<Intervention>

    @DELETE("interventions/{id}")
    suspend fun deleteIntervention(@Path("id") id: Long): Response<Unit>
}
