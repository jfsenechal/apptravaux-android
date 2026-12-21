package be.marche.travaux.data.remote

import be.marche.travaux.data.remote.dto.Account
import be.marche.travaux.data.remote.dto.Envelope
import be.marche.travaux.data.remote.dto.Feedback
import be.marche.travaux.data.remote.dto.NamedRef
import be.marche.travaux.data.remote.dto.Page
import be.marche.travaux.data.remote.dto.PasswordLogin
import be.marche.travaux.data.remote.dto.PlanningEntry
import be.marche.travaux.data.remote.dto.PlanningOptions
import be.marche.travaux.data.remote.dto.SaveEntry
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
import java.time.LocalDate

/** Documented in API.md of apptravaux-laravel. */
interface PlanningApi {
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

    @GET("planning-entries")
    suspend fun entries(
        @Query("from") from: LocalDate,
        @Query("to") to: LocalDate,
        @Query("page") page: Int,
        @Query("per_page") perPage: Int = 100,
    ): Page<PlanningEntry>

    /** [awaiting] must be 1: the API rejects `true`. */
    @GET("planning-entries")
    suspend fun entriesAwaitingFeedback(
        @Query("page") page: Int,
        @Query("awaiting_feedback") awaiting: Int = 1,
    ): Page<PlanningEntry>

    @GET("planning-entries/{id}")
    suspend fun entry(@Path("id") id: Long): Envelope<PlanningEntry>

    @PUT("planning-entries/{id}/feedback")
    suspend fun sendFeedback(@Path("id") id: Long, @Body body: Feedback): Envelope<PlanningEntry>

    @GET("planning-options")
    suspend fun options(): Envelope<PlanningOptions>

    @POST("planning-entries")
    suspend fun create(@Body body: SaveEntry): Envelope<PlanningEntry>

    @PUT("planning-entries/{id}")
    suspend fun update(@Path("id") id: Long, @Body body: SaveEntry): Envelope<PlanningEntry>

    @DELETE("planning-entries/{id}")
    suspend fun delete(@Path("id") id: Long): Response<Unit>
}
