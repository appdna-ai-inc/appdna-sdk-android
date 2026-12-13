package ai.appdna.sdk.core

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.LinearGradientShader
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import kotlin.math.cos
import kotlin.math.sin

/**
 * The one background gradient of an onboarding step, a survey and a styled container: each colour at its stop's
 * authored `position`, spanning the box it is drawn in. Same rules as iOS `StyleEngine.gradientLocations`.
 */
internal object BackgroundGradient {
    /** The stop position of a stop that authored none ([GradientStopConfig.position]). */
    const val UNSET: Double = Double.NaN

    /**
     * Each stop's place along the gradient, 0..1. `position` is a percentage, as the console writes it; a stop with none
     * takes the even spread. A position below the one before it is raised to it, as CSS does. A list whose positions are
     * all within 0-1 is read as fractions, not as the first 1% of the box.
     */
    fun locations(positions: List<Double>): List<Float> {
        val n = maxOf(positions.size - 1, 1)
        val scale = if ((positions.filter { it.isFinite() }.maxOrNull() ?: 0.0) > 1.0) 100.0 else 1.0
        var last = 0.0
        return positions.mapIndexed { i, p ->
            last = maxOf(last, (if (p.isFinite()) p / scale else i.toDouble() / n).coerceIn(0.0, 1.0))
            last.toFloat()
        }
    }

    /** The brush for an authored gradient, or null with fewer than two stops. A CSS angle: 180 (the default) runs top to bottom. */
    fun brush(gradient: GradientConfig?): Brush? {
        val stops = gradient?.stops?.takeIf { it.size >= 2 } ?: return null
        val colors = stops.map { StyleEngine.parseColor(it.color) }
        val at = locations(stops.map { it.position })
        return if (gradient.type == "radial") Brush.radialGradient(*at.zip(colors).toTypedArray())
        else Linear(gradient.angle ?: 180.0, colors, at)
    }

    /**
     * Spans the actual box, with iOS's per-axis unit points: from (0.5 - dx/2, 0.5 - dy/2) to (0.5 + dx/2, 0.5 + dy/2),
     * dx = sin, dy = -cos. A named class with value equality, so an unchanged gradient does not rebuild its shader.
     */
    private data class Linear(val angle: Double, val colors: List<Color>, val at: List<Float>) : ShaderBrush() {
        override fun createShader(size: Size): Shader {
            val rads = Math.toRadians(angle)
            val dx = sin(rads).toFloat()
            val dy = -cos(rads).toFloat()
            return LinearGradientShader(
                from = Offset((0.5f - dx / 2f) * size.width, (0.5f - dy / 2f) * size.height),
                to = Offset((0.5f + dx / 2f) * size.width, (0.5f + dy / 2f) * size.height),
                colors = colors,
                colorStops = at,
                tileMode = TileMode.Clamp,
            )
        }
    }
}
