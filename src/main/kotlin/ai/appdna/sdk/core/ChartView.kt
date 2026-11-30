package ai.appdna.sdk.core

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * #2429 — a line or bar graph of 2–12 labelled points: the `chart` content block (onboarding steps and in-app message
 * content blocks; settings in `field_config`) and the `chart` paywall section (the same keys in its `config`).
 *
 * Mirrors `src/lib/chart/chart-model.ts` and iOS `ChartModel`, pinned on all three by the shared fixture
 * `dto_parsing/chart_model`. The geometry (insets, the smooth curve's control points, the bubble, the bars) is the
 * console preview's (`ChartPreview.tsx`) and iOS `ChartView`'s.
 */
data class ChartModel(
    val type: String, // "line" | "bar"
    val labels: List<String>,
    val values: List<Double>,
    val fractions: List<Double>,
    val highlightIndex: Int, // -1 = none
    val highlightLabel: String,
    val color: String,
    val labelColor: String,
    val showLabels: Boolean,
    val showFill: Boolean,
    val smooth: Boolean,
    val animate: Boolean,
    val height: Double,
) {
    companion object {
        const val MAX_POINTS = 12
        const val MIN_POINTS = 2
        const val DEFAULT_COLOR = "#6366F1"
        const val DEFAULT_LABEL_COLOR = "#6B7280"
        const val DEFAULT_HEIGHT = 180.0
        const val MIN_HEIGHT = 80.0
        const val MAX_HEIGHT = 400.0

        const val LABEL_ROW = 18f
        const val BUBBLE_ROOM = 30f
        const val TOP_ROOM = 10f
        const val BOTTOM_ROOM = 6f
        const val INSET = 8f

        fun number(raw: Any?): Double? = when (raw) {
            null, is Boolean -> null
            is Number -> raw.toDouble().takeIf { it.isFinite() }
            is String -> raw.trim().takeIf { it.isNotEmpty() }?.toDoubleOrNull()?.takeIf { it.isFinite() }
            else -> null
        }

        private fun text(raw: Any?): String? = (raw as? String)?.trim()?.takeIf { it.isNotEmpty() }
        private fun flag(raw: Any?, fallback: Boolean): Boolean = (raw as? Boolean) ?: fallback

        /** Rounded half-up to 3 decimals, as the console (`Math.round`) and iOS do. */
        fun round3(v: Double): Double {
            val r = kotlin.math.floor(v * 1000 + 0.5) / 1000
            return if (r == 0.0) 0.0 else r
        }

        /** The readable points (label, value), in order, at most 12. */
        fun points(raw: Any?): List<Pair<String, Double>> {
            val list = raw as? List<*> ?: return emptyList()
            val out = mutableListOf<Pair<String, Double>>()
            for (p in list) {
                if (out.size >= MAX_POINTS) break
                val m = p as? Map<*, *> ?: continue
                val v = number(m["value"]) ?: continue
                val l = m["label"]
                val label = when (l) {
                    is String -> l
                    is Number -> number(l)?.let { if (it == kotlin.math.floor(it)) it.toLong().toString() else it.toString() } ?: ""
                    else -> ""
                }
                out.add(label to v)
            }
            return out
        }

        fun fractions(type: String, values: List<Double>): List<Double> {
            if (values.isEmpty()) return emptyList()
            val hi = values.max()
            val lo = if (type == "bar") minOf(0.0, values.min()) else values.min()
            if (hi - lo == 0.0) return values.map { if (type == "bar") (if (hi > 0) 1.0 else 0.0) else 0.5 }
            return values.map { round3((it - lo) / (hi - lo)) }
        }

        fun highlightIndex(raw: Any?, count: Int): Int {
            if (raw == "last") return if (count > 0) count - 1 else -1
            val n = number(raw) ?: return -1
            if (n != kotlin.math.floor(n) || n < 0 || n >= count) return -1
            return n.toInt()
        }

        fun height(raw: Any?): Double = number(raw)?.coerceIn(MIN_HEIGHT, MAX_HEIGHT) ?: DEFAULT_HEIGHT

        /** The chart to draw, or null when there is nothing to draw (fewer than 2 readable points). */
        fun from(config: Map<String, Any?>?, blockHeight: Any? = null): ChartModel? {
            val c = config ?: emptyMap()
            val type = if (c["chart_type"] == "bar") "bar" else "line"
            val pts = points(c["points"])
            if (pts.size < MIN_POINTS) return null
            return ChartModel(
                type = type,
                labels = pts.map { it.first },
                values = pts.map { it.second },
                fractions = fractions(type, pts.map { it.second }),
                highlightIndex = highlightIndex(c["highlight_index"], pts.size),
                highlightLabel = text(c["highlight_label"]) ?: "",
                color = text(c["color"]) ?: DEFAULT_COLOR,
                labelColor = text(c["label_color"]) ?: DEFAULT_LABEL_COLOR,
                showLabels = flag(c["show_labels"], true),
                showFill = flag(c["show_fill"], true),
                smooth = flag(c["smooth"], true),
                animate = flag(c["animate"], true),
                height = height(blockHeight ?: c["height"]),
            )
        }
    }

    val hasBubble: Boolean get() = highlightIndex >= 0 && highlightLabel.isNotEmpty()
    val top: Float get() = if (hasBubble) BUBBLE_ROOM else TOP_ROOM
    fun plotHeight(total: Float): Float = maxOf(10f, total - (if (showLabels) LABEL_ROW else 0f) - top - BOTTOM_ROOM)

    /** The line's points in a plot `width` wide (dp units). */
    fun linePoints(width: Float, plotHeight: Float): List<Offset> {
        val n = fractions.size
        return fractions.mapIndexed { i, f ->
            val x = if (n == 1) width / 2 else INSET + i * (width - 2 * INSET) / (n - 1)
            Offset(x, top + (1 - f.toFloat()) * plotHeight)
        }
    }

    /** The bar rectangles (left, top, width, height) in a plot `width` wide (dp units); each at least 2 tall. */
    fun barRects(width: Float, plotHeight: Float): List<FloatArray> {
        val slot = width / fractions.size
        val w = slot * 0.56f
        return fractions.mapIndexed { i, f ->
            val h = maxOf(2f, f.toFloat() * plotHeight)
            floatArrayOf(i * slot + (slot - w) / 2, top + plotHeight - h, w, h)
        }
    }

    /** What TalkBack reads: "Chart: Now 82, Week 8 74. Goal: Week 8." */
    val accessibilityLabel: String
        get() {
            fun fmt(v: Double) = if (v == kotlin.math.floor(v)) v.toLong().toString() else (kotlin.math.round(v * 100) / 100).toString()
            val pts = labels.indices.joinToString(", ") { "${labels[it]} ${fmt(values[it])}".trim() }
            var s = "Chart: $pts."
            if (hasBubble) s += " $highlightLabel: ${labels[highlightIndex].ifEmpty { fmt(values[highlightIndex]) }}."
            return s
        }
}

internal fun chartLinePath(pts: List<Offset>, smooth: Boolean, scale: Float): Path {
    val p = Path()
    if (pts.isEmpty()) return p
    p.moveTo(pts[0].x * scale, pts[0].y * scale)
    for (i in 1 until pts.size) {
        val a = pts[i - 1]
        val b = pts[i]
        if (smooth) {
            val mx = (a.x + b.x) / 2
            p.cubicTo(mx * scale, a.y * scale, mx * scale, b.y * scale, b.x * scale, b.y * scale)
        } else {
            p.lineTo(b.x * scale, b.y * scale)
        }
    }
    return p
}

/**
 * The chart. `progress` overrides the draw-in (a test draws a fixed frame); by default a chart that animates draws in
 * over 0.9 s (line) / 0.7 s (bars) on first composition, and one that does not starts drawn.
 */
@Composable
fun ChartView(model: ChartModel, modifier: Modifier = Modifier, progress: Float? = null) {
    val anim = remember(model) { Animatable(if (model.animate) 0f else 1f) }
    if (progress == null && model.animate) {
        LaunchedEffect(model) {
            anim.animateTo(1f, tween(if (model.type == "line") 900 else 700, easing = FastOutSlowInEasing))
        }
    }
    val shown = progress ?: anim.value
    val measurer = rememberTextMeasurer()
    val color = StyleEngine.parseColor(model.color)
    val labelColor = StyleEngine.parseColor(model.labelColor)
    Canvas(
        modifier
            .fillMaxWidth()
            .height(model.height.dp)
            .testTag("appdna_chart")
            .semantics { contentDescription = model.accessibilityLabel },
    ) {
        val s = density // px per dp
        val width = size.width / s
        val total = size.height / s
        val plotH = model.plotHeight(total)
        val n = model.fractions.size
        var hl: Offset? = null
        if (model.type == "line") {
            val pts = model.linePoints(width, plotH)
            val line = chartLinePath(pts, model.smooth, s)
            if (model.showFill) {
                val area = chartLinePath(pts, model.smooth, s).apply {
                    lineTo(pts.last().x * s, (model.top + plotH) * s)
                    lineTo(pts.first().x * s, (model.top + plotH) * s)
                    close()
                }
                drawPath(
                    area,
                    Brush.verticalGradient(listOf(color.copy(alpha = 0.28f), color.copy(alpha = 0f)), startY = model.top * s, endY = (model.top + plotH) * s),
                    alpha = shown,
                )
            }
            val drawn = if (shown >= 1f) line else Path().also { seg ->
                val pm = PathMeasure().apply { setPath(line, false) }
                pm.getSegment(0f, pm.length * shown, seg, true)
            }
            drawPath(drawn, color, style = Stroke(width = 3 * s, cap = StrokeCap.Round, join = StrokeJoin.Round))
            if (model.highlightIndex >= 0) {
                val p = pts[model.highlightIndex]
                hl = p
                if (shown >= 1f) {
                    drawCircle(color, radius = 6 * s, center = Offset(p.x * s, p.y * s))
                    drawCircle(Color.White, radius = 6 * s, center = Offset(p.x * s, p.y * s), style = Stroke(width = 2.5f * s))
                    drawCircle(color, radius = 4.75f * s, center = Offset(p.x * s, p.y * s))
                }
            }
        } else {
            val rects = model.barRects(width, plotH)
            rects.forEachIndexed { i, r ->
                val dim = model.highlightIndex >= 0 && i != model.highlightIndex
                val h = r[3] * shown
                val radius = minOf(6f, r[2] / 2) * s
                val path = Path().apply {
                    addRoundRect(
                        RoundRect(
                            left = r[0] * s, top = (r[1] + r[3] - h) * s, right = (r[0] + r[2]) * s, bottom = (r[1] + r[3]) * s,
                            topLeftCornerRadius = CornerRadius(radius), topRightCornerRadius = CornerRadius(radius),
                            bottomLeftCornerRadius = CornerRadius.Zero, bottomRightCornerRadius = CornerRadius.Zero,
                        ),
                    )
                }
                drawPath(path, color, alpha = if (dim) 0.35f else 1f)
            }
            if (model.highlightIndex >= 0) {
                val r = rects[model.highlightIndex]
                hl = Offset(r[0] + r[2] / 2, r[1])
            }
        }
        val p = hl
        if (p != null && model.hasBubble && shown >= 1f) {
            val w = maxOf(36f, model.highlightLabel.length * 7f + 20f)
            val cx = minOf(maxOf(w / 2, p.x), width - w / 2)
            val cy = maxOf(11f, p.y - 34f + 11f)
            drawRoundRect(color, topLeft = Offset((cx - w / 2) * s, (cy - 11) * s), size = Size(w * s, 22 * s), cornerRadius = CornerRadius(11 * s))
            val t = measurer.measure(model.highlightLabel, TextStyle(color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold))
            drawText(t, topLeft = Offset(cx * s - t.size.width / 2f, cy * s - t.size.height / 2f))
        }
        if (model.showLabels) {
            val xs = if (model.type == "line") model.linePoints(width, plotH).map { it.x } else (0 until n).map { (it + 0.5f) * (width / n) }
            for (i in 0 until n) {
                val t = measurer.measure(model.labels[i], TextStyle(color = labelColor, fontSize = 11.sp), maxLines = 1)
                val anchor = when {
                    model.type == "line" && i == 0 -> 0f
                    model.type == "line" && i == n - 1 -> t.size.width.toFloat()
                    else -> t.size.width / 2f
                }
                val baseline = t.firstBaseline
                drawText(t, topLeft = Offset(xs[i] * s - anchor, (total - 4) * s - baseline))
            }
        }
    }
}
