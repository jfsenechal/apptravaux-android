package be.marche.travaux.data

import be.marche.travaux.core.ApiFailure
import be.marche.travaux.core.ApiResult
import be.marche.travaux.data.remote.AuthInterceptor
import be.marche.travaux.data.remote.TokenSource
import be.marche.travaux.data.remote.dto.Account
import be.marche.travaux.data.remote.dto.InterventionOptions
import be.marche.travaux.data.remote.dto.NamedRef
import be.marche.travaux.data.remote.dto.StatusOption
import be.marche.travaux.data.remote.dto.WorkflowStateOption
import be.marche.travaux.data.repository.InterventionFilters
import be.marche.travaux.data.repository.InterventionRepository
import be.marche.travaux.data.repository.InterventionSort
import be.marche.travaux.data.repository.PostponedFilter
import be.marche.travaux.data.repository.Ternary
import be.marche.travaux.di.NetworkModule
import be.marche.travaux.di.createTaskApi
import be.marche.travaux.ui.intervention.InterventionDraft
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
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

    @Test
    fun accountTellsWhoCanCreate() {
        val json = NetworkModule.provideJson()
        val contributor = json.decodeFromString<Account>(
            """{"type":"user","id":3,"name":"C","can_manage_tasks":false,"can_view_interventions":true,"can_create_interventions":true}""",
        )
        assertTrue(contributor.canCreateInterventions)
        val reader = json.decodeFromString<Account>(
            """{"type":"user","id":2,"name":"B","can_manage_tasks":false,"can_view_interventions":true}""",
        )
        assertFalse(reader.canCreateInterventions)
    }

    @Test
    fun optionsGiveThePanelDefaults() = runBlocking {
        answer(
            200,
            """{"data":{"statuses":[{"id":1,"name":"Nouveau","is_initial":true},{"id":2,"name":"En cours","is_initial":false}],
            "priorities":[{"id":2,"name":"Normal","level":2}],"workflow_states":[],"domains":[],
            "categories":[{"id":1,"name":"Intervention"}],"buildings":[],"services":[{"id":3,"name":"Voirie"}],"creators":[],
            "defaults":{"category_id":1,"priority_id":2,"status_id":1}}}""",
        )

        val options = (interventions.options() as ApiResult.Success).data
        val draft = InterventionDraft.new(options)

        assertTrue(options.statuses.first().isInitial)
        assertEquals("Voirie", options.services.single().name)
        assertEquals(Triple(1L, 2L, 1L), Triple(draft.categoryId, draft.priorityId, draft.statusId))
        assertEquals(LocalDate.now(), draft.introducedOn)
    }

    @Test
    fun statusChoicesFollowTheRole() {
        val statuses = listOf(StatusOption(1, "Nouveau", isInitial = true), StatusOption(2, "En cours"), StatusOption(4, "Clôturé"))
        val author = InterventionOptions(
            statuses = statuses, priorities = emptyList(), workflowStates = emptyList(), domains = emptyList(),
            categories = emptyList(), buildings = emptyList(), creators = emptyList(), canPickAnyStatus = false,
        )

        assertEquals(listOf(1L), author.statusesFor(null).map { it.id })
        assertEquals(listOf(1L, 4L), author.statusesFor(4).map { it.id })
        assertEquals(listOf(1L, 2L, 4L), author.copy(canPickAnyStatus = true).statusesFor(null).map { it.id })
        // Before the flag existed: every status, the server decides.
        val old = NetworkModule.provideJson().decodeFromString<InterventionOptions>(
            """{"statuses":[],"priorities":[],"workflow_states":[],"domains":[],"categories":[],"buildings":[],"creators":[]}""",
        )
        assertTrue(old.canPickAnyStatus)
    }

    /** PUT replaces the intervention: every field must go, even null or false. */
    @Test
    fun createSendsEveryField() = runBlocking {
        answer(201, """{"data":${intervention(40)}}""")
        val draft = InterventionDraft(
            title = "  Fuite au toit de la salle ",
            description = "De l'eau coule.",
            categoryId = 1,
            priorityId = 2,
            statusId = 1,
            buildingId = 5,
            introducedOn = LocalDate.of(2026, 3, 10),
            assignment = "   ",
            needsVisit = true,
            materialCost = "45,5",
        )

        val result = interventions.save(null, draft.toRequest()!!)

        assertEquals(40L, (result as ApiResult.Success).data.id)
        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/api/v1/interventions", request.path)
        val body = Json.parseToJsonElement(request.body.readUtf8()).jsonObject
        assertEquals(SAVE_FIELDS, body.keys)
        assertEquals("Fuite au toit de la salle", body.text("title"))
        assertEquals(JsonNull, body["assignment"])
        assertEquals(JsonNull, body["domain_id"])
        assertEquals("2026-03-10", body.text("introduced_on"))
        assertEquals("45.5", body.text("material_cost"))
        assertEquals(JsonNull, body["labour_cost"])
        assertTrue(body["needs_visit"]!!.jsonPrimitive.boolean)
        assertFalse(body["is_transmitted"]!!.jsonPrimitive.boolean)
        assertEquals(40L, interventions.known(40)?.id)
    }

    @Test
    fun editingKeepsWhatTheServerSent() = runBlocking {
        answer(200, """{"data":${intervention(12)}}""")
        val intervention = (interventions.intervention(12) as ApiResult.Success).data
        server.takeRequest()
        answer(200, """{"data":${intervention(12)}}""")

        val draft = InterventionDraft.of(intervention)
        assertEquals("45,00", draft.materialCost)
        assertEquals("", draft.labourCost)
        interventions.save(12, draft.toRequest()!!)

        val request = server.takeRequest()
        assertEquals("PUT", request.method)
        assertEquals("/api/v1/interventions/12", request.path)
        val body = Json.parseToJsonElement(request.body.readUtf8()).jsonObject
        assertEquals("45.00", body.text("material_cost"))
        assertEquals("Équipe toiture", body.text("assignment"))
        assertEquals(3L, body["status_id"]!!.jsonPrimitive.content.toLong())
    }

    @Test
    fun draftChecksWhatTheServerWouldRefuse() {
        val valid = InterventionDraft(title = "Fuite", description = "x", categoryId = 1, priorityId = 2, statusId = 1)
        assertTrue(valid.toRequest() != null)
        assertNull(valid.copy(title = "Toit").toRequest())
        assertNull(valid.copy(description = "  ").toRequest())
        assertNull(valid.copy(statusId = null).toRequest())
        listOf("12,345", "-3", "abc", "12345678", "1.2.3").forEach { cost ->
            assertNull(cost, valid.copy(labourCost = cost).toRequest())
        }
        listOf("", "0", "9999999,99", "12.5").forEach { cost ->
            assertTrue(cost, valid.copy(labourCost = cost).toRequest() != null)
        }
    }

    @Test
    fun deleteForgetsTheIntervention() = runBlocking {
        answer(200, """{"data":${intervention(12)}}""")
        interventions.intervention(12)
        server.takeRequest()
        server.enqueue(MockResponse().setResponseCode(204))

        assertEquals(ApiResult.Success(Unit), interventions.delete(12))

        val request = server.takeRequest()
        assertEquals("DELETE", request.method)
        assertEquals("/api/v1/interventions/12", request.path)
        assertNull(interventions.known(12))
    }

    @Test
    fun refusedStatusIsReportedByItsKey() = runBlocking {
        answer(422, """{"message":"...","errors":{"status_id":["Vous ne pouvez choisir que l'état initial."]}}""")
        val draft = InterventionDraft(title = "Fuite", description = "x", categoryId = 1, priorityId = 2, statusId = 4)

        val failure = (interventions.save(12, draft.toRequest()!!) as ApiResult.Failure).error

        assertTrue((failure as ApiFailure.Invalid).has("status_id"))
    }

    private fun JsonObject.text(key: String) = this[key]!!.jsonPrimitive.content

    private fun answer(code: Int, body: String) =
        server.enqueue(MockResponse().setResponseCode(code).setHeader("Content-Type", "application/json").setBody(body))

    private fun page(vararg items: String) =
        """{"data":[${items.joinToString()}],"links":{},"meta":{"current_page":1,"last_page":1,"per_page":50,"total":${items.size}}}"""

    /** The example of API.md, with an assignment. */
    private fun intervention(id: Int) = """
        {"id":$id,"title":"Fuite au toit","description":"...","assignment":"Équipe toiture","solution":null,
        "priority":{"id":3,"name":"Urgent","level":3},"status":{"id":3,"name":"En cours"},
        "workflow_state":"published","workflow_state_label":"Validé","domain":null,
        "category":{"id":1,"name":"Travaux"},"building":{"id":5,"name":"Hôtel de ville"},"service":null,
        "creator":{"id":4,"name":"Marie Dupuis"},"introduced_on":"2026-03-10","reminder_on":null,"execution_on":null,
        "submitted_on":null,"solved_on":null,"labour_cost":null,"material_cost":"45.00",
        "is_transmitted":false,"is_assigned_to_private":false,"needs_visit":false,"is_archived":false,
        "can_update":true,"can_delete":true}
    """.trimIndent()

    private companion object {
        /** The fields of POST and PUT /interventions in API.md. */
        val SAVE_FIELDS = setOf(
            "title", "description", "category_id", "priority_id", "status_id", "domain_id", "building_id", "service_id",
            "introduced_on", "reminder_on", "assignment", "execution_on", "submitted_on", "is_transmitted",
            "is_assigned_to_private", "needs_visit", "solution", "solved_on", "labour_cost", "material_cost",
        )
    }
}
