package be.marche.travaux.data.remote.dto

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import java.time.LocalDate

/** Dates travel as `YYYY-MM-DD`. */
object LocalDateSerializer : KSerializer<LocalDate> {
    override val descriptor = PrimitiveSerialDescriptor("LocalDate", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: LocalDate) = encoder.encodeString(value.toString())
    override fun deserialize(decoder: Decoder): LocalDate = LocalDate.parse(decoder.decodeString())
}

/** The code shared by all the workers. */
@Serializable
data class WorkerCode(val code: String)

@Serializable
data class WorkerLogin(
    val code: String,
    @SerialName("employee_id") val employeeId: Long,
    @SerialName("device_name") val deviceName: String,
)

@Serializable
data class PasswordLogin(
    val username: String,
    val password: String,
    @SerialName("device_name") val deviceName: String,
    val code: String? = null,
)

@Serializable
data class Session(val token: String, val account: Account)

@Serializable
data class Account(
    val type: String,
    val id: Long,
    val name: String,
    @SerialName("can_manage_planning") val canManagePlanning: Boolean,
) {
    val isWorker: Boolean get() = type == "worker"
}

@Serializable
enum class Period {
    @SerialName("morning")
    MORNING,

    @SerialName("afternoon")
    AFTERNOON,

    @SerialName("full_day")
    FULL_DAY,
}

@Serializable
data class NamedRef(val id: Long, val name: String)

@Serializable
data class Permissions(
    val update: Boolean,
    val delete: Boolean,
    @SerialName("give_feedback") val giveFeedback: Boolean,
)

@Serializable
data class PlanningEntry(
    val id: Long,
    @Serializable(LocalDateSerializer::class) val date: LocalDate,
    val period: Period,
    @SerialName("period_label") val periodLabel: String,
    val description: String,
    val locations: List<String>,
    val team: NamedRef?,
    val category: NamedRef?,
    val employees: List<NamedRef>,
    @SerialName("is_eligible") val isEligible: Boolean,
    @SerialName("duration_minutes") val durationMinutes: Int?,
    @SerialName("feedback_comment") val feedbackComment: String? = null,
    @SerialName("has_feedback") val hasFeedback: Boolean,
    @SerialName("feedback_by") val feedbackBy: NamedRef?,
    val can: Permissions,
) {
    /** The day has come and the real duration is still unknown. */
    fun awaitsFeedback(today: LocalDate): Boolean = isEligible && !hasFeedback && !date.isAfter(today)
}

@Serializable
data class Feedback(
    @Serializable(LocalDateSerializer::class) val date: LocalDate,
    @SerialName("duration_minutes") val durationMinutes: Int,
    /** No default value: the server clears the comment when it is missing or null, so it is always sent. */
    @SerialName("feedback_comment") val comment: String?,
)

/** No default values here: an update replaces the whole task, so every field must be sent. */
@Serializable
data class SaveEntry(
    @Serializable(LocalDateSerializer::class) val date: LocalDate,
    val period: Period,
    @SerialName("is_eligible") val isEligible: Boolean,
    val description: String,
    val locations: List<String>,
    @SerialName("team_id") val teamId: Long?,
    @SerialName("employee_ids") val employeeIds: List<Long>,
)

@Serializable
data class PlanningOptions(
    val periods: List<PeriodOption>,
    val teams: List<TeamOption>,
    val employees: List<NamedRef>,
    val locations: List<String>,
)

@Serializable
data class PeriodOption(val value: Period, val label: String)

@Serializable
data class TeamOption(
    val id: Long,
    val name: String,
    @SerialName("default_eligible") val defaultEligible: Boolean,
    @SerialName("employee_ids") val employeeIds: List<Long>,
)

@Serializable
data class Envelope<T>(val data: T, val warnings: List<String> = emptyList())

@Serializable
data class Page<T>(val data: List<T>, val meta: PageMeta)

@Serializable
data class PageMeta(
    @SerialName("current_page") val currentPage: Int,
    @SerialName("last_page") val lastPage: Int,
    val total: Int,
)

@Serializable
data class ApiError(val message: String = "", val errors: Map<String, List<String>> = emptyMap())
