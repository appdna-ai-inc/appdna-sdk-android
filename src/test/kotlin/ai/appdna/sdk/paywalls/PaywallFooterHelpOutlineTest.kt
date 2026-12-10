package ai.appdna.sdk.paywalls

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The cta footer chip's help glyph authored `footer_note_icon_style: outline` with a Lucide name (`help-circle`) is
 * drawn as Lucide's own outline (a ring with a question mark), as the console and iOS draw it. Before, it went through
 * the icon tables, whose outlined Material `help` is a FILLED disc. Read through the seam `PaywallFooterHelpGlyph` draws
 * from. THE CONTROL: the chip not outlined keeps the tables (null here), so the seam only acts on an outline.
 */
class PaywallFooterHelpOutlineTest {
    private fun cfg(style: String?) = PaywallSectionData(purchase_chrome = PaywallPurchaseChrome(footer_note_icon_style = style))
    private val help = PaywallPurchaseElements.FooterNoteHelp("help-circle", null, null)

    @Test fun anOutlinedHelpCircleIsLucidesRing() {
        val v = PaywallPurchaseElements.footerHelpLucideOutline(help, cfg("outline"))
        println("[g10a2] outlined help glyph -> ${v?.name}")
        assertEquals("Lucide.help-circle", v?.name)
    }

    @Test fun controlAFilledChipKeepsTheIconTables() {
        assertNull(PaywallPurchaseElements.footerHelpLucideOutline(help, cfg(null)))
    }
}
