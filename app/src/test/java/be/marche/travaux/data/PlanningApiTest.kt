package be.marche.travaux.data

import be.marche.travaux.core.ApiFailure
import be.marche.travaux.core.ApiResult
import be.marche.travaux.data.remote.AuthInterceptor
import be.marche.travaux.data.remote.TokenSource
import be.marche.travaux.data.remote.dto.Period
import be.marche.travaux.data.remote.dto.PinLogin
import be.marche.travaux.data.remote.dto.SaveEntry
import be.marche.travaux.data.repository.PlanningRepository
import be.marche.travaux.data.repository.safeApiCall
import be.marche.travaux.di.NetworkModule
import be.marche.travaux.di.createPlanningApi
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

/** The app against the answers documented in API.md. */
class PlanningApiTest {
    private val server = MockWebServer()
    private val tokens = object : TokenSource {
        override var token: String? = "1|secret"
        override fun onTokenRejected(token: String) {
            this.token = null
        }
    }
    private val api by lazy {
        val client = OkHttpClient.Builder().addInterceptor(AuthInterceptor(tokens)).build()
        createPlanningApi(server.url("/api/v1/").toString(), client, NetworkModule.provideJson())
    }
    private val planning by lazy { PlanningRepository(api) }

    @Before
    fun start() = server.start()

    @After
    fun stop() = server.shutdown()

    @Test
    fun weekReadsEveryPage() = runBlocking {
        answer(200, page(1, 2, task(1)))
        answer(200, page(2, 2, task(2)))

        val result = planning.week(LocalDate.of(2026, 4, 13)) as ApiResult.Success

        assertEquals(listOf(1L, 2L), result.data.map { it.id })
        assertEquals(Period.MORNING, result.data.first().period)
        val request = server.takeRequest()
        assertEquals("/api/v1/planning-entries?from=2026-04-13&to=2026-04-19&page=1&per_page=100", request.path)
        assertEquals("Bearer 1|secret", request.getHeader("Authorization"))
        assertEquals("application/json", request.getHeader("Accept"))
    }

    @Test
    fun awaitingFeedbackIsSentAsANumber() = runBlocking {
        answer(200, page(1, 1, task(1)))
        planning.awaitingFeedback(1)
        assertEquals("/api/v1/planning-entries?page=1&awaiting_feedback=1", server.takeRequest().path)
    }

    @Test
    fun savingSendsEveryFieldEvenWhenEmpty() = runBlocking {
        answer(200, """{"data":${task(4)},"warnings":["Absent"]}""")

        val entry = SaveEntry(LocalDate.of(2026, 5, 15), Period.FULL_DAY, true, "Tonte", emptyList(), null, listOf(1))
        val result = planning.save(4, entry) as ApiResult.Success

        assertEquals(listOf("Absent"), result.data.warnings)
        assertEquals(
            """{"date":"2026-05-15","period":"full_day","is_eligible":true,"description":"Tonte",""" +
                """"locations":[],"team_id":null,"employee_ids":[1]}""",
            server.takeRequest().body.readUtf8(),
        )
    }

    @Test
    fun rejectedTokenIsForgotten() = runBlocking {
        answer(401, """{"message":"Unauthenticated."}""")
        assertEquals(ApiResult.Failure(ApiFailure.Unauthorized), planning.entry(1))
        assertNull(tokens.token)
    }

    @Test
    fun goneTaskIsForgotten() = runBlocking {
        answer(200, """{"data":${task(1)}}""")
        answer(404, """{"message":"Not found"}""")
        planning.entry(1)
        assertEquals(1L, planning.known(1)?.id)
        assertEquals(ApiResult.Failure(ApiFailure.NotFound), planning.delete(1))
        assertNull(planning.known(1))
    }

    @Test
    fun loginFailures() = runBlocking {
        answer(422, """{"message":"Code PIN incorrect.","errors":{"pin":["Code PIN incorrect."]},"trace":[]}""")
        server.enqueue(MockResponse().setResponseCode(429).setHeader("Retry-After", "42").setBody("{}"))
        answer(500, "<html>")

        val invalid = (login() as ApiResult.Failure).error as ApiFailure.Invalid
        assertEquals("Code PIN incorrect.", invalid.first("pin"))
        assertEquals(ApiResult.Failure(ApiFailure.TooManyAttempts(42)), login())
        assertEquals(ApiResult.Failure(ApiFailure.Server), login())
        // The first zero of the PIN must survive.
        assertTrue(server.takeRequest().body.readUtf8().contains(""""pin":"04718263""""))
    }

    private suspend fun login() = safeApiCall { api.loginWithPin(PinLogin("04718263", "test")) }

    private fun answer(code: Int, body: String) =
        server.enqueue(MockResponse().setResponseCode(code).setHeader("Content-Type", "application/json").setBody(body))

    private fun page(current: Int, last: Int, vararg tasks: String) =
        """{"data":[${tasks.joinToString()}],"links":{},"meta":{"current_page":$current,"last_page":$last,"per_page":1,"total":2}}"""

    private fun task(id: Int) = """
        {"id":$id,"date":"2026-04-15","period":"morning","period_label":"Matin","description":"Taille des haies",
        "locations":["Rue du Parc 12"],"team":null,"category":{"id":1,"name":"Espaces verts"},
        "employees":[{"id":1,"name":"Dupont Alain"}],"is_eligible":true,"duration_minutes":null,"has_feedback":false,
        "feedback_by":null,"can":{"update":false,"delete":false,"give_feedback":true},"new_field":1}
    """.trimIndent()
}
