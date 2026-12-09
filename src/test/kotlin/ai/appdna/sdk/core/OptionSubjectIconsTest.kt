package ai.appdna.sdk.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Option-list subject icons (transport, household, money, everyday life) draw on Android, filled and outlined, through
 * the real resolver: each has Lucide's own glyph (LucideGlyphData, the console's lucide-react paths) and a Material
 * fallback, so an option list can use ONE icon system instead of colour emoji. They drew "?" before. Pinned by the shared
 * fixture icon_name_resolution too. Control: a name no table knows still has no vector.
 */
class OptionSubjectIconsTest {
    private val names = listOf("car","bike","bus","tram-front","footprints","car-taxi-front","baby","paw-print","landmark","piggy-bank","shopping-cart","target","life-buoy","handshake","sprout","utensils","plane","stethoscope","graduation-cap","trees","house","headphones","play","smartphone","clapperboard","coffee","dumbbell","book-open","briefcase","tv","gamepad-2","bed")
    private fun vector(name: String, outline: Boolean = false) = iconVector(IconReference("lucide", name), outline)

    @Test fun everySubjectHasLucidesOwnGlyph() {
        val missing = names.filter { LucideIconMapping.lucideVector(it) == null }
        assertEquals("names with no Lucide glyph data: $missing", emptyList<String>(), missing)
    }

    @Test fun everySubjectResolvesFilledAndOutlined() {
        for (n in names) {
            assertNotNull("filled $n", vector(n))
            assertNotNull("outlined $n", vector(n, true))
        }
    }

    @Test fun controlAnUnknownNameHasNoVector() {
        assertNull(vector("no-such-glyph"))
    }
}
