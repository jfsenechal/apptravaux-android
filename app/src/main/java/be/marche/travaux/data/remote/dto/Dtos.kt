package be.marche.travaux.data.remote.dto

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import java.time.LocalDate
import java.time.OffsetDateTime

/** Dates travel as `YYYY-MM-DD`. */
object LocalDateSerializer : KSerializer<LocalDate> {
    override val descriptor = PrimitiveSerialDescriptor("LocalDate", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: LocalDate) = encoder.encodeString(value.toString())
    override fun deserialize(decoder: Decoder): LocalDate = LocalDate.parse(decoder.decodeString())
}

/** Timestamps travel as ISO 8601 with an offset: `2026-03-10T10:30:00+01:00`. */
object OffsetDateTimeSerializer : KSerializer<OffsetDateTime> {
    override val descriptor = PrimitiveSerialDescriptor("OffsetDateTime", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: OffsetDateTime) = encoder.encodeString(value.toString())
    override fun deserialize(decoder: Decoder): OffsetDateTime = OffsetDateTime.parse(decoder.decodeString())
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
    @SerialName("can_manage_tasks") val canManageTasks: Boolean,
    /** Default value for the sessions stored before the interventions existed: `GET /me` corrects it. */
    @SerialName("can_view_interventions") val canViewInterventions: Boolean = false,
    @SerialName("can_create_interventions") val canCreateInterventions: Boolean = false,
) {
    val isWorker: Boolean get() = type == "worker"

    /** A user with only an intervention role gets 403 on the tasks. */
    val canSeeTasks: Boolean get() = isWorker || canManageTasks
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
data class Task(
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
data class TaskOptions(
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
data class PriorityRef(val id: Long, val name: String, val level: Int)

/** Validation decisions and archiving are only made in the admin panel. */
@Serializable
data class Intervention(
    val id: Long,
    val title: String,
    val description: String? = null,
    val assignment: String? = null,
    val solution: String? = null,
    val priority: PriorityRef? = null,
    val status: NamedRef? = null,
    @SerialName("workflow_state") val workflowState: String,
    @SerialName("workflow_state_label") val workflowStateLabel: String,
    val domain: NamedRef? = null,
    val category: NamedRef? = null,
    val building: NamedRef? = null,
    val service: NamedRef? = null,
    val creator: NamedRef? = null,
    @Serializable(LocalDateSerializer::class) @SerialName("introduced_on") val introducedOn: LocalDate,
    @Serializable(LocalDateSerializer::class) @SerialName("reminder_on") val reminderOn: LocalDate? = null,
    @Serializable(LocalDateSerializer::class) @SerialName("execution_on") val executionOn: LocalDate? = null,
    @Serializable(LocalDateSerializer::class) @SerialName("submitted_on") val submittedOn: LocalDate? = null,
    @Serializable(LocalDateSerializer::class) @SerialName("solved_on") val solvedOn: LocalDate? = null,
    /** Two decimals, as a string: `"45.00"`. */
    @SerialName("labour_cost") val labourCost: String? = null,
    @SerialName("material_cost") val materialCost: String? = null,
    @SerialName("is_transmitted") val isTransmitted: Boolean,
    @SerialName("is_assigned_to_private") val isAssignedToPrivate: Boolean,
    @SerialName("needs_visit") val needsVisit: Boolean,
    @SerialName("is_archived") val isArchived: Boolean,
    @SerialName("can_update") val canUpdate: Boolean = false,
    @SerialName("can_delete") val canDelete: Boolean = false,
) {
    val isPublished: Boolean get() = workflowState == WORKFLOW_PUBLISHED

    companion object {
        const val WORKFLOW_PUBLISHED = "published"
    }
}

@Serializable
data class WorkflowStateOption(val value: String, val label: String)

/** See [InterventionOptions.canPickAnyStatus]. */
@Serializable
data class StatusOption(
    val id: Long,
    val name: String,
    @SerialName("is_initial") val isInitial: Boolean = false,
)

/** What the panel preselects in a new intervention. */
@Serializable
data class InterventionDefaults(
    @SerialName("category_id") val categoryId: Long? = null,
    @SerialName("priority_id") val priorityId: Long? = null,
    @SerialName("status_id") val statusId: Long? = null,
)

@Serializable
data class InterventionOptions(
    val statuses: List<StatusOption>,
    val priorities: List<PriorityRef>,
    @SerialName("workflow_states") val workflowStates: List<WorkflowStateOption>,
    val domains: List<NamedRef>,
    val categories: List<NamedRef>,
    val buildings: List<NamedRef>,
    val services: List<NamedRef> = emptyList(),
    val creators: List<NamedRef>,
    val defaults: InterventionDefaults = InterventionDefaults(),
    /**
     * False for auteurs and contributeurs: they can only pick an initial status, or keep the current one.
     * True when missing, as before the flag existed: the server still checks the status.
     */
    @SerialName("can_pick_any_status") val canPickAnyStatus: Boolean = true,
) {
    /** The statuses this user may choose for an intervention now in [current] (null when creating). */
    fun statusesFor(current: Long?): List<StatusOption> =
        if (canPickAnyStatus) statuses else statuses.filter { it.isInitial || it.id == current }
}

/**
 * No default values here: an update replaces the whole intervention, and a field left out is cleared.
 * The costs are sent as typed, with a dot: `"45.5"`; the server accepts numeric strings.
 */
@Serializable
data class SaveIntervention(
    val title: String,
    val description: String,
    @SerialName("category_id") val categoryId: Long,
    @SerialName("priority_id") val priorityId: Long,
    @SerialName("status_id") val statusId: Long,
    @SerialName("domain_id") val domainId: Long?,
    @SerialName("building_id") val buildingId: Long?,
    @SerialName("service_id") val serviceId: Long?,
    @Serializable(LocalDateSerializer::class) @SerialName("introduced_on") val introducedOn: LocalDate,
    @Serializable(LocalDateSerializer::class) @SerialName("reminder_on") val reminderOn: LocalDate?,
    val assignment: String?,
    @Serializable(LocalDateSerializer::class) @SerialName("execution_on") val executionOn: LocalDate?,
    @Serializable(LocalDateSerializer::class) @SerialName("submitted_on") val submittedOn: LocalDate?,
    @SerialName("is_transmitted") val isTransmitted: Boolean,
    @SerialName("is_assigned_to_private") val isAssignedToPrivate: Boolean,
    @SerialName("needs_visit") val needsVisit: Boolean,
    val solution: String?,
    @Serializable(LocalDateSerializer::class) @SerialName("solved_on") val solvedOn: LocalDate?,
    @SerialName("labour_cost") val labourCost: String?,
    @SerialName("material_cost") val materialCost: String?,
)

/** A note of the "Suivis" tab of an intervention. */
@Serializable
data class FollowUp(
    val id: Long,
    val content: String,
    val author: NamedRef? = null,
    @Serializable(OffsetDateTimeSerializer::class) @SerialName("created_at") val createdAt: OffsetDateTime? = null,
    @Serializable(OffsetDateTimeSerializer::class) @SerialName("updated_at") val updatedAt: OffsetDateTime? = null,
    @SerialName("can_update") val canUpdate: Boolean = false,
    @SerialName("can_delete") val canDelete: Boolean = false,
)

@Serializable
data class SaveFollowUp(val content: String)

/**
 * A file of the "Pièces jointes" tab. Its `file_url` is ignored: it is built from the server's APP_URL,
 * which the phone may not reach. [size] is in bytes.
 */
@Serializable
data class InterventionDocument(
    val id: Long,
    @SerialName("original_name") val originalName: String,
    @SerialName("mime_type") val mimeType: String,
    val size: Long,
    @SerialName("is_image") val isImage: Boolean = false,
    @SerialName("is_pdf") val isPdf: Boolean = false,
    val uploader: NamedRef? = null,
    @Serializable(OffsetDateTimeSerializer::class) @SerialName("created_at") val createdAt: OffsetDateTime? = null,
    @SerialName("can_delete") val canDelete: Boolean = false,
) {
    companion object {
        /** `Document::MAX_KILOBYTES` on the server. */
        const val MAX_BYTES = 7168L * 1024

        /** `Document::ACCEPTED_TYPES` on the server, which reads the type from the content. */
        val ACCEPTED_TYPES = listOf(
            "application/pdf",
            "image/jpeg",
            "image/png",
            "image/webp",
            "application/msword",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/vnd.ms-excel",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        )
    }
}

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
