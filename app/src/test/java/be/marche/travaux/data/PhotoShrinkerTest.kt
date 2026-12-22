package be.marche.travaux.data

import be.marche.travaux.data.files.PhotoShrinker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The choices of [PhotoShrinker]; decoding needs a phone and was tried on one. */
class PhotoShrinkerTest {
    @Test
    fun whichImagesAreMadeSmaller() {
        val mb = 1024L * 1024
        assertTrue(PhotoShrinker.shouldShrink("image/jpeg", 4 * mb))
        assertFalse(PhotoShrinker.shouldShrink("image/jpeg", mb / 2))
        assertTrue(PhotoShrinker.shouldShrink("image/heic", 100))
        assertFalse(PhotoShrinker.shouldShrink("image/png", 3 * mb))
        assertTrue(PhotoShrinker.shouldShrink("image/png", 8 * mb))
        assertFalse(PhotoShrinker.shouldShrink("application/pdf", 6 * mb))
        assertFalse(PhotoShrinker.shouldShrink(null, 6 * mb))
    }

    @Test
    fun longestSideIsReduced() {
        assertEquals(2560 to 1920, PhotoShrinker.targetSize(4080, 3060))
        assertEquals(1920 to 2560, PhotoShrinker.targetSize(3060, 4080))
        assertEquals(1200 to 800, PhotoShrinker.targetSize(1200, 800))
    }

    @Test
    fun convertedFilesEndInJpg() {
        assertEquals("IMG_1234.jpg", PhotoShrinker.jpegName("IMG_1234.HEIC"))
        assertEquals("photo-2026.jpg", PhotoShrinker.jpegName("photo-2026.jpg"))
        assertEquals("scan.jpg", PhotoShrinker.jpegName("scan"))
    }
}
