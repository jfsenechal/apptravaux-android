package be.marche.travaux.data

import be.marche.travaux.core.ApiFailure
import be.marche.travaux.core.ApiResult
import be.marche.travaux.data.remote.AuthInterceptor
import be.marche.travaux.data.remote.TokenSource
import be.marche.travaux.data.remote.dto.Account
import be.marche.travaux.data.remote.dto.InterventionOptions
import be.marche.travaux.data.remote.dto.NamedRef
import be.marche.travaux.data.remote.dto.WorkflowStateOption
import be.marche.travaux.data.repository.InterventionFilters
import be.marche.travaux.data.repository.InterventionRepository
import be.marche.travaux.data.repository.InterventionSort
import be.marche.travaux.data.repository.PostponedFilter
import be.marche.travaux.data.repository.Ternary
import be.marche.travaux.di.NetworkModule
import be.marche.travaux.di.createTaskApi
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.URLDecoder
import java.time.LocalDate

/** The interventions against the answers documented in API.md. */
class InterventionApiTest {
    private val server = MockWebServer()
    private val tokens = object : TokenSource {
        override var token: String? = "1|secret"
        override fun onTokenRejected(token: String) {
            this.token = null
        }
    }
    private val api by lazy {
        val client = OkHttpClient.Builder().addInterceptor(AuthInterceptor(tokens)).build()
        createTaskApi(server.url("/api/v1/").toString(), client, NetworkModule.provideJson())
    }
    private val interventions by lazy { InterventionRepository(api) }

    @Before
    fun start() = server.start()

    @After
    fun stop() = server.shutdown()

    @Test
    fun mainListSendsNoFilter() = runBlocking {
        answer(200, page(intervention(12)))

        val result = interventions.list(null, InterventionSort.DEFAULT, 1) as ApiResult.Success

        val item = result.data.data.single()
        assertEquals("Fuite au toit", item.title)
        assertEquals(LocalDate.of(2026, 3, 10), item.introducedOn)
        assertEquals(3, item.priority?.level)
        assertNull(item.domain)
        assertTrue(item.isPublished)
        assertEquals("/api/v1/interventions?page=1", server.takeRequest().path)
        assertEquals(12L, interventions.known(12)?.id)
    }

    @Test
    fun filtersAreSentAsThePanelDoes() = runBlocking {
        answer(200, page())
        val filters = InterventionFilters(
            keyword = " toit ",
            statusIds = setOf(2, 1),
            buildingId = 5,
            archived = Ternary.NO,
            assignedToPrivate = Ternary.YES,
            postponed = PostponedFilter.WITHOUT,
            introducedFrom = LocalDate.of(2026, 1, 1),
            awaitingValidation = true,
        )

        interventions.list(filters, InterventionSort.NEWEST, 2)

        val query = URLDecoder.decode(server.takeRequest().path!!.substringAfter('?'), "UTF-8").split('&')
        assertEquals(
            setOf(
                "keyword=toit", "building=5", "is_archived=0", "is_assigned_to_private=1", "postponed=0",
                "introduced_from=2026-01-01", "awaiting_validation=1", "status[]=1", "status[]=2",
                "sort=-introduced_on", "page=2",
            ),
            query.toSet(),
        )
    }

    /** Sending any filter turns the server's defaults off, so the keyword goes even empty. */
    @Test
    fun emptyFiltersStillTurnTheDefaultsOff() = runBlocking {
        answer(200, page())
        interventions.list(InterventionFilters(), InterventionSort.DEFAULT, 1)
        assertEquals("/api/v1/interventions?keyword=&page=1", server.takeRequest().path)
    }

    @Test
    fun mainListFiltersMatchTheServerDefaults() {
        val options = InterventionOptions(
            statuses = emptyList(),
            priorities = emptyList(),
            workflowStates = listOf(WorkflowStateOption("published", "Validé")),
            domains = emptyList(),
            categories = listOf(NamedRef(1, "Travaux"), NamedRef(7, "Intervention")),
            buildings = emptyList(),
            creators = emptyList(),
        )

        val main = InterventionFilters.mainList(options)

        assertEquals(
            mapOf(
                "keyword" to "", "category" to "7", "workflow_state" to "published", "is_archived" to "0",
                "is_assigned_to_private" to "0", "postponed" to "0",
            ),
            main.toQuery(),
        )
        assertEquals(5, main.count)
    }

    @Test
    fun hiddenInterventionIsForgotten() = runBlocking {
        answer(200, """{"data":${intervention(12)}}""")
        answer(403, """{"message":"This action is unauthorized."}""")

        interventions.intervention(12)
        assertEquals(12L, interventions.known(12)?.id)
        assertEquals(ApiResult.Failure(ApiFailure.Forbidden), interventions.intervention(12))
        assertNull(interventions.known(12))
    }

    @Test
    fun accountWithoutTheInterventionFlag() {
        val json = NetworkModule.provideJson()
        val old = json.decodeFromString<Account>("""{"type":"user","id":1,"name":"A","can_manage_tasks":true}""")
        assertFalse(old.canViewInterventions)
        assertTrue(old.canSeeTasks)

        val reader = json.decodeFromString<Account>(
            """{"type":"user","id":2,"name":"B","can_manage_tasks":false,"can_view_interventions":true}""",
        )
        assertTrue(reader.canViewInterventions)
        assertFalse(reader.canSeeTasks)
    }

    private fun answer(code: Int, body: String) =
        server.enqueue(MockResponse().setResponseCode(code).setHeader("Content-Type", "application/json").setBody(body))

    private fun page(vararg items: String) =
        """{"data":[${items.joinToString()}],"links":{},"meta":{"current_page":1,"last_page":1,"per_page":50,"total":${items.size}}}"""

    /** The example of API.md. */
    private fun intervention(id: Int) = """
        {"id":$id,"title":"Fuite au toit","description":"...","assignment":null,"solution":null,
        "priority":{"id":3,"name":"Urgent","level":3},"status":{"id":1,"name":"En cours"},
        "workflow_state":"published","workflow_state_label":"Validé","domain":null,
        "category":{"id":1,"name":"Travaux"},"building":{"id":5,"name":"Hôtel de ville"},"service":null,
        "creator":{"id":4,"name":"Marie Dupuis"},"introduced_on":"2026-03-10","execution_on":null,"solved_on":null,
        "is_transmitted":false,"is_assigned_to_private":false,"needs_visit":false,"is_archived":false}
    """.trimIndent()
}
