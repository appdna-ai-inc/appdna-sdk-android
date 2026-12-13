package ai.appdna.sdk.core

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.drawscope.clipRect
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
 * a line or bar graph of 2–12 labelled points: the `chart` content block (onboarding steps and in-app message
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
    /** The comparison line's fractions on the shared scale; null when there is no usable comparison. */
    val compareFractions: List<Double>? = null,
    val compareColor: String = DEFAULT_COMPARE_COLOR,
    val seriesLabel: String = "",
    val compareLabel: String = "",
    val showGrid: Boolean = false,
    val showEndpoints: Boolean = false,
    val showPoints: Boolean = false,
    val highlightIcon: String = "",
    /** Per point (bars): own colour, value label inside the bar, that label's colour; null = none. */
    val pointColors: List<String?> = emptyList(),
    val valueLabels: List<String?> = emptyList(),
    val valueLabelColors: List<String?> = emptyList(),
    val barTrackColor: String = "",
    val barWidth: Double = DEFAULT_BAR_WIDTH,
    val labelPosition: String = "bottom", // "bottom" | "top" (bars)
    /**
     * "" (none), "below" or "above": a flat fill of [compareColor] between the second line and the plot's
     * bottom / top, at [compareFillOpacity] (0–1, default 0.15). "above_baseline": only where the second line
     * rises above its own first value, the band between the line and that value's level.
     */
    val compareFill: String = "",
    val compareFillOpacity: Double = 0.15,
    /** points added to the second line's caption position (-120–120, default 0). */
    val compareLabelOffsetX: Double = 0.0,
    val compareLabelOffsetY: Double = 0.0,
    /** with either set, the series label is drawn as a badge at the plot's bottom-left (image, label, pill). */
    val seriesBadgeText: String = "",
    val seriesBadgeImageUrl: String = "",
    /**
     * `grid_top_value`: the top guide line's position from the plot's top, 0 (the top, today's look) to 1 (the bottom),
     * on the points' shared scale ([gridTop]). The middle line sits halfway from it to the bottom.
     */
    val gridTop: Double = 0.0,
) {
    val hasSeriesBadge: Boolean get() = seriesBadgeText.isNotEmpty() || seriesBadgeImageUrl.isNotEmpty()
    /**
     * The badge pill's text colour, read off its fill (the series `color`): dark on a light fill, white on a dark one
     * (`PaywallTextDefaults.readableHex`). iOS `ChartModel.seriesBadgeTextColor`, console `chartSeriesBadgeInk`.
     */
    val seriesBadgeTextColor: String get() = ai.appdna.sdk.paywalls.PaywallTextDefaults.readableHex(color)

    /** The three guide lines' positions from the plot's top (0..1). */
    val gridLines: List<Double> get() = listOf(0.0, 0.5, 1.0).map { gridTop + it * (1 - gridTop) }

    companion object {
        const val MAX_POINTS = 12
        const val MIN_POINTS = 2
        const val DEFAULT_COLOR = "#6366F1"
        const val DEFAULT_LABEL_COLOR = "#6B7280"
        const val DEFAULT_COMPARE_COLOR = "#EF4444"
        const val DEFAULT_HEIGHT = 180.0
        const val MIN_HEIGHT = 80.0
        const val MAX_HEIGHT = 400.0

        const val LABEL_ROW = 18f
        const val BUBBLE_ROOM = 30f
        const val TOP_ROOM = 10f
        const val BOTTOM_ROOM = 6f
        const val INSET = 8f
        /** A bar chart with label_position "top": the room each column keeps above its bar for up to 2 label lines. */
        const val TOP_LABEL_ROOM = 40f
        const val DEFAULT_BAR_WIDTH = 0.56

        fun barWidth(raw: Any?): Double = number(raw)?.coerceIn(0.2, 0.9) ?: DEFAULT_BAR_WIDTH

        /** `compare_fill`: "below" | "above" (trimmed, any case), anything else "" (none). Also "above_baseline". */
        fun compareFill(raw: Any?): String =
            (raw as? String)?.trim()?.lowercase()?.takeIf { it == "below" || it == "above" || it == "above_baseline" } ?: ""

        /** the series badge's row height. */
        const val BADGE_HEIGHT = 18f

        /** The per-point extras (color, value_label, value_label_color) of the READABLE points, in order. */
        private fun pointExtras(raw: Any?, key: String): List<String?> {
            val list = raw as? List<*> ?: return emptyList()
            val out = mutableListOf<String?>()
            for (p in list) {
                if (out.size >= MAX_POINTS) break
                val m = p as? Map<*, *> ?: continue
                number(m["value"]) ?: continue
                out.add(text(m[key]))
            }
            return out
        }

        fun number(raw: Any?): Double? = when (raw) {
            null, is Boolean -> null
            is Number -> raw.toDouble().takeIf { it.isFinite() }
            is String -> raw.trim().takeIf { it.isNotEmpty() }?.toDoubleOrNull()?.takeIf { it.isFinite() }
            else -> null
        }

        private fun text(raw: Any?): String? = (raw as? String)?.trim()?.takeIf { it.isNotEmpty() }
        private fun flag(raw: Any?, fallback: Boolean): Boolean = (raw as? Boolean) ?: fallback

        /** Rounded half-up to 3 decimals, as the console (`Math.round`) and iOS do. */
        fun roundTo3(v: Double): Double {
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
            return values.map { roundTo3((it - lo) / (hi - lo)) }
        }

        /**
         * `grid_top_value` as a fraction of the plot from its top, on the same scale as [fractions] (lo / hi over every
         * drawn value). Unreadable, or a flat scale, is 0; a value outside the plot clamps to its edge. Console
         * `chartGridTop`, iOS `ChartModel.gridTop`; shared fixture `dto_parsing/chart_grid_top`.
         */
        fun gridTop(type: String, values: List<Double>, raw: Any?): Double {
            val v = number(raw) ?: return 0.0
            if (values.isEmpty()) return 0.0
            val hi = values.max()
            val lo = if (type == "bar") minOf(0.0, values.min()) else values.min()
            if (hi - lo == 0.0) return 0.0
            return roundTo3(1 - ((v - lo) / (hi - lo)).coerceIn(0.0, 1.0))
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
            val compare = if (type == "line") points(c["compare_points"]) else emptyList()
            val hasCompare = compare.size == pts.size
            val allValues = pts.map { it.second } + (if (hasCompare) compare.map { it.second } else emptyList())
            val both = fractions(type, allValues)
            return ChartModel(
                type = type,
                labels = pts.map { it.first },
                values = pts.map { it.second },
                fractions = both.take(pts.size),
                highlightIndex = highlightIndex(c["highlight_index"], pts.size),
                highlightLabel = text(c["highlight_label"]) ?: "",
                color = text(c["color"]) ?: DEFAULT_COLOR,
                labelColor = text(c["label_color"]) ?: DEFAULT_LABEL_COLOR,
                showLabels = flag(c["show_labels"], true),
                showFill = flag(c["show_fill"], true),
                smooth = flag(c["smooth"], true),
                animate = flag(c["animate"], true),
                height = height(blockHeight ?: c["height"]),
                compareFractions = if (hasCompare) both.drop(pts.size) else null,
                compareColor = text(c["compare_color"]) ?: DEFAULT_COMPARE_COLOR,
                seriesLabel = text(c["series_label"]) ?: "",
                compareLabel = text(c["compare_label"]) ?: "",
                showGrid = flag(c["show_grid"], false),
                showEndpoints = flag(c["show_endpoints"], false),
                showPoints = flag(c["show_points"], false),
                highlightIcon = text(c["highlight_icon"]) ?: "",
                pointColors = pointExtras(c["points"], "color"),
                valueLabels = pointExtras(c["points"], "value_label"),
                valueLabelColors = pointExtras(c["points"], "value_label_color"),
                barTrackColor = text(c["bar_track_color"]) ?: "",
                barWidth = barWidth(c["bar_width"]),
                labelPosition = if (c["label_position"] == "top") "top" else "bottom",
                compareFill = compareFill(c["compare_fill"]),
                compareFillOpacity = number(c["compare_fill_opacity"])?.coerceIn(0.0, 1.0) ?: 0.15,
                compareLabelOffsetX = number(c["compare_label_offset_x"])?.coerceIn(-120.0, 120.0) ?: 0.0,
                compareLabelOffsetY = number(c["compare_label_offset_y"])?.coerceIn(-120.0, 120.0) ?: 0.0,
                seriesBadgeText = text(c["series_badge_text"]) ?: "",
                seriesBadgeImageUrl = text(c["series_badge_image_url"]) ?: "",
                gridTop = gridTop(type, allValues, c["grid_top_value"]),
            )
        }
    }

    val hasBubble: Boolean get() = highlightIndex >= 0 && highlightLabel.isNotEmpty()
    val top: Float get() = if (hasBubble) BUBBLE_ROOM else TOP_ROOM
    val topLabels: Boolean get() = type == "bar" && labelPosition == "top"
    fun plotHeight(total: Float): Float = maxOf(10f, total - (if (showLabels && !topLabels) LABEL_ROW else 0f) - top - BOTTOM_ROOM)

    /** The line's points in a plot `width` wide (dp units). */
    fun linePoints(width: Float, plotHeight: Float): List<Offset> = pointsOf(fractions, width, plotHeight)

    /** The comparison line's points, on the same geometry (empty without a comparison). */
    fun comparePoints(width: Float, plotHeight: Float): List<Offset> = compareFractions?.let { pointsOf(it, width, plotHeight) } ?: emptyList()

    private fun pointsOf(fractions: List<Double>, width: Float, plotHeight: Float): List<Offset> {
        val n = fractions.size
        return fractions.mapIndexed { i, f ->
            val x = if (n == 1) width / 2 else INSET + i * (width - 2 * INSET) / (n - 1)
            Offset(x, top + (1 - f.toFloat()) * plotHeight)
        }
    }

    /** The bar rectangles (left, top, width, height) in a plot `width` wide (dp units); each at least 2 tall. */
    fun barRects(width: Float, plotHeight: Float): List<FloatArray> {
        val slot = width / fractions.size
        val w = slot * barWidth.toFloat()
        val barMax = if (topLabels && showLabels) maxOf(2f, plotHeight - TOP_LABEL_ROOM) else plotHeight
        return fractions.mapIndexed { i, f ->
            val h = maxOf(2f, f.toFloat() * barMax)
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

/**
 * A smooth line's segments as cubic control points: a monotone cubic (Fritsch-Carlson tangents) through the points. It never
 * rises above or falls below the two values it runs between, is flat only at a real turning point or along a level run, and
 * draws two points as a straight line. iOS `ChartCurve`, console `chartCurve`; fixture `dto_parsing/chart_line_curve`.
 */
internal object ChartCurve {
    data class Segment(val c1: Offset, val c2: Offset)

    fun segments(pts: List<Offset>): List<Segment> {
        val n = pts.size
        if (n < 2) return emptyList()
        val slope = FloatArray(n - 1) { i ->
            val dx = pts[i + 1].x - pts[i].x
            if (dx == 0f) 0f else (pts[i + 1].y - pts[i].y) / dx
        }
        val m = FloatArray(n) { i ->
            when {
                i == 0 -> slope[0]
                i == n - 1 -> slope[n - 2]
                slope[i - 1] * slope[i] <= 0f -> 0f
                else -> (slope[i - 1] + slope[i]) / 2f
            }
        }
        for (i in slope.indices) {
            val d = slope[i]
            if (d == 0f) {
                m[i] = 0f
                m[i + 1] = 0f
                continue
            }
            val a = m[i] / d
            val b = m[i + 1] / d
            val s = a * a + b * b
            if (s > 9f) {
                val t = 3f / kotlin.math.sqrt(s)
                m[i] = t * a * d
                m[i + 1] = t * b * d
            }
        }
        return slope.indices.map { i ->
            val h = (pts[i + 1].x - pts[i].x) / 3f
            Segment(Offset(pts[i].x + h, pts[i].y + m[i] * h), Offset(pts[i + 1].x - h, pts[i + 1].y - m[i + 1] * h))
        }
    }
}

internal fun chartLinePath(pts: List<Offset>, smooth: Boolean, scale: Float): Path {
    val p = Path()
    if (pts.isEmpty()) return p
    p.moveTo(pts[0].x * scale, pts[0].y * scale)
    val curve = if (smooth) ChartCurve.segments(pts) else emptyList()
    for (i in 1 until pts.size) {
        val b = pts[i]
        if (smooth) {
            val s = curve[i - 1]
            p.cubicTo(s.c1.x * scale, s.c1.y * scale, s.c2.x * scale, s.c2.y * scale, b.x * scale, b.y * scale)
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
    // a series badge (an image, the label and a pill) is laid out over the canvas at the plot's bottom-left.
    androidx.compose.foundation.layout.Box(modifier.fillMaxWidth().height(model.height.dp)) {
    Canvas(
        Modifier
            .matchParentSize()
            .testTag("appdna_chart")
            .semantics { contentDescription = model.accessibilityLabel },
    ) {
        val s = density // px per dp
        val width = size.width / s
        val total = size.height / s
        val plotH = model.plotHeight(total)
        val n = model.fractions.size
        var hl: Offset? = null
        if (model.showGrid) {
            for (g in model.gridLines.map { it.toFloat() }) {
                val y = (model.top + g * plotH) * s
                drawLine(labelColor.copy(alpha = 0.35f), Offset(0f, y), Offset(width * s, y), strokeWidth = 1 * s,
                    pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(3 * s, 4 * s)))
            }
        }
        if (model.type == "line") {
            val pts = model.linePoints(width, plotH)
            val cmp = model.comparePoints(width, plotH)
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
            fun trimmed(full: Path): Path = if (shown >= 1f) full else Path().also { seg ->
                val pm = PathMeasure().apply { setPath(full, false) }
                pm.getSegment(0f, pm.length * shown, seg, true)
            }
            if (cmp.isNotEmpty() && model.compareFill == "above_baseline") {
                // the band between the comparison line and its first value's level, only where the line rises
                // above it: the area closed to that level, clipped to the canvas above it.
                val base = cmp.first().y * s
                val area = chartLinePath(cmp, model.smooth, s).apply {
                    lineTo(cmp.last().x * s, base)
                    lineTo(cmp.first().x * s, base)
                    close()
                }
                clipRect(left = 0f, top = 0f, right = size.width, bottom = base) {
                    drawPath(area, StyleEngine.parseColor(model.compareColor).copy(alpha = model.compareFillOpacity.toFloat()), alpha = shown)
                }
            } else if (cmp.isNotEmpty() && model.compareFill.isNotEmpty()) {
                // the comparison fill, between its line and the plot's bottom or top.
                val edge = (if (model.compareFill == "above") model.top else model.top + plotH) * s
                val area = chartLinePath(cmp, model.smooth, s).apply {
                    lineTo(cmp.last().x * s, edge)
                    lineTo(cmp.first().x * s, edge)
                    close()
                }
                drawPath(area, StyleEngine.parseColor(model.compareColor).copy(alpha = model.compareFillOpacity.toFloat()), alpha = shown)
            }
            if (cmp.isNotEmpty()) {
                drawPath(trimmed(chartLinePath(cmp, model.smooth, s)), StyleEngine.parseColor(model.compareColor),
                    style = Stroke(width = 3 * s, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            drawPath(trimmed(line), color, style = Stroke(width = 3 * s, cap = StrokeCap.Round, join = StrokeJoin.Round))
            val rings = if (model.showPoints) pts else if (model.showEndpoints) listOf(pts.first(), pts.last()) else emptyList()
            run {
                for (e in rings) {
                    drawCircle(Color.White, radius = 5 * s, center = Offset(e.x * s, e.y * s))
                    drawCircle(color, radius = 5 * s, center = Offset(e.x * s, e.y * s), style = Stroke(width = 2.5f * s))
                }
            }
            // A line's caption: 12sp semibold, its trailing edge at the line's last x (the console's textAnchor="end").
            fun caption(text: String, c: Color, endX: Float, baseline: Float) {
                if (shown < 1f) return
                val t = measurer.measure(text, TextStyle(color = c, fontSize = 12.sp, fontWeight = FontWeight.SemiBold), maxLines = 1)
                drawText(t, topLeft = Offset(endX * s - t.size.width, baseline * s - t.firstBaseline))
            }
            if (model.seriesLabel.isNotEmpty() && !model.hasSeriesBadge) caption(model.seriesLabel, color, pts.last().x, pts.last().y - 10f)
            if (model.compareLabel.isNotEmpty() && cmp.isNotEmpty()) {
                val cl = cmp.last()
                caption(model.compareLabel, StyleEngine.parseColor(model.compareColor), cl.x + model.compareLabelOffsetX.toFloat(),
                    cl.y + (if (cl.y < pts.last().y) 20f else -10f) + model.compareLabelOffsetY.toFloat())
            }
            if (model.highlightIndex >= 0) {
                val p = pts[model.highlightIndex]
                hl = p
                if (shown >= 1f && model.highlightIcon.isEmpty()) {
                    drawCircle(color, radius = 6 * s, center = Offset(p.x * s, p.y * s))
                    drawCircle(Color.White, radius = 6 * s, center = Offset(p.x * s, p.y * s), style = Stroke(width = 2.5f * s))
                    drawCircle(color, radius = 4.75f * s, center = Offset(p.x * s, p.y * s))
                } else if (shown >= 1f) {
                    drawCircle(color, radius = 12 * s, center = Offset(p.x * s, p.y * s))
                    drawCircle(Color.White, radius = 12 * s, center = Offset(p.x * s, p.y * s), style = Stroke(width = 2f * s))
                    val t = measurer.measure(model.highlightIcon, TextStyle(fontSize = 13.sp))
                    drawText(t, topLeft = Offset(p.x * s - t.size.width / 2f, p.y * s - t.size.height / 2f))
                }
            }
        } else {
            val rects = model.barRects(width, plotH)
            val tracked = model.barTrackColor.isNotEmpty()
            rects.forEachIndexed { i, r ->
                val dim = model.highlightIndex >= 0 && i != model.highlightIndex
                val h = r[3] * shown
                val fill = model.pointColors.getOrNull(i)?.let { StyleEngine.parseColor(it) } ?: color
                if (tracked) {
                    val radius = minOf(12f, r[2] / 4)
                    drawRoundRect(StyleEngine.parseColor(model.barTrackColor), topLeft = Offset(r[0] * s, model.top * s),
                        size = Size(r[2] * s, plotH * s), cornerRadius = CornerRadius(radius * s))
                    val rr = minOf(radius, h / 2) * s
                    drawRoundRect(fill, topLeft = Offset(r[0] * s, (r[1] + r[3] - h) * s), size = Size(r[2] * s, h * s),
                        cornerRadius = CornerRadius(rr), alpha = if (dim) 0.35f else 1f)
                } else {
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
                    drawPath(path, fill, alpha = if (dim) 0.35f else 1f)
                }
                val vl = model.valueLabels.getOrNull(i)
                if (vl != null && shown >= 1f) {
                    val inside = r[3] >= 30f
                    val vc = model.valueLabelColors.getOrNull(i) ?: if (inside) "#FFFFFF" else model.labelColor
                    val t = measurer.measure(vl, TextStyle(color = StyleEngine.parseColor(vc), fontSize = 13.sp, fontWeight = FontWeight.SemiBold), maxLines = 1)
                    val baseline = if (inside) r[1] + r[3] - 12f else r[1] - 6f
                    drawText(t, topLeft = Offset((r[0] + r[2] / 2) * s - t.size.width / 2f, baseline * s - t.firstBaseline))
                }
                if (model.topLabels && model.showLabels) {
                    model.labels[i].split("\n").take(2).forEachIndexed { j, line ->
                        val t = measurer.measure(line, TextStyle(color = labelColor, fontSize = 13.sp, fontWeight = FontWeight.SemiBold), maxLines = 1)
                        drawText(t, topLeft = Offset((r[0] + r[2] / 2) * s - t.size.width / 2f, (model.top + 18f + 16f * j) * s - t.firstBaseline))
                    }
                }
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
        if (model.showLabels && !model.topLabels) {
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
    if (model.type == "line" && model.hasSeriesBadge && shown >= 1f) {
        val plotH = model.plotHeight(model.height.toFloat())
        val firstX = model.linePoints(1000f, plotH).first().x
        ChartSeriesBadge(model, color, Modifier.offset(x = firstX.dp, y = (model.top + plotH - 10f - ChartModel.BADGE_HEIGHT / 2f).dp))
    }
    } // Box
}

/** the series as a badge: its image (14dp), its label (12sp semibold) and a pill in the series colour. */
@Composable
private fun ChartSeriesBadge(model: ChartModel, color: Color, modifier: Modifier) {
    androidx.compose.foundation.layout.Row(
        modifier.height(ChartModel.BADGE_HEIGHT.dp).testTag("appdna_chart_series_badge"),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        if (model.seriesBadgeImageUrl.isNotEmpty()) {
            NetworkImage(url = model.seriesBadgeImageUrl, modifier = Modifier.size(14.dp),
                contentScale = androidx.compose.ui.layout.ContentScale.Fit, placeholderColor = Color.Transparent)
        }
        if (model.seriesLabel.isNotEmpty()) {
            // A line that fits the 18dp row (the Material default 24sp line overflowed it).
            androidx.compose.material3.Text(model.seriesLabel, color = color, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, lineHeight = 16.sp)
        }
        if (model.seriesBadgeText.isNotEmpty()) {
            // A 12sp line, as the console's pill (`lineHeight: 12px`, 2 + 12 + 2 = 16 in the 18dp row). Without it
            // the Material default 24sp line made the pill 28dp tall in an 18dp row, and the row cut its text's bottom.
            androidx.compose.material3.Text(model.seriesBadgeText, color = StyleEngine.parseColor(model.seriesBadgeTextColor), fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                lineHeight = 12.sp,
                style = androidx.compose.material3.LocalTextStyle.current.copy(lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(
                    alignment = androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center,
                    trim = androidx.compose.ui.text.style.LineHeightStyle.Trim.None)),
                modifier = Modifier.background(color, androidx.compose.foundation.shape.RoundedCornerShape(50)).padding(horizontal = 6.dp, vertical = 2.dp)
                    .testTag("appdna_chart_series_badge_pill"))
        }
    }
}
