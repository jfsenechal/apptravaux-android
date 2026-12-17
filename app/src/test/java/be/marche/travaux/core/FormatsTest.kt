package be.marche.travaux.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class FormatsTest {
    @Test
    fun weekStartsOnMonday() {
        assertEquals(LocalDate.of(2026, 4, 13), LocalDate.of(2026, 4, 19).startOfWeek())
        assertEquals(LocalDate.of(2026, 4, 13), LocalDate.of(2026, 4, 13).startOfWeek())
    }

    @Test
    fun weekTitleRepeatsOnlyWhatChanges() {
        assertEquals("13 – 19 avril 2026", LocalDate.of(2026, 4, 13).formatWeek())
        assertEquals("30 mars – 5 avril 2026", LocalDate.of(2026, 3, 30).formatWeek())
        assertEquals("28 décembre 2026 – 3 janvier 2027", LocalDate.of(2026, 12, 28).formatWeek())
    }

    @Test
    fun durations() {
        assertEquals("45 min", formatDuration(45))
        assertEquals("2 h", formatDuration(120))
        assertEquals("2 h 05", formatDuration(125))
    }

    @Test
    fun searchIgnoresCaseAndAccents() {
        assertEquals("depot eglise", "Dépôt ÉGLISE".searchKey())
    }
}
