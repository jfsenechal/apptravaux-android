package be.marche.travaux.ui

import be.marche.travaux.ui.intervention.appendDictation
import org.junit.Assert.assertEquals
import org.junit.Test

class DictationTest {
    @Test
    fun spokenTextIsAddedAfterTheTypedText() {
        assertEquals("Matériel commandé", appendDictation("", "matériel commandé"))
        assertEquals("Fuite réparée. Reste la peinture", appendDictation("Fuite réparée.  \n", "reste la peinture"))
        assertEquals("Écran cassé", appendDictation("  ", " écran cassé "))
    }
}
