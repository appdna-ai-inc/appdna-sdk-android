package ai.appdna.sdk

import ai.appdna.sdk.onboarding.BlockFullBleed
import ai.appdna.sdk.onboarding.ContentBlock
import ai.appdna.sdk.onboarding.OnboardingConfigParser
import ai.appdna.sdk.onboarding.resolveFieldStylesForAppearance
import ai.appdna.sdk.onboarding.textInputBorderHex
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * `resolve_design_system_layout` (fixture `dto_parsing/design_system_spacing_input`, #2753) — the design system's
 * spacing and input-field tokens as an onboarding flow draws them, through the REAL parser and the REAL functions:
 *
 *   step_inset:    `BlockFullBleed.stepHorizontalInset(screen_width, settings.resolvedContentPadding())`, rounded to 0.1;
 *   block_spacing: `settings.resolvedBlockSpacing()` (what the zone stacks pass to `ContentBlockRendererView`);
 *   field:         `resolveFieldStylesForAppearance` (what `ContentBlockRendererView` draws from) → the field_style
 *                  values and `textInputBorderHex` unfocused / focused. `read_block_id` finds a nested block.
 */
internal object DesignSystemLayoutFixtureDriver {
    fun run(action: JSONObject): List<Any?> {
        val cases = action.optJSONArray("cases") ?: throw AssertionError("resolve_design_system_layout needs action.cases")
        return (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val name = c.optString("name", "?")
            if (c.optString("surface") != "onboarding_flow") throw AssertionError("[resolve_design_system_layout] case $name: unknown surface")
            val settings = c.optJSONObject("settings")?.asMap() ?: emptyMap()
            val block = c.optJSONObject("block")?.asMap() ?: throw AssertionError("case $name without block")
            val flow = OnboardingConfigParser.parseSingleFlow(
                "fixture",
                mapOf(
                    "id" to "fixture",
                    "steps" to listOf(mapOf("id" to "s1", "type" to "custom", "content_blocks" to listOf(block))),
                    "settings" to settings,
                ),
            ) ?: throw AssertionError("[resolve_design_system_layout] case $name: the flow did not parse")
            val blocks = flow.steps.firstOrNull()?.config?.content_blocks
                ?: throw AssertionError("[resolve_design_system_layout] case $name: the step has no blocks")
            val readId = c.optString("read_block_id").ifEmpty { block["id"] as? String ?: "" }
            val width = c.optDouble("screen_width", 390.0)
            fun side(isDark: Boolean): Map<String, Any?> {
                val resolved = resolveFieldStylesForAppearance(blocks, isDark)
                val b = find(resolved, readId) ?: throw AssertionError("[resolve_design_system_layout] case $name: no block $readId")
                val st = b.field_style
                return linkedMapOf(
                    "step_inset" to round1(BlockFullBleed.stepHorizontalInset(width, flow.settings.resolvedContentPadding())),
                    "block_spacing" to flow.settings.resolvedBlockSpacing(),
                    "field" to linkedMapOf(
                        "background_color" to st?.background_color,
                        "border" to textInputBorderHex(st, focused = false, hasError = false),
                        "focused_border" to textInputBorderHex(st, focused = true, hasError = false),
                        "text_color" to st?.text_color,
                        "placeholder_color" to st?.placeholder_color,
                        "corner_radius" to st?.corner_radius,
                        "border_width" to st?.border_width,
                    ),
                )
            }
            mapOf("light" to side(false), "dark" to side(true))
        }
    }

    private fun find(blocks: List<ContentBlock>, id: String): ContentBlock? {
        for (b in blocks) {
            if (b.id == id) return b
            (b.children?.let { find(it, id) } ?: b.stack_children?.let { find(it, id) })?.let { return it }
        }
        return null
    }

    private fun round1(v: Double): Double = BigDecimal(v).setScale(1, RoundingMode.HALF_UP).toDouble()

    @Suppress("UNCHECKED_CAST")
    private fun JSONObject.asMap(): Map<String, Any> = keys().asSequence().mapNotNull { k ->
        when (val v = get(k)) {
            JSONObject.NULL -> null
            is JSONObject -> k to v.asMap()
            is JSONArray -> k to v.asList()
            else -> k to v
        }
    }.toMap()

    private fun JSONArray.asList(): List<Any> = (0 until length()).mapNotNull {
        when (val v = get(it)) {
            JSONObject.NULL -> null
            is JSONObject -> v.asMap()
            is JSONArray -> v.asList()
            else -> v
        }
    }
}
