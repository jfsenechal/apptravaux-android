package be.marche.travaux.data.repository

import be.marche.travaux.data.remote.dto.Intervention
import be.marche.travaux.data.remote.dto.InterventionOptions
import java.time.LocalDate

/** A yes/no filter of the panel, which can also be left out. */
enum class Ternary { ANY, YES, NO }

/** Postponed: to do after today and not archived. */
enum class PostponedFilter { ANY, ONLY, WITHOUT }

/** The orders of `GET /interventions`. [DEFAULT] is the panel's: highest priority first, then the oldest. */
enum class InterventionSort(val value: String?) {
    DEFAULT(null),
    NEWEST("-introduced_on"),
    OLDEST("introduced_on"),
    NUMBER_DESC("-id"),
    TITLE("title"),
    EXECUTION("execution_on"),
}

/** The filters of the interventions table of the panel. */
data class InterventionFilters(
    val keyword: String = "",
    val statusIds: Set<Long> = emptySet(),
    val priorityId: Long? = null,
    val domainId: Long? = null,
    val buildingId: Long? = null,
    val categoryId: Long? = null,
    val creatorId: Long? = null,
    val workflowState: String? = null,
    val archived: Ternary = Ternary.ANY,
    val assignedToPrivate: Ternary = Ternary.ANY,
    val postponed: PostponedFilter = PostponedFilter.ANY,
    val introducedFrom: LocalDate? = null,
    val introducedUntil: LocalDate? = null,
    val awaitingValidation: Boolean = false,
) {
    /**
     * The parameters other than `status[]`. `keyword` is always sent, even empty: the server applies the
     * defaults of the main list only when no filter at all is sent, and these filters replace them.
     */
    fun toQuery(): Map<String, String> = buildMap {
        put("keyword", keyword.trim())
        priorityId?.let { put("priority", it.toString()) }
        domainId?.let { put("domain", it.toString()) }
        buildingId?.let { put("building", it.toString()) }
        categoryId?.let { put("category", it.toString()) }
        creatorId?.let { put("creator", it.toString()) }
        workflowState?.let { put("workflow_state", it) }
        archived.toParameter()?.let { put("is_archived", it) }
        assignedToPrivate.toParameter()?.let { put("is_assigned_to_private", it) }
        when (postponed) {
            PostponedFilter.ANY -> Unit
            PostponedFilter.ONLY -> put("postponed", "1")
            PostponedFilter.WITHOUT -> put("postponed", "0")
        }
        introducedFrom?.let { put("introduced_from", it.toString()) }
        introducedUntil?.let { put("introduced_until", it.toString()) }
        // 1 or 0, never true or false: the API rejects them.
        if (awaitingValidation) put("awaiting_validation", "1")
    }

    /** How many filters are set, for the badge of the Filtres button. */
    val count: Int
        get() = listOf(
            keyword.isNotBlank(), statusIds.isNotEmpty(), priorityId != null, domainId != null,
            buildingId != null, categoryId != null, creatorId != null, workflowState != null,
            archived != Ternary.ANY, assignedToPrivate != Ternary.ANY, postponed != PostponedFilter.ANY,
            introducedFrom != null, introducedUntil != null, awaitingValidation,
        ).count { it }

    companion object {
        val AwaitingValidation = InterventionFilters(awaitingValidation = true)
        val Postponed = InterventionFilters(postponed = PostponedFilter.ONLY)

        /**
         * The defaults the server applies without any filter (API.md, `GET /interventions`), written out so that
         * the filter screen starts from what the main list shows. The category is found by its name, as on the
         * server.
         */
        fun mainList(options: InterventionOptions) = InterventionFilters(
            categoryId = options.categories.firstOrNull { it.name == DEFAULT_CATEGORY }?.id,
            workflowState = Intervention.WORKFLOW_PUBLISHED,
            archived = Ternary.NO,
            assignedToPrivate = Ternary.NO,
            postponed = PostponedFilter.WITHOUT,
        )

        private const val DEFAULT_CATEGORY = "Intervention"
    }
}

private fun Ternary.toParameter(): String? = when (this) {
    Ternary.ANY -> null
    Ternary.YES -> "1"
    Ternary.NO -> "0"
}
