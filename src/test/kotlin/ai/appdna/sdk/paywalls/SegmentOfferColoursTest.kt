package ai.appdna.sdk.paywalls

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** #3299: a `segment_contents: full` segment's trial / savings line reads off the track it sits on (as iOS + console). */
class SegmentOfferColoursTest {
    private fun cfg(map: Map<String, Any> = emptyMap()): PaywallSectionData? =
        PaywallConfigParser.parseSinglePaywall("pw", mapOf("id" to "pw", "name" to "S", "layout" to mapOf("type" to "stack"),
            "sections" to listOf(mapOf("id" to "p", "type" to "plans", "config" to (mapOf<String, Any>("plan_display_style" to "segmented_toggle") + map)))))
            ?.sections?.first()?.data

    private val page = "#FFFFFF"
    private val accent = "#A5B4FC"
    private val track = PaywallTextDefaults.composite(PaywallTextDefaults.readableHex(page), page, 0.08)!!

    @Test fun `unauthored savings reads at AA on the default track`() {
        val o = PaywallSegmentContents.offer(cfg(), accent, page)
        assertTrue(o.savings, PaywallTextDefaults.contrastRatio(o.savings, track)!! >= 4.5)
    }

    @Test fun `unauthored trial on a light accent reads at AA`() {
        val o = PaywallSegmentContents.offer(cfg(), accent, page)
        assertTrue(o.trial, PaywallTextDefaults.contrastRatio(o.trial, track)!! >= 4.5)
    }

    @Test fun `authored colours win`() {
        val o = PaywallSegmentContents.offer(cfg(mapOf("savings_text_color" to "#FF00FF", "trial_text_color" to "#00FFFF")), accent, page)
        assertEquals(listOf("#FF00FF", "#00FFFF"), listOf(o.savings, o.trial))
    }

    @Test fun `control - without the tile the shipped default fails on this track`() {
        val noTile = PlanOfferColours.resolve(null, null, accent)
        assertTrue(PaywallTextDefaults.contrastRatio(noTile.savings, track)!! < 4.5)
    }
}
