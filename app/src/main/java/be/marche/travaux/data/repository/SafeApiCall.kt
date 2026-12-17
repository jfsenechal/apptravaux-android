package be.marche.travaux.data.repository

import be.marche.travaux.core.ApiFailure
import be.marche.travaux.core.ApiResult
import be.marche.travaux.data.remote.dto.ApiError
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

private const val DEFAULT_RETRY_SECONDS = 60
private val errorJson = Json { ignoreUnknownKeys = true }

suspend fun <T> safeApiCall(block: suspend () -> T): ApiResult<T> = try {
    ApiResult.Success(block())
} catch (e: HttpException) {
    ApiResult.Failure(e.toFailure())
} catch (_: IOException) {
    ApiResult.Failure(ApiFailure.Offline)
} catch (_: SerializationException) {
    ApiResult.Failure(ApiFailure.Server)
}

/** Retrofit does not throw for the methods that return a [Response]. */
fun Response<Unit>.throwIfFailed() {
    if (!isSuccessful) throw HttpException(this)
}

private fun HttpException.toFailure(): ApiFailure = when (code()) {
    401 -> ApiFailure.Unauthorized
    403 -> ApiFailure.Forbidden
    404 -> ApiFailure.NotFound
    422 -> ApiFailure.Invalid(
        runCatching { errorJson.decodeFromString<ApiError>(response()?.errorBody()?.string().orEmpty()).errors }
            .getOrDefault(emptyMap()),
    )
    429 -> ApiFailure.TooManyAttempts(
        response()?.headers()?.get("Retry-After")?.toIntOrNull() ?: DEFAULT_RETRY_SECONDS,
    )
    else -> ApiFailure.Server
}
