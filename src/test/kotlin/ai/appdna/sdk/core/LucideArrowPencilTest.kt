package ai.appdna.sdk.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * lucide `pencil` and `arrow-up-right` draw a vector, filled and outlined, and the right one: the pencil `edit` draws,
 * and the plain diagonal arrow, not the boxed "open in new". They drew "?". Pinned by the shared fixture
 * `icon_name_resolution` too. Controls: `edit` is unchanged, and a name no table knows still has no vector.
 */
class LucideArrowPencilTest {
    private fun vector(name: String, outline: Boolean = false) = iconVector(IconReference("lucide", name), outline)

    @Test fun pencilIsEditsPencil() {
        assertNotNull(vector("pencil"))
        assertEquals(vector("edit")?.name, vector("pencil")?.name)
        assertEquals(vector("edit", true)?.name, vector("pencil", true)?.name)
    }

    @Test fun arrowUpRightIsThePlainDiagonalArrow() {
        assertEquals("Filled.NorthEast", vector("arrow-up-right")?.name)
        assertEquals("Outlined.NorthEast", vector("arrow-up-right", true)?.name)
        assertEquals("Filled.NorthEast", vector("ArrowUpRight")?.name)
    }

    @Test fun controlEditAndAnUnknownNameAreUnchanged() {
        assertEquals("Filled.Edit", vector("edit")?.name)
        assertNull(vector("no-such-glyph"))
    }
}
