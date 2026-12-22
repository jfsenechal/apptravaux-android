package be.marche.travaux.data.repository

import be.marche.travaux.core.ApiResult
import be.marche.travaux.data.remote.TaskApi
import be.marche.travaux.data.remote.dto.InterventionDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** A file chosen on the phone. The server reads its type from the content, [mimeType] is only a hint. */
class Upload(val name: String, val mimeType: String?, val bytes: ByteArray)

/** The "Pièces jointes" tab of an intervention. */
@Singleton
class DocumentRepository @Inject constructor(private val api: TaskApi) {

    suspend fun list(interventionId: Long): ApiResult<List<InterventionDocument>> =
        safeApiCall { api.documents(interventionId).data }

    suspend fun upload(interventionId: Long, upload: Upload): ApiResult<InterventionDocument> = safeApiCall {
        val type = (upload.mimeType ?: "application/octet-stream").toMediaTypeOrNull()
        val part = MultipartBody.Part.createFormData("file", upload.name, upload.bytes.toRequestBody(type))
        api.uploadDocument(interventionId, part).data
    }

    /** Writes the file of [document] to [target]. */
    suspend fun download(interventionId: Long, document: InterventionDocument, target: File): ApiResult<File> =
        safeApiCall {
            val body = api.documentFile(interventionId, document.id)
            withContext(Dispatchers.IO) {
                target.parentFile?.mkdirs()
                try {
                    body.use { source -> target.outputStream().use { source.byteStream().copyTo(it) } }
                } catch (e: Exception) {
                    target.delete()
                    throw e
                }
            }
            target
        }

    suspend fun delete(interventionId: Long, documentId: Long): ApiResult<Unit> =
        safeApiCall { api.deleteDocument(interventionId, documentId).throwIfFailed() }
}
