package ai.appdna.sdk.onboarding

import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * The `animated_loading` linear variant's big percentage headline ("18%" over a title, the thin bar under the text).
 * Every key rides in `field_config`: `loading_order` may include "percent"; `percent_font_size` (24–96, default 52),
 * `percent_color` (else the block's `text_color`, else the primary text colour), `loading_text_weight` (100–900 to
 * the nearest 100, default 400). Absent keys = today's look. iOS `LoadingPercent` and console
 * `src/lib/loading-percent.ts` are the same rules, pinned by `dto_parsing/animated_loading_percent`.
 */
object LoadingPercent {
    const val DEFAULT_SIZE = 52.0

    private fun number(v: Any?): Double? = if (v is Number && v !is Byte) v.toDouble().takeIf { it.isFinite() } else null
    private fun string(v: Any?): String? = (v as? String)?.trim()?.takeIf { it.isNotEmpty() }

    /** The linear parts top to bottom: the authored `loading_order` (strings only), else today's default. */
    /** The small "NN%" caption under a linear loader: `show_percentage`, unless the authored order draws the headline. iOS parity. */
    fun drawsSmallPercent(showPercentage: Boolean?, authoredOrder: List<String>?): Boolean =
        showPercentage == true && "percent" !in (authoredOrder ?: emptyList())

    fun order(fc: Map<String, Any?>?, messagePosition: String?): List<String> {
        (fc?.get("loading_order") as? List<*>)?.let { raw -> return raw.mapNotNull { it as? String } }
        return if (messagePosition == "above") listOf("message", "bar", "items") else listOf("bar", "items", "message")
    }

    fun fontSize(fc: Map<String, Any?>?): Double = number(fc?.get("percent_font_size"))?.coerceIn(24.0, 96.0) ?: DEFAULT_SIZE

    /** The headline colour hex, or null for the primary text colour. */
    fun colorHex(fc: Map<String, Any?>?, textColor: String?): String? = string(fc?.get("percent_color")) ?: string(textColor)

    /** The message's weight, 100–900, default 400. */
    /** Weight words a flow may carry instead of a number (the console schema's FONT_WEIGHT_WORDS). */
    private val WEIGHT_WORDS = mapOf(
        "thin" to 100.0, "extralight" to 200.0, "light" to 300.0, "regular" to 400.0, "normal" to 400.0, "medium" to 500.0,
        "semibold" to 600.0, "bold" to 700.0, "extrabold" to 800.0, "heavy" to 800.0, "black" to 900.0,
    )

    fun messageWeight(fc: Map<String, Any?>?): Int {
        val raw = fc?.get("loading_text_weight")
        val n = (raw as? String)?.let { WEIGHT_WORDS[it.trim().lowercase()] } ?: number(raw) ?: return 400
        return ((n / 100).roundToInt() * 100).coerceIn(100, 900)
    }

    fun text(progress: Double): String {
        val p = if (progress.isFinite()) progress.coerceIn(0.0, 1.0) else 0.0
        return "${floor(p * 100 + 1e-9).toInt()}%"
    }
}
