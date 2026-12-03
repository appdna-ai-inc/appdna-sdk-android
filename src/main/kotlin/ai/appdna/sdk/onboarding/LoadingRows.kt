package ai.appdna.sdk.onboarding

import ai.appdna.sdk.core.StyleEngine
import ai.appdna.sdk.core.TextGradient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.floor

/**
 * The `animated_loading` "progress_rows" variant: each `loading_items[]` entry is a labelled row with its own
 * percentage and thin bar, and the rows fill ONE AFTER ANOTHER over their own `duration_ms` (default 1000). For the
 * block's overall progress p, row i = clamp((p × total − start_i) / duration_i, 0, 1). iOS `LoadingRows` and console
 * `src/lib/loading-rows.ts` are the same arithmetic, pinned by `dto_parsing/loading_progress_rows`.
 */
object LoadingRows {
    const val BAR_HEIGHT = 4.0
    const val LABEL_SIZE = 17.0
    const val PENDING_OPACITY = 0.5f

    fun durations(items: List<LoadingItem>): List<Double> = items.map { if (it.duration_ms > 0) it.duration_ms.toDouble() else 1000.0 }

    fun fractions(progress: Double, durations: List<Double>): List<Double> {
        val total = durations.sum()
        val p = if (progress.isFinite()) progress.coerceIn(0.0, 1.0) else 0.0
        val elapsed = p * total
        var start = 0.0
        return durations.map { d ->
            val f = ((elapsed - start) / d).coerceIn(0.0, 1.0)
            start += d
            f
        }
    }

    fun percent(f: Double): String = "${floor(f.coerceIn(0.0, 1.0) * 100 + 1e-9).toInt()}%"
}

/** The rows for an overall [progress] (0..1). */
@Composable
internal fun LoadingRowsView(block: ContentBlock, items: List<LoadingItem>, progress: Float, progressColor: Color) {
    val fc = block.field_config
    val barH = ((fc?.get("loading_bar_height") as? Number)?.toDouble() ?: LoadingRows.BAR_HEIGHT).dp
    val labelSize = ((fc?.get("loading_item_size") as? Number)?.toDouble() ?: LoadingRows.LABEL_SIZE).sp
    val percentCol = (fc?.get("percent_color") as? String)?.let { StyleEngine.parseColor(it) } ?: progressColor
    val labelCol = block.text_color?.let { StyleEngine.parseColor(it) } ?: MaterialTheme.colorScheme.onSurface
    val barGradient = TextGradient.resolve(fc?.get("loading_bar_gradient"))
    val fr = LoadingRows.fractions(progress.toDouble(), LoadingRows.durations(items))
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        items.forEachIndexed { i, item ->
            val f = fr.getOrElse(i) { 0.0 }
            val started = i == 0 || fr.getOrElse(i - 1) { 0.0 } >= 1.0
            Column(
                Modifier.fillMaxWidth().alpha(if (started) 1f else LoadingRows.PENDING_OPACITY).testTag("animated_loading.row"),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(item.label, fontSize = labelSize, fontWeight = FontWeight.Medium, color = labelCol, modifier = Modifier.weight(1f))
                    Text(LoadingRows.percent(f), fontSize = labelSize, fontWeight = FontWeight.SemiBold, color = percentCol,
                        modifier = Modifier.testTag("animated_loading.row_percent"))
                }
                Box(Modifier.fillMaxWidth().height(barH).clip(RoundedCornerShape(50)).background(Color.Gray.copy(alpha = 0.2f))) {
                    val fill = Modifier.fillMaxWidth(f.toFloat()).height(barH).clip(RoundedCornerShape(50))
                    Box(if (barGradient != null) fill.background(TextGradient.brush(barGradient)) else fill.background(progressColor))
                }
            }
        }
    }
}
