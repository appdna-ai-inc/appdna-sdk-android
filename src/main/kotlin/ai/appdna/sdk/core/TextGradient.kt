package ai.appdna.sdk.core

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.LinearGradientShader
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.foundation.background
import androidx.compose.ui.platform.testTag
import kotlin.math.cos
import kotlin.math.sin

/**
 * A heading / text block filled with a linear gradient: `style.text_gradient = { type, angle, stops: [{ color,
 * position }] }`. At least two stops with a colour, else the flat colour (today's look). The angle follows the
 * background-gradient convention (0 = bottom → top, 90 = left → right, default 90) and the gradient spans the
 * text's own bounds. iOS `TextGradient` and console `src/lib/text-gradient.ts` are the same rules, pinned by
 * `dto_parsing/text_gradient`.
 */
object TextGradient {
    data class Stop(val color: String, val position: Double, val opacity: Double = 1.0)
    data class Resolved(val angle: Double, val stops: List<Stop>)

    private fun number(v: Any?): Double? = (v as? Number)?.toDouble()?.takeIf { it.isFinite() }

    /** `direction` words used when there is no numeric `angle`. */
    private val DIRECTION_ANGLE = mapOf("to_top" to 0.0, "to_right" to 90.0, "to_bottom" to 180.0, "to_left" to 270.0)

    /**
     * [defaultAngle] is 90 for a text fill, 180 (top → bottom) for an `overlay_gradient` scrim. Each stop may carry
     * `opacity` 0–1 (default 1), multiplying its colour's own alpha.
     */
    fun resolve(raw: Any?, defaultAngle: Double = 90.0): Resolved? {
        val o = raw as? Map<*, *> ?: return null
        val kept = mutableListOf<Triple<String, Double?, Double>>()
        for (s in (o["stops"] as? List<*>) ?: emptyList<Any?>()) {
            val r = s as? Map<*, *> ?: continue
            val c = (r["color"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: continue
            val p = number(r["position"])?.let { (if (it > 1) it / 100 else it).coerceIn(0.0, 1.0) }
            val op = number(r["opacity"])?.coerceIn(0.0, 1.0) ?: 1.0
            kept.add(Triple(c, p, op))
        }
        if (kept.size < 2) return null
        val a = number(o["angle"]) ?: (o["direction"] as? String)?.let { DIRECTION_ANGLE[it] } ?: defaultAngle
        val angle = ((a % 360) + 360) % 360
        val n = (kept.size - 1).toDouble()
        return Resolved(angle, kept.mapIndexed { i, (c, p, op) -> Stop(c, p ?: i / n, op) })
    }

    /** Start and end in the text's unit box: start = (0.5 − dx/2, 0.5 − dy/2), dx = sin, dy = −cos. */
    fun points(angle: Double): DoubleArray {
        val r = Math.toRadians(angle)
        val dx = sin(r)
        val dy = -cos(r)
        return doubleArrayOf(0.5 - dx / 2, 0.5 - dy / 2, 0.5 + dx / 2, 0.5 + dy / 2)
    }

    /** A brush sized to the text's own layout (Compose hands a text brush the text's size). */
    fun brush(g: Resolved): ShaderBrush = TextGradientBrush(g)

    private class TextGradientBrush(private val g: Resolved) : ShaderBrush() {
        override fun createShader(size: Size): Shader {
            val p = points(g.angle)
            return LinearGradientShader(
                from = Offset((p[0] * size.width).toFloat(), (p[1] * size.height).toFloat()),
                to = Offset((p[2] * size.width).toFloat(), (p[3] * size.height).toFloat()),
                colors = g.stops.map { StyleEngine.parseColor(it.color).let { c -> c.copy(alpha = c.alpha * it.opacity.toFloat()) } },
                colorStops = g.stops.map { it.position.toFloat() },
                tileMode = TileMode.Clamp,
            )
        }
        override fun equals(other: Any?): Boolean = other is TextGradientBrush && other.g == g
        override fun hashCode(): Int = g.hashCode()
    }
}

/**
 * flows10 #2600 — the scrim over an image block (`field_config.overlay_gradient`) and over a step's photo background
 * (`background.overlay_gradient`): the same gradient shape, default top → bottom, drawn over the photo and under the
 * content. Absent or unusable (< 2 stops) = nothing drawn, today's look.
 */
@androidx.compose.runtime.Composable
fun OverlayGradientScrim(raw: Any?, modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier) {
    val g = TextGradient.resolve(raw, defaultAngle = 180.0) ?: return
    androidx.compose.foundation.layout.Box(modifier.background(TextGradient.brush(g)).testTag("image.overlay_gradient"))
}
