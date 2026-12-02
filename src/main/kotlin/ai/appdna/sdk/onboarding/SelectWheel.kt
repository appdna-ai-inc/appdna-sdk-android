package ai.appdna.sdk.onboarding

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * #2789 — THE TEXT-OPTION WHEEL: an `input_select` with `field_config.display_style: "wheel"` asks its single-choice
 * question on a spinning wheel of its option labels.
 *
 * Rows: `field_placeholder`, when not blank, is the first row and means "nothing chosen" (picking it clears the answer);
 * then one row per option, its label. The wheel opens on the stored answer's row, else on `default_value`'s, else on the
 * first row. `field_config.wheel_visible_rows` (3–9, an even count rounded up to odd, unset 5), `wheel_row_height`
 * (24–72, unset 32), `wheel_font_size` (12–32, unset 17), `wheel_band_color` (unset #EFEFF0), `text_color` (the labels'
 * ink). A row away from the centre fades and shrinks with its distance ([rowStyle]).
 *
 * Twin of iOS `SelectWheelLook` and the console's `selectWheelLook` (src/lib/onboarding/select-wheel.ts); shared fixture
 * `dto_parsing/select_wheel_look`.
 */
internal data class SelectWheelLook(
    val rows: List<Row>,
    val visibleRows: Int,
    val rowHeight: Double,
    val fontSize: Double,
    val band: String,
    val ink: String?,
) {
    /** [value] is the option's stored value; null for the placeholder row ("nothing chosen"). */
    data class Row(val value: String?, val label: String)

    val hasPlaceholderRow: Boolean get() = rows.isNotEmpty() && rows.first().value == null

    /** The row the wheel opens on: the stored answer's, else `default_value`'s, else the first. */
    fun startRow(stored: Any?, defaultValue: Any?): Int {
        fun find(v: Any?): Int {
            val s = when (v) {
                is Boolean -> null
                is Number -> v.toDouble().let { d -> if (d == Math.rint(d)) d.toLong().toString() else d.toString() }
                else -> str(v)
            } ?: return -1
            return rows.indexOfFirst { it.value == s }
        }
        val a = find(stored)
        if (a >= 0) return a
        val d = find(defaultValue)
        return if (d >= 0) d else 0
    }

    /** The one-line summary the shared fixture compares across the three renderers. */
    fun summary(start: Int): String {
        val fade = listOf(0.0, 0.5, 1.0, 2.0, 3.0, 4.0).joinToString(",") { d -> rowStyle(d).let { "${fmt(it.first)}/${fmt(it.second)}" } }
        val rowText = rows.joinToString("|") { if (it.value == null) "(${it.label})" else it.label }
        return "rows:$rowText;start:$start;vis:$visibleRows;h:${fmt(rowHeight)};font:${fmt(fontSize)};band:$band;ink:${ink ?: "-"};fade:$fade"
    }

    companion object {
        const val DEFAULT_BAND = "#EFEFF0"
        private val FADE = listOf(1.0 to 1.0, 0.55 to 0.9, 0.3 to 0.8, 0.12 to 0.7)

        private fun str(v: Any?): String? = (v as? String)?.takeIf { it.isNotBlank() }
        private fun fmt(n: Double): String = if (n == Math.rint(n)) n.toLong().toString() else n.toString()
        private fun num(raw: Any?, fallback: Double, lo: Double, hi: Double): Double =
            BlockLooks.number(raw)?.let { BlockLooks.clamp(it, lo, hi) } ?: fallback

        fun resolve(block: ContentBlock, options: List<InputOption>): SelectWheelLook {
            val cfg = block.field_config
            val rows = buildList {
                str(block.field_placeholder)?.let { add(Row(null, it)) }
                options.forEach { add(Row(it.value, it.label)) }
            }
            var visible = num(cfg?.get("wheel_visible_rows"), 5.0, 3.0, 9.0).roundToInt()
            if (visible % 2 == 0) visible += 1
            return SelectWheelLook(
                rows = rows,
                visibleRows = visible,
                rowHeight = num(cfg?.get("wheel_row_height"), 32.0, 24.0, 72.0),
                fontSize = num(cfg?.get("wheel_font_size"), 17.0, 12.0, 32.0),
                band = str(cfg?.get("wheel_band_color")) ?: DEFAULT_BAND,
                ink = str(cfg?.get("text_color")),
            )
        }

        /** Opacity and scale of a row [distance] rows from the centre (fractional while it spins); linear between rows. */
        fun rowStyle(distance: Double): Pair<Double, Double> {
            val d = minOf(abs(distance), (FADE.size - 1).toDouble())
            val i = minOf(d.toInt(), FADE.size - 2)
            val t = d - i
            fun r3(x: Double) = Math.round(x * 1000) / 1000.0
            return r3(FADE[i].first + (FADE[i + 1].first - FADE[i].first) * t) to
                r3(FADE[i].second + (FADE[i + 1].second - FADE[i].second) * t)
        }

        /**
         * Whether the wheel writes its first option as the answer when the question shows: a wheel with no placeholder
         * row always has an option in its band, so that is the answer, required or not. iOS `writesFirstRow`.
         */
        fun writesFirstRow(block: ContentBlock): Boolean {
            val style = (block.field_config?.get("display_style") as? String)?.trim()?.lowercase()
            return style == "wheel" && str(block.field_placeholder) == null
        }

        /**
         * A wheel pick, always a single answer: "" (the placeholder row) clears it, an option's value records that
         * option. Returns the option whose sheet the pick opens. iOS `SelectWheelLook.recordPick`.
         */
        fun recordPick(block: ContentBlock, options: List<InputOption>, value: String, inputValues: MutableMap<String, Any>): InputOption? {
            val fieldId = block.field_id ?: block.id
            val option = options.firstOrNull { it.value == value }
            if (value.isEmpty() || option == null) {
                inputValues[fieldId] = ""
                SelectedOptionStore.clear(fieldId)
                return null
            }
            inputValues[fieldId] = option.value
            SelectedOptionStore.record(fieldId, option)
            return optionSheetFor(options, value)
        }
    }
}

/**
 * The drum: the band behind the centre row, every row placed by its distance from the centre and faded / shrunk by it.
 * A vertical drag spins it row by row and lets go on the nearest row; a tap on a row picks it. iOS `SelectTextWheel`.
 */
@Composable
internal fun SelectTextWheel(
    look: SelectWheelLook,
    selectedRow: Int,
    ink: Color,
    name: String,
    onPick: (Int) -> Unit,
) {
    val rowPx = with(LocalDensity.current) { look.rowHeight.dp.toPx() }
    val half = look.visibleRows / 2
    val scope = rememberCoroutineScope()
    // The drum's position in rows (fractional while it spins); it follows the picked row whenever that changes.
    val position = remember { Animatable(selectedRow.toFloat()) }
    LaunchedEffect(selectedRow) { position.animateTo(selectedRow.toFloat(), tween(200)) }
    val last = (look.rows.size - 1).coerceAtLeast(0)
    // One source for every row's tap (rows enter and leave the drum as it spins, so none is remembered per row).
    val tapSource = remember { MutableInteractionSource() }
    fun pick(row: Int) {
        val r = row.coerceIn(0, last)
        scope.launch { position.animateTo(r.toFloat(), tween(200)) }
        onPick(r)
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height((look.rowHeight * look.visibleRows).dp)
            .clipToBounds()
            .testTag("select_wheel")
            .semantics {
                contentDescription = name
                stateDescription = look.rows.getOrNull(selectedRow)?.label ?: ""
            }
            .draggable(
                orientation = Orientation.Vertical,
                state = rememberDraggableState { delta ->
                    scope.launch { position.snapTo((position.value - delta / rowPx).coerceIn(-0.4f, last + 0.4f)) }
                },
                onDragStopped = { velocity ->
                    pick((position.value - velocity / rowPx * 0.15f).roundToInt())
                },
            ),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(look.rowHeight.dp)
                .offset(y = (look.rowHeight * half).dp)
                .background(ai.appdna.sdk.core.StyleEngine.parseColor(look.band), RoundedCornerShape(8.dp)),
        )
        val pos = position.value
        look.rows.forEachIndexed { i, row ->
            val d = i - pos
            if (abs(d) <= half + 1) {
                val (opacity, scale) = SelectWheelLook.rowStyle(d.toDouble())
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(look.rowHeight.dp)
                        .offset(y = (look.rowHeight * (half + d).toDouble()).dp)
                        .clickable(interactionSource = tapSource, indication = null) { pick(i) }
                        .testTag("select_wheel_row_$i"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        row.label,
                        fontSize = look.fontSize.sp,
                        color = ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.graphicsLayer {
                            alpha = opacity.toFloat()
                            scaleX = scale.toFloat()
                            scaleY = scale.toFloat()
                        },
                    )
                }
            }
        }
    }
}
