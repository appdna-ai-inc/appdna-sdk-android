package ai.appdna.sdk.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * An explicitly outlined Lucide icon (a paywall chip's help glyph authored `footer_note_icon_style: outline`) draws
 * Lucide's own outline, as the console does. Before, it drew Material's outlined `help`, which is a FILLED disc with a
 * question mark. Read through the production `iconVector` the views draw. THE CONTROL: the same name not asked to be
 * outlined still draws the Material icon, so the test can tell the two tables apart.
 */
class OutlinedLucideIconTest {
    @Test fun anOutlinedLucideHelpCircleIsLucidesRing() {
        val v = iconVector(IconReference("lucide", "help-circle", null, 16f), outline = true)
        println("[g10a2] outlined help-circle -> ${v?.name}")
        assertEquals("Lucide.help-circle", v?.name)
    }

    @Test fun controlAFilledLucideHelpCircleStaysMaterial() {
        val v = iconVector(IconReference("lucide", "help-circle", null, 16f), outline = false)
        println("[g10a2] filled help-circle -> ${v?.name}")
        assertTrue("control: the filled icon is a Material vector (${v?.name})", v?.name?.startsWith("Lucide.") == false)
    }
}
