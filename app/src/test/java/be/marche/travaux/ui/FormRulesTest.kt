package be.marche.travaux.ui

import be.marche.travaux.ui.feedback.parseDuration
import be.marche.travaux.ui.form.TaskDraft
import be.marche.travaux.ui.form.search
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class FormRulesTest {
    @Test
    fun durationIsBetweenOneMinuteAndOneDay() {
        assertEquals(135, parseDuration("2", "15"))
        assertEquals(120, parseDuration("2", ""))
        assertEquals(30, parseDuration("", "30"))
        assertEquals(1440, parseDuration("24", "0"))
        assertNull(parseDuration("", ""))
        assertNull(parseDuration("0", "0"))
        assertNull(parseDuration("24", "1"))
        assertNull(parseDuration("1", "60"))
    }

    @Test
    fun draftNeedsItsRequiredFields() {
        val draft = TaskDraft(
            date = LocalDate.of(2026, 5, 15),
            isEligible = false,
            description = "Tonte",
            employeeIds = listOf(1),
        )
        assertNotNull(draft.toRequest())
        assertNull(draft.copy(isEligible = null).toRequest())
        assertNull(draft.copy(description = "Ton  ").toRequest())
        assertNull(draft.copy(employeeIds = emptyList()).toRequest())
    }

    @Test
    fun searchNeedsEveryWord() {
        val streets = listOf("Rue du Parc", "Place du Parc", "Rue Haute").map { it to it.lowercase() }
        assertEquals(listOf("Rue du Parc"), search(streets, "parc RUE"))
        assertEquals(3, search(streets, " ").size)
    }
}
