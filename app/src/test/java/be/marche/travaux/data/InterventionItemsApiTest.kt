package be.marche.travaux.data

import be.marche.travaux.core.ApiFailure
import be.marche.travaux.core.ApiResult
import be.marche.travaux.data.remote.AuthInterceptor
import be.marche.travaux.data.remote.TokenSource
import be.marche.travaux.data.repository.DocumentRepository
import be.marche.travaux.data.repository.FollowUpRepository
import be.marche.travaux.data.repository.Upload
import be.marche.travaux.di.NetworkModule
import be.marche.travaux.di.createTaskApi
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.OffsetDateTime
import java.time.ZoneOffset

/** The follow-ups and documents of an intervention, against the answers documented in API.md. */
class InterventionItemsApiTest {
    @get:Rule
    val folder = TemporaryFolder()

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
    private val followUps by lazy { FollowUpRepository(api) }
    private val documents by lazy { DocumentRepository(api) }

    @Before
    fun start() = server.start()

    @After
    fun stop() = server.shutdown()

    @Test
    fun listsFollowUps() = runBlocking {
        answer(200, """{"data":[$FOLLOW_UP,{"id":8,"content":"Ancien","author":null,"created_at":null,"updated_at":null,"can_update":false,"can_delete":false}]}""")

        val list = (followUps.list(12) as ApiResult.Success).data

        val first = list.first()
        assertEquals("Matériel commandé", first.content)
        assertEquals("Marie Dupuis", first.author?.name)
        assertEquals(OffsetDateTime.of(2026, 3, 10, 10, 30, 0, 0, ZoneOffset.ofHours(1)), first.createdAt)
        assertTrue(first.canUpdate && first.canDelete)
        assertNull(list[1].author)
        assertNull(list[1].createdAt)
        val request = server.takeRequest()
        assertEquals("/api/v1/interventions/12/follow-ups", request.path)
        assertEquals("Bearer 1|secret", request.getHeader("Authorization"))
    }

    @Test
    fun createsAndUpdatesFollowUps() = runBlocking {
        answer(201, """{"data":$FOLLOW_UP}""")
        answer(200, """{"data":$FOLLOW_UP}""")

        assertTrue(followUps.save(12, null, "Matériel commandé") is ApiResult.Success)
        assertTrue(followUps.save(12, 7, "Matériel commandé") is ApiResult.Success)

        val created = server.takeRequest()
        assertEquals("POST", created.method)
        assertEquals("/api/v1/interventions/12/follow-ups", created.path)
        assertEquals("""{"content":"Matériel commandé"}""", created.body.readUtf8())
        val updated = server.takeRequest()
        assertEquals("PUT", updated.method)
        assertEquals("/api/v1/interventions/12/follow-ups/7", updated.path)
    }

    @Test
    fun followUpFailures() = runBlocking {
        answer(422, """{"message":"...","errors":{"content":["Le champ est obligatoire."]}}""")
        answer(403, """{"message":"This action is unauthorized."}""")
        answer(404, """{"message":"Not found."}""")

        val invalid = (followUps.save(12, null, " ") as ApiResult.Failure).error
        assertTrue((invalid as ApiFailure.Invalid).has("content"))
        assertEquals(ApiFailure.Forbidden, (followUps.save(12, null, "x") as ApiResult.Failure).error)
        assertEquals(ApiFailure.NotFound, (followUps.delete(12, 99) as ApiResult.Failure).error)
    }

    @Test
    fun deletesFollowUp() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(204))

        assertTrue(followUps.delete(12, 7) is ApiResult.Success)

        val request = server.takeRequest()
        assertEquals("DELETE", request.method)
        assertEquals("/api/v1/interventions/12/follow-ups/7", request.path)
    }

    @Test
    fun listsDocuments() = runBlocking {
        answer(200, """{"data":[$DOCUMENT]}""")

        val document = (documents.list(12) as ApiResult.Success).data.single()

        assertEquals("fuite.jpg", document.originalName)
        assertEquals("image/jpeg", document.mimeType)
        assertEquals(482113L, document.size)
        assertTrue(document.isImage)
        assertFalse(document.isPdf)
        assertEquals("Marie Dupuis", document.uploader?.name)
        assertTrue(document.canDelete)
        assertEquals("/api/v1/interventions/12/documents", server.takeRequest().path)
    }

    @Test
    fun uploadsTheFileInAFieldNamedFile() = runBlocking {
        answer(201, """{"data":$DOCUMENT}""")
        val bytes = byteArrayOf(1, 2, 3, 4)

        val result = documents.upload(12, Upload("fuite été.jpg", "image/jpeg", bytes))

        assertEquals(3L, (result as ApiResult.Success).data.id)
        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/api/v1/interventions/12/documents", request.path)
        assertTrue(request.getHeader("Content-Type")!!.startsWith("multipart/form-data; boundary="))
        val body = request.body.readUtf8()
        assertTrue(body, body.contains("""Content-Disposition: form-data; name="file"; filename="fuite été.jpg""""))
        assertTrue(body, body.contains("Content-Type: image/jpeg"))
    }

    @Test
    fun refusedUploadNamesTheFileField() = runBlocking {
        answer(422, """{"message":"...","errors":{"file":["Le fichier doit être de type pdf, jpeg..."]}}""")

        val failure = (documents.upload(12, Upload("a.exe", null, byteArrayOf(0))) as ApiResult.Failure).error

        assertTrue((failure as ApiFailure.Invalid).has("file"))
        assertTrue(server.takeRequest().body.readUtf8().contains("Content-Type: application/octet-stream"))
    }

    /** From the documented path, not from file_url, which carries the server's APP_URL. */
    @Test
    fun downloadsTheFileWithTheToken() = runBlocking {
        val bytes = ByteArray(100_000) { it.toByte() }
        server.enqueue(
            MockResponse().setResponseCode(200).setHeader("Content-Type", "image/jpeg").setBody(Buffer().write(bytes)),
        )
        val target = folder.root.resolve("documents/3/fuite.jpg")
        val document = (NetworkModule.provideJson()
            .decodeFromString<be.marche.travaux.data.remote.dto.InterventionDocument>(DOCUMENT))

        val file = (documents.download(12, document, target) as ApiResult.Success).data

        assertArrayEquals(bytes, file.readBytes())
        val request = server.takeRequest()
        assertEquals("/api/v1/interventions/12/documents/3/file", request.path)
        assertEquals("Bearer 1|secret", request.getHeader("Authorization"))
    }

    @Test
    fun failedDownloadLeavesNoFile() = runBlocking {
        answer(404, """{"message":"Not found."}""")
        val target = folder.root.resolve("documents/3/fuite.jpg")
        val document = NetworkModule.provideJson()
            .decodeFromString<be.marche.travaux.data.remote.dto.InterventionDocument>(DOCUMENT)

        val failure = (documents.download(12, document, target) as ApiResult.Failure).error

        assertEquals(ApiFailure.NotFound, failure)
        assertFalse(target.exists())
    }

    @Test
    fun deletesDocument() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(204))

        assertTrue(documents.delete(12, 3) is ApiResult.Success)

        val request = server.takeRequest()
        assertEquals("DELETE", request.method)
        assertEquals("/api/v1/interventions/12/documents/3", request.path)
    }

    private fun answer(code: Int, body: String) =
        server.enqueue(MockResponse().setResponseCode(code).setHeader("Content-Type", "application/json").setBody(body))

    private companion object {
        /** The examples of API.md. */
        const val FOLLOW_UP = """{"id":7,"content":"Matériel commandé","author":{"id":4,"name":"Marie Dupuis"},
            "created_at":"2026-03-10T10:30:00+01:00","updated_at":"2026-03-10T10:30:00+01:00",
            "can_update":true,"can_delete":true}"""

        const val DOCUMENT = """{"id":3,"original_name":"fuite.jpg","mime_type":"image/jpeg","size":482113,
            "is_image":true,"is_pdf":false,"file_url":"https://example.org/api/v1/interventions/12/documents/3/file",
            "uploader":{"id":4,"name":"Marie Dupuis"},"created_at":"2026-03-10T10:30:00+01:00","can_delete":true}"""
    }
}
