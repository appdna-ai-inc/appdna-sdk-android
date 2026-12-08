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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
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
 * the before/after chart: `chart_type: "stacked_pair"` on the `chart` content block (`field_config`) and the `chart`
 * paywall section (`config`). Two panels side by side, each a title, a caption, a big figure and per-day stacked bars,
 * both on ONE vertical scale.
 *
 * Mirrors `src/lib/chart/stacked-pair-model.ts` and iOS `StackedPairModel`, pinned on all three by the shared fixture
 * `dto_parsing/chart_stacked_pair`. The geometry is the console preview's (`ChartPreview.tsx` `StackedPairSvg`).
 */
data class StackedPairModel(
    val panels: List<Panel>,
    val titleColor: String,
    val valueColor: String,
    val labelColor: String,
    val panelColor: String,
    val averageColor: String,
    val barWidth: Double,
    val showGrid: Boolean,
    val showLabels: Boolean,
    val animate: Boolean,
    val height: Double,
    /** `panels_joined`: one card behind both panels and a divider down the middle of the gap. */
    val panelsJoined: Boolean = false,
    /** `divider_color`; "" = the label colour at 35%. */
    val dividerColor: String = "",
    /** `title_font_weights`: line 1 and line 2's weights, 100-900. */
    val titleWeights: List<Int> = listOf(DEFAULT_TITLE_WEIGHT, DEFAULT_TITLE_WEIGHT),
    /** `value_font_weight`: the big figures' weight, 100-900 (unset 600). */
    val valueWeight: Int = DEFAULT_VALUE_WEIGHT,
    /** `average_line_style`: "dashed" (unset) or "dotted". */
    val averageStyle: String = "dashed",
) {
    data class Segment(val value: Double, val color: String, val fraction: Double)
    data class Day(val label: String, val segments: List<Segment>)
    data class Panel(
        val title: String,
        val label: String,
        val valueText: String,
        val days: List<Day>,
        /** 0..1 on the shared scale; -1 = no average line. */
        val averageFraction: Double,
    )

    /** The vertical rows, shared by both panels so their bars sit on one baseline (dp). */
    data class Rows(val titleH: Float, val captionH: Float, val valueH: Float, val dayH: Float, val plotTop: Float, val plotH: Float) {
        val plotBottom: Float get() = plotTop + plotH
    }

    companion object {
        const val TYPE = "stacked_pair"
        const val MAX_DAYS = 12
        const val MAX_SEGMENTS = 6
        const val DEFAULT_VALUE_COLOR = "#111827"
        const val DEFAULT_AVERAGE_COLOR = "#34D399"
        val PALETTE = listOf("#1677FF", "#22B8CF", "#F59F00", "#8E8E99")

        const val GAP = 12f
        const val TITLE_LINE = 22f
        const val TITLE_PAD = 8f
        const val CARD_PAD = 10f
        const val CAPTION_ROW = 16f
        const val VALUE_ROW = 28f
        const val PLOT_GAP = 6f
        const val DAY_ROW = 16f
        const val CARD_RADIUS = 12f
        const val DEFAULT_TITLE_WEIGHT = 500
        const val DEFAULT_VALUE_WEIGHT = 600

        /**
         * `value_font_weight`: rounded to the nearest 100 and clamped 100-900; unset or unreadable = 600. Console
         * `stackedPairValueWeight`, iOS `StackedPairModel.valueWeight`.
         */
        fun valueWeight(raw: Any?): Int {
            val n = ChartModel.number(raw) ?: return DEFAULT_VALUE_WEIGHT
            return (Math.round(n / 100.0) * 100).toInt().coerceIn(100, 900)
        }

        /** `average_line_style`: "dotted" (trimmed, any case); anything else is "dashed". Console `stackedPairAverageStyle`. */
        fun averageStyle(raw: Any?): String =
            if ((raw as? String)?.trim()?.lowercase() == "dotted") "dotted" else "dashed"

        /**
         * `title_font_weights`: [line 1, line 2], each rounded to the nearest 100 and clamped 100-900; a missing or
         * unreadable entry is 500. Console `stackedPairTitleWeights`, iOS `StackedPairModel.titleWeights`.
         */
        fun titleWeights(raw: Any?): List<Int> {
            val list = raw as? List<*> ?: emptyList<Any?>()
            return (0 until 2).map { i ->
                val n = ChartModel.number(list.getOrNull(i)) ?: return@map DEFAULT_TITLE_WEIGHT
                (Math.round(n / 100.0) * 100).toInt().coerceIn(100, 900)
            }
        }

        private fun text(raw: Any?): String? = (raw as? String)?.trim()?.takeIf { it.isNotEmpty() }
        private fun flag(raw: Any?, fallback: Boolean): Boolean = (raw as? Boolean) ?: fallback

        private fun labelText(raw: Any?): String = when (raw) {
            is String -> raw
            is Number -> ChartModel.number(raw)?.let { if (it == kotlin.math.floor(it)) it.toLong().toString() else it.toString() } ?: ""
            else -> ""
        }

        fun titleLines(title: String): List<String> =
            if (title.isEmpty()) emptyList() else title.split("\n").map { it.trim() }.take(2)

        /** The pair to draw, or null when the config is not a stacked pair or has fewer than 2 panels. */
        fun from(config: Map<String, Any?>?, blockHeight: Any? = null): StackedPairModel? {
            val c = config ?: emptyMap()
            if (c["chart_type"] != TYPE) return null
            val rawPanels = (c["panels"] as? List<*> ?: emptyList<Any?>()).filterIsInstance<Map<*, *>>()
            if (rawPanels.size < 2) return null
            val authored: List<String?> = (c["segment_colors"] as? List<*> ?: emptyList<Any?>()).map { text(it) }

            data class RawPanel(val title: String, val label: String, val valueText: String, val average: Double?, val days: List<Pair<String, List<Pair<Double, String>>>>)
            val raws = rawPanels.take(2).map { p ->
                val days = (p["days"] as? List<*> ?: emptyList<Any?>()).filterIsInstance<Map<*, *>>().take(MAX_DAYS).map { d ->
                    val segs = mutableListOf<Pair<Double, String>>()
                    for (s in d["segments"] as? List<*> ?: emptyList<Any?>()) {
                        if (segs.size >= MAX_SEGMENTS) break
                        val m = s as? Map<*, *> ?: continue
                        val v = ChartModel.number(m["value"]) ?: continue
                        if (v < 0) continue
                        val i = segs.size
                        val color = text(m["color"]) ?: authored.getOrNull(i) ?: PALETTE[i % PALETTE.size]
                        segs.add(v to color)
                    }
                    labelText(d["label"]) to segs.toList()
                }
                val avg = ChartModel.number(p["average"])?.takeIf { it >= 0 }
                RawPanel(
                    title = (p["title"] as? String)?.trim() ?: "",
                    label = text(p["label"]) ?: "",
                    valueText = text(p["value_text"]) ?: "",
                    average = avg,
                    days = days,
                )
            }

            var top = 0.0
            for (p in raws) {
                for (d in p.days) top = maxOf(top, d.second.sumOf { it.first })
                p.average?.let { top = maxOf(top, it) }
            }
            fun frac(v: Double) = if (top > 0) ChartModel.roundTo3(v / top) else 0.0
            val panels = raws.map { p ->
                Panel(
                    title = p.title,
                    label = p.label,
                    valueText = p.valueText,
                    days = p.days.map { d -> Day(d.first, d.second.map { Segment(it.first, it.second, frac(it.first)) }) },
                    averageFraction = p.average?.let { frac(it) } ?: -1.0,
                )
            }
            val valueColor = text(c["value_color"]) ?: DEFAULT_VALUE_COLOR
            return StackedPairModel(
                panels = panels,
                titleColor = text(c["title_color"]) ?: valueColor,
                valueColor = valueColor,
                labelColor = text(c["label_color"]) ?: ChartModel.DEFAULT_LABEL_COLOR,
                panelColor = text(c["panel_color"]) ?: "",
                averageColor = text(c["average_color"]) ?: DEFAULT_AVERAGE_COLOR,
                barWidth = ChartModel.barWidth(c["bar_width"]),
                showGrid = flag(c["show_grid"], false),
                showLabels = flag(c["show_labels"], true),
                animate = flag(c["animate"], true),
                height = ChartModel.height(blockHeight ?: c["height"]),
                panelsJoined = flag(c["panels_joined"], false),
                dividerColor = text(c["divider_color"]) ?: "",
                titleWeights = titleWeights(c["title_font_weights"]),
                valueWeight = valueWeight(c["value_font_weight"]),
                averageStyle = averageStyle(c["average_line_style"]),
            )
        }

        fun panelFrame(width: Float, index: Int): Pair<Float, Float> {
            val w = (width - GAP) / 2
            return index * (w + GAP) to w
        }
    }

    /** What TalkBack reads: "Chart: Before 6h 32m, After 1h 49m." */
    val accessibilityLabel: String
        get() {
            val parts = panels.map { p ->
                listOf(titleLines(p.title).joinToString(" "), p.valueText).filter { it.isNotEmpty() }.joinToString(" ")
            }.filter { it.isNotEmpty() }
            return if (parts.isEmpty()) "Chart" else "Chart: ${parts.joinToString(", ")}."
        }

    val rows: Rows
        get() {
            val lines = panels.maxOfOrNull { titleLines(it.title).size } ?: 0
            val titleH = if (lines > 0) lines * TITLE_LINE + TITLE_PAD else 0f
            val captionH = if (panels.any { it.label.isNotEmpty() }) CAPTION_ROW else 0f
            val valueH = if (panels.any { it.valueText.isNotEmpty() }) VALUE_ROW else 0f
            val anyDay = panels.any { p -> p.days.any { it.label.isNotEmpty() } }
            val dayH = if (showLabels && anyDay) DAY_ROW else 0f
            val plotTop = titleH + CARD_PAD + captionH + valueH + (if (captionH + valueH > 0) PLOT_GAP else 0f)
            val plotBottom = height.toFloat() - CARD_PAD - dayH
            return Rows(titleH, captionH, valueH, dayH, plotTop, maxOf(10f, plotBottom - plotTop))
        }

    /** Each day's segments in panel [index] as (left, top, width, height, colour), bottom first; zero heights left out. */
    fun segmentRects(width: Float, index: Int): List<List<Pair<FloatArray, String>>> {
        val r = rows
        val p = panels[index]
        val (x, w) = panelFrame(width, index)
        val innerX = x + CARD_PAD
        val slot = (w - 2 * CARD_PAD) / maxOf(1, p.days.size)
        val bw = slot * barWidth.toFloat()
        return p.days.mapIndexed { i, d ->
            var acc = 0f
            val bx = innerX + i * slot + (slot - bw) / 2
            val out = mutableListOf<Pair<FloatArray, String>>()
            for (s in d.segments) {
                val h = s.fraction.toFloat() * r.plotH
                if (h > 0f) out.add(floatArrayOf(bx, r.plotBottom - acc - h, bw, h) to s.color)
                acc += h
            }
            out
        }
    }

    fun dayCentres(width: Float, index: Int): List<Float> {
        val p = panels[index]
        val (x, w) = panelFrame(width, index)
        val slot = (w - 2 * CARD_PAD) / maxOf(1, p.days.size)
        return p.days.indices.map { x + CARD_PAD + (it + 0.5f) * slot }
    }
}

/**
 * The before/after pair. `progress` overrides the grow-in (a test draws a fixed frame); by default a pair that
 * animates grows over 0.7 s on first composition, and one that does not starts drawn.
 */
@Composable
fun StackedPairView(model: StackedPairModel, modifier: Modifier = Modifier, progress: Float? = null) {
    val anim = remember(model) { Animatable(if (model.animate) 0f else 1f) }
    if (progress == null && model.animate) {
        LaunchedEffect(model) { anim.animateTo(1f, tween(700, easing = FastOutSlowInEasing)) }
    }
    val shown = progress ?: anim.value
    val measurer = rememberTextMeasurer()
    val titleColor = StyleEngine.parseColor(model.titleColor)
    val valueColor = StyleEngine.parseColor(model.valueColor)
    val labelColor = StyleEngine.parseColor(model.labelColor)
    Canvas(
        modifier
            .fillMaxWidth()
            .height(model.height.dp)
            .testTag("appdna_chart_pair")
            .semantics { contentDescription = model.accessibilityLabel },
    ) {
        val s = density
        val width = size.width / s
        val total = size.height / s
        val r = model.rows
        fun text(str: String, style: TextStyle, x: Float, baseline: Float, anchor: Float) {
            val t = measurer.measure(str, style, maxLines = 1)
            drawText(t, topLeft = Offset(x * s - t.size.width * anchor, baseline * s - t.firstBaseline))
        }
        // `panels_joined`: one card behind both panels, and a divider down the middle of the gap, the full height.
        if (model.panelsJoined && model.panelColor.isNotEmpty()) {
            drawRoundRect(
                StyleEngine.parseColor(model.panelColor),
                topLeft = Offset(0f, r.titleH * s),
                size = Size(width * s, (total - r.titleH) * s),
                cornerRadius = CornerRadius(StackedPairModel.CARD_RADIUS * s),
            )
        }
        if (model.panelsJoined) {
            val divider = if (model.dividerColor.isEmpty()) labelColor.copy(alpha = 0.35f) else StyleEngine.parseColor(model.dividerColor)
            drawLine(divider, Offset(width / 2 * s, 0f), Offset(width / 2 * s, total * s), strokeWidth = 1 * s)
        }
        model.panels.forEachIndexed { pi, p ->
            val (px, pw) = StackedPairModel.panelFrame(width, pi)
            val innerX = px + StackedPairModel.CARD_PAD
            val innerW = pw - 2 * StackedPairModel.CARD_PAD
            if (model.panelColor.isNotEmpty() && !model.panelsJoined) {
                drawRoundRect(
                    StyleEngine.parseColor(model.panelColor),
                    topLeft = Offset(px * s, r.titleH * s),
                    size = Size(pw * s, (total - r.titleH) * s),
                    cornerRadius = CornerRadius(StackedPairModel.CARD_RADIUS * s),
                )
            }
            StackedPairModel.titleLines(p.title).forEachIndexed { j, line ->
                val style = TextStyle(color = titleColor, fontSize = 18.sp, fontWeight = FontWeight(model.titleWeights.getOrElse(j) { StackedPairModel.DEFAULT_TITLE_WEIGHT }))
                text(line, style, px + pw / 2, (j + 1) * StackedPairModel.TITLE_LINE - 5f, 0.5f)
            }
            if (p.label.isNotEmpty()) {
                text(p.label, TextStyle(color = labelColor, fontSize = 11.sp), innerX, r.titleH + StackedPairModel.CARD_PAD + 12f, 0f)
            }
            if (p.valueText.isNotEmpty()) {
                val style = TextStyle(color = valueColor, fontSize = 22.sp, fontWeight = FontWeight(model.valueWeight))
                text(p.valueText, style, innerX, r.titleH + StackedPairModel.CARD_PAD + r.captionH + 22f, 0f)
            }
            if (model.showGrid) {
                for (g in listOf(0f, 0.5f, 1f)) {
                    val y = (r.plotTop + g * r.plotH) * s
                    drawLine(labelColor.copy(alpha = 0.35f), Offset(innerX * s, y), Offset((innerX + innerW) * s, y), strokeWidth = 1 * s,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(3 * s, 4 * s)))
                }
            }
            for (day in model.segmentRects(width, pi)) {
                for ((rect, hex) in day) {
                    // grown from the plot's bottom: every y scales towards plotBottom by `shown`.
                    val top = r.plotBottom - (r.plotBottom - rect[1]) * shown
                    val h = rect[3] * shown
                    drawRect(StyleEngine.parseColor(hex), topLeft = Offset(rect[0] * s, top * s), size = Size(rect[2] * s, h * s))
                }
            }
            if (p.averageFraction >= 0) {
                val y = (r.plotTop + (1 - p.averageFraction.toFloat()) * r.plotH) * s
                // `average_line_style`: a 1.5 dash 4 on 3, or circular 1.5 dots 4 apart (a zero-length dash with a round cap).
                val dotted = model.averageStyle == "dotted"
                drawLine(StyleEngine.parseColor(model.averageColor), Offset(innerX * s, y), Offset((innerX + innerW) * s, y), strokeWidth = 1.5f * s,
                    cap = if (dotted) StrokeCap.Round else StrokeCap.Butt,
                    pathEffect = PathEffect.dashPathEffect(if (dotted) floatArrayOf(0.01f * s, 4 * s) else floatArrayOf(4 * s, 3 * s)))
            }
            if (r.dayH > 0f) {
                val xs = model.dayCentres(width, pi)
                p.days.forEachIndexed { di, d ->
                    text(d.label, TextStyle(color = labelColor, fontSize = 10.sp), xs[di], total - StackedPairModel.CARD_PAD - 3f, 0.5f)
                }
            }
        }
    }
}
