package ai.appdna.sdk.core

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorNode
import androidx.compose.ui.graphics.vector.VectorPath
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * `icon_style: outline` must draw a DIFFERENT glyph from the filled one wherever the filled one has a fill.
 * Material's Outlined theme keeps some icons identical to Filled; this pins exactly which, so a newly mapped icon whose
 * outlined twin is still solid (as `favorite` was, until it moved to `FavoriteBorder`) fails here instead of silently
 * ignoring the key. The names below are stroke glyphs (arrows, plus, search, menu) or have no hollow Material twin.
 */
class OutlinedIconTwinTest {
    private fun paths(n: VectorNode): List<Any> = when (n) {
        is VectorPath -> listOf(n.pathData)
        is VectorGroup -> n.flatMap { paths(it) }
        else -> emptyList()
    }

    private val sameByDesign = setOf(
        "search", "add", "remove", "warning", "error", "code", "credit_card", "arrow_back", "refresh", "menu", "more_vert",
        "done", "arrow_downward", "arrow_upward", "bar_chart", "battery_full", "content_copy", "filter_list", "help", "memory",
        "open_in_new", "storage", "terminal", "tune", "wifi",
        // a stroke arrow (lucide `arrow-up-right`), and the flame lucide `fire` draws as an outline in both tables.
        "north_east", "local_fire_department_outline",
        // the option-list icons added with the option-icon conversion: Material draws their outlined twin with the same
        // glyph (an onboarding option's `outline` style draws Lucide's stroke glyph instead).
        "directions_bike", "pets", "track_changes", "support", "flight", "smartphone", "menu_book", "work", "tv",
        "electric_scooter",
    )

    @Test fun `every mapped icon's outlined twin differs from the filled one, except the stroke glyphs`() {
        @Suppress("UNCHECKED_CAST")
        val filled = MaterialIconMapping::class.java.getDeclaredField("materialIcons").apply { isAccessible = true }
            .get(MaterialIconMapping) as Map<String, ImageVector>
        val same = filled.keys.filter { k ->
            val o = MaterialIconMapping.resolveOutlined(k) ?: return@filter true
            paths(o.root) == paths(filled.getValue(k).root)
        }.toSet()
        assertEquals(sameByDesign, same)
    }
}
