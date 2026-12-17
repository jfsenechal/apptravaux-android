package be.marche.travaux.core

/** Result of a network action. */
sealed interface ApiResult<out T> {
    data class Success<T>(val data: T) : ApiResult<T>
    data class Failure(val error: ApiFailure) : ApiResult<Nothing>
}

/** What went wrong, so that each screen can choose how to react. */
sealed interface ApiFailure {
    /** The server cannot be reached. */
    data object Offline : ApiFailure

    /** 401: the session is already cleared, the login screen is about to show. */
    data object Unauthorized : ApiFailure

    /** 403 */
    data object Forbidden : ApiFailure

    /** 404: deleted, or no longer assigned to the worker. */
    data object NotFound : ApiFailure

    /** 422, with the messages per field. Nested fields look like `employee_ids.0`. */
    data class Invalid(val errors: Map<String, List<String>>) : ApiFailure {
        fun first(field: String): String? = errors[field]?.firstOrNull()

        fun has(field: String): Boolean = errors.keys.any { it == field || it.startsWith("$field.") }
    }

    /** 429 */
    data class TooManyAttempts(val retryAfterSeconds: Int) : ApiFailure

    /** 5xx, or an answer the app does not understand. */
    data object Server : ApiFailure
}
