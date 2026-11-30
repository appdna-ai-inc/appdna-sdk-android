package ai.appdna.sdk.onboarding

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * #2433 — the ruler-style value picker (`input_slider` with `field_config.slider_style: "ruler"`): a large selected value
 * over a tick ruler that slides under a fixed centre marker. The arithmetic is iOS `RulerSlider` (RulerSlider.swift)
 * and the console's `src/lib/ui/ruler-slider.ts`, pinned by the fixture `dto_parsing/ruler_slider_model`.
 */
object RulerSlider {
    const val DP_PER_STEP = 12.0
    const val MAJOR_EVERY = 10
    const val HEIGHT_DP = 64
    const val TAG_TRACK = "appdna_ruler_track"
    const val TAG_VALUE = "appdna_ruler_value"

    fun isRuler(block: ContentBlock): Boolean =
        (block.field_config?.get("slider_style") as? String)?.trim()?.lowercase() == "ruler"

    fun snap(value: Double, min: Double, max: Double, step: Double): Double {
        val s = if (step > 0) step else 1.0
        // Half up, as iOS `.rounded()` for the non-negative k that can survive the clamp.
        val k = floor((value - min) / s + 0.5)
        return (min + k * s).coerceIn(min, max)
    }

    /** The value after a drag of [dx] dp that started at [start]. Dragging left increases it. */
    fun value(start: Double, dx: Double, min: Double, max: Double, step: Double): Double {
        val s = if (step > 0) step else 1.0
        return snap(start - dx / DP_PER_STEP * s, min, max, s)
    }

    fun majorTicks(value: Double, min: Double, max: Double, step: Double, halfWidth: Double): List<Double> {
        val s = if (step > 0) step else 1.0
        val first = ceil((value - halfWidth / DP_PER_STEP * s - min) / s).toInt()
        val last = floor((value + halfWidth / DP_PER_STEP * s - min) / s).toInt()
        if (first > last) return emptyList()
        return (first..last).filter { it >= 0 && it % MAJOR_EVERY == 0 }.map { min + it * s }.filter { it <= max + s / 1000 }
    }

    fun label(v: Double, step: Double): String =
        if (step > 0 && step % 1.0 != 0.0) "%.1f".format(java.util.Locale.US, v) else "${floor(v + 0.5).toInt()}"
}

@Composable
internal fun RulerSliderBody(
    value: Double,
    onValue: (Double) -> Unit,
    min: Double,
    max: Double,
    step: Double,
    unit: String,
    accent: Color,
    tickColor: Color,
    label: @Composable () -> Unit,
) {
    val current by rememberUpdatedState(value)
    var dragStart by remember { mutableStateOf<Double?>(null) }
    var dragDx by remember { mutableStateOf(0.0) }
    val density = LocalDensity.current
    val measurer: TextMeasurer = rememberTextMeasurer()
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth()) { label() }
        Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.testTag(RulerSlider.TAG_VALUE)) {
            Text(RulerSlider.label(value, step), fontSize = 44.sp, fontWeight = FontWeight.Bold, color = accent)
            if (unit.isNotBlank()) {
                Text(unit.trim(), fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = tickColor, modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
            }
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(RulerSlider.HEIGHT_DP.dp)
                .testTag(RulerSlider.TAG_TRACK)
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .semantics {
                    progressBarRangeInfo = ProgressBarRangeInfo(current.toFloat(), min.toFloat()..max.toFloat())
                    setProgress { target -> onValue(RulerSlider.snap(target.toDouble(), min, max, step)); true }
                }
                .pointerInput(min, max, step) {
                    detectHorizontalDragGestures(
                        onDragStart = { dragStart = current; dragDx = 0.0 },
                        onDragEnd = { dragStart = null },
                        onDragCancel = { dragStart = null },
                    ) { change, amount ->
                        change.consume()
                        dragDx += amount / density.density
                        val next = RulerSlider.value(dragStart ?: current, dragDx, min, max, step)
                        if (next != current) onValue(next)
                    }
                },
        ) {
            val s = if (step > 0) step else 1.0
            val pxPerStep = (RulerSlider.DP_PER_STEP * density.density).toFloat()
            val mid = size.width / 2f
            val centreK = (value - min) / s
            val span = ceil(mid / pxPerStep).toInt() + 1
            val c = centreK.roundToInt()
            for (k in (c - span)..(c + span)) {
                val v = min + k * s
                if (k < 0 || v > max + s / 1000) continue
                val x = mid + ((k - centreK) * pxPerStep).toFloat()
                val major = k % RulerSlider.MAJOR_EVERY == 0
                val half = k % (RulerSlider.MAJOR_EVERY / 2) == 0
                val h = (if (major) 30 else if (half) 22 else 14) * density.density
                drawLine(tickColor.copy(alpha = if (major) 0.9f else 0.45f), Offset(x, 0f), Offset(x, h), strokeWidth = (if (major) 2f else 1f) * density.density)
                if (major) {
                    val t = measurer.measure(RulerSlider.label(v, s), TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = tickColor))
                    drawText(t, topLeft = Offset(x - t.size.width / 2f, h + 4 * density.density))
                }
            }
            drawRoundRect(accent, topLeft = Offset(mid - 1.5f * density.density, 0f), size = Size(3f * density.density, 40f * density.density), cornerRadius = CornerRadius(1.5f * density.density))
            // Fade both ends, as iOS masks them.
            drawRect(
                Brush.horizontalGradient(0f to Color.Transparent, 0.18f to Color.Black, 0.82f to Color.Black, 1f to Color.Transparent),
                blendMode = BlendMode.DstIn,
            )
        }
    }
}
