@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package ai.appdna.sdk.onboarding

// Wheel-picker measurement mode (Android leg).
//
// Opt-in measurement branch for the `wheel_picker` content block. Enabled only
// when `block.field_config["measurement_type"]` is present AND the `units[]`
// resolve to a usable set (runtime guards below); otherwise the legacy drum in
// `WheelPickerBlock` renders UNCHANGED.
//
// EVERYTHING here lives under the generic `field_config` passthrough map — no
// new top-level `ContentBlock` field (Android is at the 245/245 ctor-arg budget).
//
// The measurement wrapper OWNS persistence for ALL four styles (ruler / gauge /
// dial / wheel): it holds an unrounded BASE value (`units[0]`), and on every
// interaction snaps+clamps the base and writes the self-consistent sibling keys.
// The `wheel`/`dial` styles therefore use a RENDER-ONLY drum that never
// self-persists (unlike the legacy drum in `WheelPickerBlock`).
//
// Parity contract is byte-identical to iOS
// (Onboarding/MeasurementWheelBlockView.swift + MeasurementPersistenceTests.swift).

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ai.appdna.sdk.core.StyleEngine
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

// MARK: - Pure model (unit-tested — see MeasurementWheelPersistenceTest.kt)

/**
 * A single measurement unit resolved from `field_config.units[]`.
 * `units[0]` is the canonical BASE unit (`factor==1`, `offset==0` by convention).
 */
data class MeasurementUnit(
    val id: String,
    val label: String,
    val min: Double,
    val max: Double,
    val step: Double,
    val decimals: Int,
    val factor: Double,
    val offset: Double,
    /** `units[].parts`: the unit drawn as two columns (feet + inches); null = one column. [measurementCompound]. */
    val compound: MeasurementCompound? = null,
)

/**
 * Pinned half-away-from-zero rounding: `sign(x) * floor(abs(x) + 0.5)`.
 * The ONE algorithm shared across iOS/Android/JS — it deliberately does NOT use
 * Kotlin's `Math.round`/`roundToLong` (which is half-up, differs on negatives) so
 * negatives match Swift/JS. `sign(0) == 0`.
 */
fun measurementRoundHalfAway(x: Double): Double = when {
    x > 0 -> floor(x + 0.5)
    x < 0 -> -floor(-x + 0.5)
    else -> 0.0
}

/**
 * Snap a value to `unit.step`/`unit.decimals`, THEN clamp to `[unit.min, unit.max]`.
 * Clamp is the FINAL op and uses `min(max(d,lo),hi)` (never Kotlin `coerceIn`, which
 * throws on `lo > hi`) so non-step-aligned custom ranges still land on the boundary.
 */
fun measurementSnap(value: Double, unit: MeasurementUnit): Double {
    val step = if (unit.step > 0) unit.step else 1.0
    // step-snap in integer domain (half away from zero)
    val q = value / step
    val n = measurementRoundHalfAway(q)
    val s = n * step
    // decimal-normalize in integer domain
    val decimals = if (unit.decimals > 0) unit.decimals else 0
    var p = 1.0
    repeat(decimals) { p *= 10.0 }
    val d = measurementRoundHalfAway(s * p) / p
    // clamp LAST — non-throwing form (safe even if lo > hi upstream)
    return minOf(maxOf(d, unit.min), unit.max)
}

/** Convert a value expressed in `unit` to the canonical base: `(value - offset) / factor`. */
fun measurementToBase(value: Double, unit: MeasurementUnit): Double {
    val f = if (unit.factor != 0.0) unit.factor else 1.0
    return (value - unit.offset) / f
}

/** Convert a base value into `unit`: `base * factor + offset`. */
fun measurementFromBase(base: Double, unit: MeasurementUnit): Double = base * unit.factor + unit.offset

/**
 * Persist as a whole integer (`Long`, mirroring the legacy drum's
 * `if (v == v.toLong().toDouble()) v.toLong() else v` at ContentBlockRenderer.kt:5674)
 * when whole, `Double` otherwise. Keeps `answer_equals` numeric routing consistent.
 */
fun measurementScalar(v: Double): Any = if (v == v.toLong().toDouble()) v.toLong() else v

/**
 * The canonical persist + delegate-payload derivation. Given an (unrounded) base and
 * the current display unit, produces:
 *   - the `inputValues` patch: `{ fieldId: snapped+clamped BASE, _unit: base id,
 *     _display_unit: display id, _display_value: snapped display }`
 *   - the `onElementInteraction` payload: `{ value: base, display_value, unit: display id }`
 * The persisted scalar is UNIT-STABLE — flipping the toggle holds the base constant so
 * the scalar does not change; only the display keys / payload change.
 */
data class MeasurementSnapshot(
    val inputValues: Map<String, Any>,
    val payload: Map<String, Any>,
    val snappedBase: Double,
    val display: Double,
)

fun measurementSnapshot(
    fieldId: String,
    base: Double,
    baseUnit: MeasurementUnit,
    displayUnit: MeasurementUnit,
): MeasurementSnapshot {
    val snappedBase = measurementSnap(base, baseUnit)
    val display = measurementSnap(measurementFromBase(base, displayUnit), displayUnit)
    val baseScalar = measurementScalar(snappedBase)
    val displayScalar = measurementScalar(display)

    val iv = linkedMapOf<String, Any>(
        fieldId to baseScalar,                          // BASE scalar (units[0])
        "${fieldId}_unit" to baseUnit.id,               // annotates the BASE scalar
        "${fieldId}_display_unit" to displayUnit.id,    // user's chosen unit
        "${fieldId}_display_value" to displayScalar,    // value in the display unit
    )
    val payload = linkedMapOf<String, Any>(
        "value" to baseScalar,
        "display_value" to displayScalar,
        "unit" to displayUnit.id,
    )
    return MeasurementSnapshot(iv, payload, snappedBase, display)
}

/** Resolved measurement configuration parsed from `field_config`. */
data class MeasurementConfig(
    val type: String,
    val units: List<MeasurementUnit>,
    val initialUnitIndex: Int,
    val style: String, // ruler | gauge | dial | wheel
    val defaultBase: Double,
    val tickColorHex: String?,
    val trackColorHex: String?,
    val needleColorHex: String?,
    val toggleActiveColorHex: String?,
    val majorTickInterval: Int,
    val valueFontSize: Double,
    val unitFontSize: Double,
    /**
     * The ruler's numbers under its major ticks: drawn unless `field_config.ruler_labels`
     * is `false` (absent = today's look). [measurementRulerLabels], fixture `dto_parsing/measurement_ruler_labels`.
     */
    val rulerLabels: Boolean = true,
    /** flows10 — `field_config.unit_toggle_style: "pill"`: a small hugging pill; anything else = today's segmented bar. */
    val unitTogglePill: Boolean = false,
    /**
     * `field_config.ruler_fill_color`: the ruler band shaded from its leading edge to the needle; null = no shade
     * (today's look). [measurementRulerFill], fixture `dto_parsing/measurement_ruler_labels`.
     */
    val rulerFill: String? = null,
    /**
     * tick width / lengths / pitch, the major interval and the unit label's weight; unset = today's look.
     * [measurementRulerTicks], fixture `dto_parsing/measurement_ruler_ticks`.
     */
    val rulerTicks: MeasurementRulerTicks = measurementRulerTicks(null),
    /**
     * the centre needle's width / length; null = today's 2 x 46. [measurementRulerNeedle], fixture
     * `dto_parsing/measurement_ruler_needle`.
     */
    val rulerNeedle: MeasurementRulerNeedle = measurementRulerNeedle(null),
    /**
     * `field_config.major_tick_color`: the major ticks' own colour; null = `tick_color` (today's look).
     * [measurementRulerMajorTickColor], fixture `dto_parsing/measurement_ruler_major_tick_color`.
     */
    val rulerMajorTickColor: String? = null,
    /**
     * `field_config.show_value`: false hides the value echoed above the picker, and the drum rows carry the unit
     * label instead. [measurementShowValue], fixture `dto_parsing/measurement_compound`.
     */
    val showValue: Boolean = true,
    /**
     * `field_config.unit_source`: the unit follows another answer on the step (and the wheel draws no toggle of its
     * own). [measurementUnitSource], fixture `dto_parsing/measurement_compound`.
     */
    val unitSource: MeasurementUnitSource? = null,
)

/** a measurement ruler's centre needle. Console / iOS `measurementRulerNeedle`. */
data class MeasurementRulerNeedle(
    /** Width (dp), 0.5-12; null = 2. */
    val width: Double?,
    /** Length (dp), 1-200; null = 46. The ruler grows to hold it (never shorter than its 84dp). */
    val height: Double?,
)

/**
 * `needle_width` / `needle_height`: a positive number (or a numeric string) wins, clamped to 0.5-12 / 1-200; else
 * null (today's needle). Console / iOS `measurementRulerNeedle`, fixture `dto_parsing/measurement_ruler_needle`.
 */
fun measurementRulerNeedle(cfg: Map<String, Any?>?): MeasurementRulerNeedle {
    fun pos(k: String): Double? = measurementNum(cfg?.get(k))?.takeIf { it.isFinite() && it > 0 }
    return MeasurementRulerNeedle(
        width = pos("needle_width")?.coerceIn(0.5, 12.0),
        height = pos("needle_height")?.coerceIn(1.0, 200.0),
    )
}

/** a measurement ruler's tick geometry and its unit label's weight. Console / iOS `measurementRulerTicks`. */
data class MeasurementRulerTicks(
    val width: Double,
    val height: Double,
    val majorHeight: Double,
    val interval: Int,
    /** Centre-to-centre pitch; null = this platform's own 16dp column (today's look). */
    val spacing: Double?,
    val unitWeight: Int,
)

/**
 * `tick_width`, `tick_height`, `major_tick_height`, `tick_spacing`, `major_tick_interval`: a positive number (or a
 * numeric string) wins, else 2 / 18 / 32 / null / 5; the interval is floored and must be >= 1. `unit_font_weight`: 100-900,
 * rounded to a hundred, else 500. Console / iOS `measurementRulerTicks`, fixture `dto_parsing/measurement_ruler_ticks`.
 */
fun measurementRulerTicks(cfg: Map<String, Any?>?): MeasurementRulerTicks {
    fun pos(k: String): Double? = measurementNum(cfg?.get(k))?.takeIf { it.isFinite() && it > 0 }
    val iv = pos("major_tick_interval")?.let { kotlin.math.floor(it).toInt() } ?: 0
    val w = pos("unit_font_weight")
    return MeasurementRulerTicks(
        width = pos("tick_width") ?: 2.0,
        height = pos("tick_height") ?: 18.0,
        majorHeight = pos("major_tick_height") ?: 32.0,
        interval = if (iv >= 1) iv else 5,
        spacing = pos("tick_spacing"),
        unitWeight = w?.takeIf { it in 100.0..900.0 }?.let { Math.round(it / 100.0).toInt() * 100 } ?: 500,
    )
}

/** `field_config.ruler_labels`: only a real `false` hides the ruler's numbers (absent = drawn, today's look). */
fun measurementRulerLabels(cfg: Map<String, Any?>?): Boolean = cfg?.get("ruler_labels") != false

/** `field_config.unit_toggle_style`: only `"pill"` draws the hugging pill; anything else is the segmented bar. */
fun measurementUnitTogglePill(cfg: Map<String, Any?>?): Boolean = cfg?.get("unit_toggle_style") == "pill"

/**
 * `field_config.ruler_fill_color`: a non-blank string (trimmed) is the shade's colour; absent, blank or not a
 * string = no shade. Console / iOS `measurementRulerFill`.
 */
fun measurementRulerFill(cfg: Map<String, Any?>?): String? =
    (cfg?.get("ruler_fill_color") as? String)?.trim()?.takeIf { it.isNotEmpty() }

/**
 * `field_config.major_tick_color`: a non-blank string (trimmed) colours the major ticks (every `major_tick_interval`);
 * absent, blank or not a string = null, and they keep `tick_color`. Console / iOS `measurementRulerMajorTickColor`.
 */
fun measurementRulerMajorTickColor(cfg: Map<String, Any?>?): String? =
    (cfg?.get("major_tick_color") as? String)?.trim()?.takeIf { it.isNotEmpty() }

private val measurementValidStyles = setOf("ruler", "gauge", "dial", "wheel", "linear")

// MARK: - Linear style — a vertical slider, bottom = min, top = max (pinned by `resolve_measurement_linear`)

/** The snapped value at `fraction` of the slider's height (0 = bottom = `min`, 1 = top = `max`), clamped last. */
fun measurementLinearValue(fraction: Double, unit: MeasurementUnit): Double {
    val f = if (fraction.isFinite()) fraction.coerceIn(0.0, 1.0) else 0.0
    return measurementSnap(unit.min + f * (unit.max - unit.min), unit)
}

/** Where `value` sits on the slider, 0 (bottom, `min`) to 1 (top, `max`); 0 for a range with no width. */
fun measurementLinearFraction(value: Double, unit: MeasurementUnit): Double {
    val range = unit.max - unit.min
    if (!(range > 0)) return 0.0
    return ((value - unit.min) / range).coerceIn(0.0, 1.0)
}

/** The `linear` style's sizes (dp). */
data class MeasurementLinearSizes(val height: Double, val trackWidth: Double, val thumbSize: Double)

/**
 * From `field_config`: `linear_height` (240, 120..480), `track_width` (8, 2..40), `thumb_size` (28, 12..64).
 * A number written as a string is read; zero, negative or not a number is unset.
 */
fun measurementLinearSizes(cfg: Map<String, Any?>): MeasurementLinearSizes {
    fun n(k: String, d: Double, lo: Double, hi: Double): Double {
        val x = when (val v = cfg[k]) {
            is Number -> v.toDouble()
            is String -> v.trim().toDoubleOrNull()
            else -> null
        }
        return if (x == null || !x.isFinite() || x <= 0) d else x.coerceIn(lo, hi)
    }
    return MeasurementLinearSizes(n("linear_height", 240.0, 120.0, 480.0), n("track_width", 8.0, 2.0, 40.0), n("thumb_size", 28.0, 12.0, 64.0))
}

/**
 * Coerce a JSON-decoded value (Number/String) to Double. `field_config` numerics MAY
 * arrive as strings when not passed through `normalize-step-numerics` (e.g. nested in a
 * stack), so tolerate String too — defensively, per the spec.
 */
private fun measurementNum(v: Any?): Double? = when (v) {
    is Double -> v
    is Float -> v.toDouble()
    is Int -> v.toDouble()
    is Long -> v.toDouble()
    is Number -> v.toDouble()
    is String -> v.toDoubleOrNull()
    else -> null
}

/**
 * Parse + validate the measurement config. Returns `null` (→ legacy drum fallback) when
 * `measurement_type` is unset, `units` is empty/unresolvable, or ANY unit is degenerate
 * (`factor==0`, `step<=0`, `min>=max`). A `unit_default` that matches no unit is NOT a
 * fallback trigger — it resolves to `units[0]` and stays in measurement mode.
 */
fun parseMeasurementConfig(block: ContentBlock): MeasurementConfig? {
    val cfg = block.field_config ?: return null
    val type = (cfg["measurement_type"] as? String)?.takeIf { it.isNotEmpty() } ?: return null
    val rawUnits = (cfg["units"] as? List<*>)?.takeIf { it.isNotEmpty() } ?: return null

    val units = ArrayList<MeasurementUnit>(rawUnits.size)
    for (el in rawUnits) {
        val d = el as? Map<*, *> ?: return null                            // unresolvable → fallback
        val id = (d["id"] as? String)?.takeIf { it.isNotEmpty() } ?: return null
        val mn = measurementNum(d["min"]) ?: return null
        val mx = measurementNum(d["max"]) ?: return null
        val st = measurementNum(d["step"]) ?: return null
        val fc = measurementNum(d["factor"]) ?: return null                // missing numeric → fallback
        // Runtime guards → unit unusable → fall back to the legacy drum.
        if (fc == 0.0 || st <= 0.0 || mn >= mx) return null
        val label = (d["label"] as? String) ?: id
        val decimals = (measurementNum(d["decimals"]) ?: 0.0).toInt()
        val offset = measurementNum(d["offset"]) ?: 0.0
        units.add(
            MeasurementUnit(
                id = id, label = label, min = mn, max = mx, step = st,
                decimals = maxOf(0, decimals), factor = fc, offset = offset,
                compound = measurementCompound(d["parts"], st, maxOf(0, decimals)),
            ),
        )
    }
    if (units.isEmpty()) return null

    // find-or-default (never Kotlin `first { }`, which throws)
    val unitDefault = cfg["unit_default"] as? String
    val initialIndex = if (unitDefault == null) 0
    else units.indexOfFirst { it.id == unitDefault }.let { if (it < 0) 0 else it }

    val rawStyle = (cfg["measurement_style"] as? String) ?: "ruler"
    val style = if (rawStyle in measurementValidStyles) rawStyle else "ruler"

    val base = units[0]
    val defaultBase = measurementNum(cfg["measurement_default"]) ?: ((base.min + base.max) / 2.0)

    val ticks = measurementRulerTicks(cfg)
    val vfsRaw = measurementNum(cfg["value_font_size"]) ?: 34.0
    val vfs = if (vfsRaw > 0) vfsRaw else 34.0
    val ufsRaw = measurementNum(cfg["unit_font_size"]) ?: 15.0
    val ufs = if (ufsRaw > 0) ufsRaw else 15.0

    return MeasurementConfig(
        type = type,
        units = units,
        initialUnitIndex = initialIndex,
        style = style,
        defaultBase = defaultBase,
        tickColorHex = cfg["tick_color"] as? String,
        trackColorHex = cfg["track_color"] as? String,
        needleColorHex = cfg["needle_color"] as? String,
        toggleActiveColorHex = cfg["toggle_active_color"] as? String,
        majorTickInterval = ticks.interval,
        valueFontSize = vfs,
        unitFontSize = ufs,
        rulerLabels = measurementRulerLabels(cfg),
        unitTogglePill = measurementUnitTogglePill(cfg),
        rulerFill = measurementRulerFill(cfg),
        rulerTicks = ticks,
        rulerNeedle = measurementRulerNeedle(cfg),
        rulerMajorTickColor = measurementRulerMajorTickColor(cfg),
        showValue = measurementShowValue(cfg),
        unitSource = measurementUnitSource(cfg),
    )
}

// MARK: - Palette — every colour the measurement picker draws, one key each

/**
 * The colour of every part of a measurement picker, resolved from `field_config`.
 *
 * Before, the drum styles (`wheel`, `dial`) drew their band, the value on the band and the rows around it
 * from keys named for the ruler (`track_color`, `needle_color`) and tinted every row with the accent, the
 * unit label, the field label and the inactive toggle in the theme's onSurface, and the active toggle's
 * label in white, so an author could not set those at all. Each part now has its own key; an unset key
 * falls back to the pinned default iOS and the console preview draw. Shared through the
 * `resolve_measurement_palette` fixture.
 */
data class MeasurementPalette(
    val value: String,
    val unit: String,
    val label: String,
    val toggleActive: String,
    val toggleActiveText: String,
    val toggleText: String,
    val tick: String,
    val track: String,
    /** `null` = the track colour at 60% opacity. */
    val band: String?,
    val bandText: String,
    val rowText: String,
    /** The `linear` style's thumb. */
    val thumb: String,
) {
    /** The fixture's view: role name → hex (`band` null when derived). */
    fun roles(): Map<String, Any?> = linkedMapOf(
        "value" to value, "unit" to unit, "label" to label,
        "toggle_active" to toggleActive, "toggle_active_text" to toggleActiveText, "toggle_text" to toggleText,
        "tick" to tick, "track" to track, "band" to band, "band_text" to bandText, "row_text" to rowText,
        "thumb" to thumb,
    )
}

/** One rule for every platform: an authored, non-blank string wins; otherwise the pinned default. */
fun measurementPalette(cfg: Map<String, Any?>, highlight: String?, dark: Boolean): MeasurementPalette {
    val c = MeasurementPaletteSource(cfg, highlight)
    // Every default is written as the fallback of the key that overrides it, so each colour on screen is authorable.
    val value = c.key("needle_color") ?: c.highlight ?: "#6366F1"
    val tick = c.key("tick_color") ?: (if (dark) "#475569" else "#CBD5E1")
    return MeasurementPalette(
        value = value,
        unit = c.key("unit_color") ?: (if (dark) "#94A3B8" else "#64748B"),
        label = c.key("label_color") ?: (if (dark) "#94A3B8" else "#64748B"),
        toggleActive = c.key("toggle_active_color") ?: c.highlight ?: "#6366F1",
        toggleActiveText = c.key("toggle_active_text_color") ?: "#FFFFFF",
        toggleText = c.key("toggle_text_color") ?: (if (dark) "#94A3B8" else "#64748B"),
        tick = tick,
        track = c.key("track_color") ?: (if (dark) "#334155" else "#E2E8F0"),
        band = c.key("band_color"),
        bandText = c.key("band_text_color") ?: value,
        rowText = c.key("row_text_color") ?: tick,
        thumb = c.key("thumb_color") ?: value,
    )
}

/** The authored strings the palette reads: a key's value, or the block's `highlight_color`, trimmed; blank = unset. */
private class MeasurementPaletteSource(private val cfg: Map<String, Any?>, highlight: String?) {
    val highlight: String? = highlight?.trim()?.takeIf { it.isNotEmpty() }
    fun key(k: String): String? = (cfg[k] as? String)?.trim()?.takeIf { it.isNotEmpty() }
}

/** A drum row's opacity by its distance from the band — iOS `drumVisual`'s rule. */
internal fun measurementDrumRowAlpha(offset: Int): Float =
    if (offset == 0) 1f else (1f - 0.30f * abs(offset)).coerceAtLeast(0.18f)

// MARK: - Render helpers (pure)

/** Discrete values in the given unit, from min to max by step. */
private fun generateMeasurementValues(u: MeasurementUnit): List<Double> {
    val vals = ArrayList<Double>()
    val step = if (u.step > 0) u.step else 1.0
    var c = u.min
    var guard = 0
    while (c <= u.max + step * 1e-6 && guard < 100_000) {
        vals.add(minOf(c, u.max))
        c += step
        guard++
    }
    return if (vals.isEmpty()) listOf(u.min) else vals
}

private fun nearestMeasurementIndex(value: Double, vals: List<Double>): Int {
    if (vals.isEmpty()) return 0
    var best = 0
    var bestDist = Double.MAX_VALUE
    vals.forEachIndexed { i, v ->
        val d = abs(v - value)
        if (d < bestDist) { bestDist = d; best = i }
    }
    return best
}

private fun formatMeasurement(v: Double, unit: MeasurementUnit): String =
    if (unit.decimals <= 0) measurementRoundHalfAway(v).toLong().toString()
    else "%.${unit.decimals}f".format(java.util.Locale.US, v)

// MARK: - Measurement view (wrapper OWNS persistence for all 4 styles)

@Composable
internal fun MeasurementWheelBlock(
    block: ContentBlock,
    config: MeasurementConfig,
    inputValues: MutableMap<String, Any>,
    // Fired ("value_changed", base value) on a real user commit (pick / unit switch),
    // NEVER on the pristine onAppear seed and never per-tick. Default no-op for the test path.
    onInteract: (String, String, String?) -> Unit = { _, _, _ -> },
) {
    val isDark = isSystemInDarkTheme()
    val fieldId = block.field_id ?: block.id
    val baseUnit = config.units[0]

    // Unrounded BASE value (`units[0]`) — the single source of truth. Display in any
    // unit is derived; the persisted scalar is snapped+clamped from this.
    var holdBase by remember { mutableStateOf(0.0) }
    var unitIndex by remember { mutableStateOf(0) }
    // Required-field gate parity: for a required field we do NOT persist the seeded
    // default until the user actually interacts (matches the legacy drum).
    var hasUserInteracted by remember { mutableStateOf(false) }

    fun unitAt(i: Int): MeasurementUnit =
        if (i in config.units.indices) config.units[i] else config.units[0]

    val currentUnit = unitAt(unitIndex)
    // Snapped display value in the current unit (base held constant + re-clamped).
    val currentDisplay = measurementSnap(measurementFromBase(holdBase, currentUnit), currentUnit)
    // Read at commit time (the drag has moved `holdBase` since this composition).
    fun currentDisplayOf(): Double = unitAt(unitIndex).let { u -> measurementSnap(measurementFromBase(holdBase, u), u) }

    // Colors — one key per drawn part, through the shared palette rule.
    val palette = measurementPalette(block.field_config ?: emptyMap(), block.highlight_color, isDark)
    val tickColor = StyleEngine.parseColor(palette.tick)
    val trackColor = StyleEngine.parseColor(palette.track)
    val accentColor = StyleEngine.parseColor(palette.value)
    val toggleColor = StyleEngine.parseColor(palette.toggleActive)
    val drumColors = MeasurementDrumColors(
        band = palette.band?.let { StyleEngine.parseColor(it) } ?: trackColor.copy(alpha = 0.6f),
        bandText = StyleEngine.parseColor(palette.bandText),
        rowText = StyleEngine.parseColor(palette.rowText),
    )

    // Persist + return the snapshot so callers can fire the delegate. The
    // `onElementInteraction` payload = { value, display_value, unit }; `value` (base scalar) is the
    // `value_changed` payload. The onAppear seed calls this WITHOUT firing onInteract (render-time seed).
    fun writeSnapshot(): MeasurementSnapshot {
        val snap = measurementSnapshot(fieldId, holdBase, baseUnit, unitAt(unitIndex))
        for ((k, v) in snap.inputValues) inputValues[k] = v
        return snap
    }

    // A pick from ANY style: convert the chosen display value → base, hold it, mark
    // interaction, and perform the single wrapper-owned persist + delegate fire (commit-level).
    fun pick(displayValue: Double) {
        hasUserInteracted = true
        holdBase = measurementToBase(displayValue, unitAt(unitIndex))
        val snap = writeSnapshot()
        onInteract(block.id, "value_changed", snap.payload["value"]?.toString())
    }

    fun selectUnit(idx: Int) {
        if (idx == unitIndex || idx !in config.units.indices) return
        hasUserInteracted = true
        unitIndex = idx
        // Base held constant; display recomputes + re-clamps inside the snapshot.
        val snap = writeSnapshot()
        onInteract(block.id, "value_changed", snap.payload["value"]?.toString())
    }

    // `unit_source`: the unit the step's switch selects right now (null = no source, or it names no unit). Read from
    // the step's observable answer map, so flipping the switch recomposes every wheel that follows it.
    val sourcedIndex = config.unitSource?.let { measurementSourcedUnitIndex(it, inputValues[it.fieldId], config.units) }
    var didInit by remember { mutableStateOf(false) }

    // The source moved: show the unit it selects with the base held, so the stored base does not change. The switch's
    // own answer is the user's commit, so no second value_changed fires; a required wheel the user has not touched
    // still persists nothing (the required-field gate).
    fun followSource(idx: Int?) {
        if (idx == null || idx == unitIndex || idx !in config.units.indices) return
        unitIndex = idx
        if (hasUserInteracted || block.field_required != true) writeSnapshot()
    }

    LaunchedEffect(sourcedIndex, didInit) { if (didInit) followSource(sourcedIndex) }

    LaunchedEffect(Unit) {
        unitIndex = config.initialUnitIndex
        // Restore a previously-persisted base scalar on re-entry.
        val saved = measurementNum(inputValues[fieldId])
        if (saved != null) {
            holdBase = saved
            hasUserInteracted = true
            val du = inputValues["${fieldId}_display_unit"] as? String
            if (du != null) {
                val idx = config.units.indexOfFirst { it.id == du }
                if (idx >= 0) unitIndex = idx
            }
        } else {
            holdBase = config.defaultBase
            // Required-field gate: seed at render ONLY for non-required fields (parity
            // with the legacy wheel). Required fields persist after first interaction.
            if (block.field_required != true) writeSnapshot()
        }
        didInit = true
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        (block.field_label ?: block.rating_label ?: block.text)?.takeIf { it.isNotEmpty() }?.let { label ->
            Text(
                text = label,
                fontSize = 15.sp,
                color = StyleEngine.parseColor(palette.label),
            )
        }

        // Big centered value + unit — the numeric scale is LTR-locked; only the toggle
        // row follows layout direction. The `linear` style puts it to the right of its slider.
        val valueDisplay: @Composable () -> Unit = {
            val compound = currentUnit.compound
            if (compound != null) Row(verticalAlignment = Alignment.Bottom) {
                // A compound unit reads as one value: "5 ft 11 in".
                Text(
                    text = measurementCompoundText(currentDisplay, compound),
                    fontSize = config.valueFontSize.sp,
                    fontWeight = FontWeight.Bold,
                    color = accentColor,
                    modifier = Modifier.testTag("measurement.value"),
                )
            } else Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = formatMeasurement(currentDisplay, currentUnit),
                    fontSize = config.valueFontSize.sp,
                    fontWeight = FontWeight.Bold,
                    color = accentColor, // value text = needle color
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = currentUnit.label,
                    fontSize = config.unitFontSize.sp,
                    fontWeight = FontWeight(config.rulerTicks.unitWeight),
                    color = StyleEngine.parseColor(palette.unit),
                    modifier = Modifier.testTag("measurement.unit"),
                )
            }
        }
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            if (config.style == "linear") {
                // The slider on the left, the value and its unit on the right.
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    MeasurementLinear(
                        currentDisplay, currentUnit, measurementLinearSizes(block.field_config ?: emptyMap()),
                        MeasurementLinearColors(trackColor, accentColor, tickColor, StyleEngine.parseColor(palette.thumb)),
                        onMove = { v ->
                            hasUserInteracted = true
                            holdBase = measurementToBase(v, unitAt(unitIndex))
                            writeSnapshot()
                        },
                        onCommit = { pick(currentDisplayOf()) },
                    )
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { valueDisplay() }
                }
            } else if (config.showValue) {
                valueDisplay()
            }
        }

        // Unit toggle — only when there's more than one unit. `unit_toggle_style: "pill"` draws a small pill that hugs
        // its labels, the active one a filled capsule inside it (the console's look); otherwise
        // today's segmented bar.
        // A wheel whose unit follows another answer (`unit_source`) draws no toggle of its own.
        val drawToggle = config.units.size > 1 && config.unitSource == null
        if (drawToggle && config.unitTogglePill) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(trackColor)
                    .padding(2.dp)
                    .testTag("measurement.unit_toggle"),
            ) {
                config.units.forEachIndexed { i, u ->
                    val selected = i == unitIndex
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (selected) toggleColor else Color.Transparent)
                            .clickable { selectUnit(i) }
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = u.label,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = StyleEngine.parseColor(if (selected) palette.toggleActiveText else palette.toggleText),
                        )
                    }
                }
            }
        } else if (drawToggle) {
            Row(
                modifier = Modifier
                    .widthIn(max = 220.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(trackColor)
                    .testTag("measurement.unit_toggle"),
            ) {
                config.units.forEachIndexed { i, u ->
                    val selected = i == unitIndex
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { selectUnit(i) }
                            .background(if (selected) toggleColor else Color.Transparent)
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = u.label,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = StyleEngine.parseColor(if (selected) palette.toggleActiveText else palette.toggleText),
                        )
                    }
                }
            }
        }

        // Style visual. `key(unitIndex)` resets the scroll state so the drum/ruler
        // re-centres on the equivalent value after a unit toggle.
        if (config.style != "linear") key(unitIndex) {
            val vals = generateMeasurementValues(currentUnit)
            when (config.style) {
                "gauge" -> MeasurementGauge(currentDisplay, currentUnit, trackColor, accentColor) { pick(it) }
                "dial", "wheel" -> {
                    val perspective = config.style == "dial"
                    val compound = currentUnit.compound
                    if (compound != null) {
                        // A compound unit: a major and a minor column side by side, each with its own chip. A pick in
                        // either column keeps the other's part and lands on the composed value, clamped to the range.
                        val (major, minor) = measurementCompoundSplit(currentDisplay, compound)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Box(Modifier.weight(1f).testTag("measurement.compound.major")) {
                                MeasurementDrumColumn(measurementCompoundMajors(currentUnit, compound), major, compound.majorLabel, drumColors, perspective) { m ->
                                    pick(measurementCompoundCompose(m, measurementCompoundSplit(currentDisplayOf(), compound).second, compound, unitAt(unitIndex)))
                                }
                            }
                            Box(Modifier.weight(1f).testTag("measurement.compound.minor")) {
                                MeasurementDrumColumn(measurementCompoundMinors(compound), minor, compound.minorLabel, drumColors, perspective) { n ->
                                    pick(measurementCompoundCompose(measurementCompoundSplit(currentDisplayOf(), compound).first, n, compound, unitAt(unitIndex)))
                                }
                            }
                        }
                    } else {
                        MeasurementDrum(vals, currentDisplay, currentUnit, drumColors, perspective, if (config.showValue) null else currentUnit.label) { pick(it) }
                    }
                }
                else -> MeasurementRuler(vals, currentDisplay, currentUnit, tickColor, accentColor, config.majorTickInterval, config.rulerLabels,
                    config.rulerFill?.let { StyleEngine.parseColor(it) }, config.rulerTicks, config.rulerNeedle,
                    config.rulerMajorTickColor?.let { StyleEngine.parseColor(it) }) { pick(it) }
            }
        }
    }
}

// MARK: - Ruler (fixed window of ticks CENTERED on the current value, LTR-locked)

// A scrollable list can't be relied on to scroll-to-current in a static snapshot
// (Robolectric) or reliably on device, so — mirroring iOS `rulerVisual` — we render
// a FIXED WINDOW of ticks centered on the current value with a fixed center caret over
// the middle tick. The current-value tick (off==0) sits directly under the caret.
private const val MEASUREMENT_RULER_RADIUS = 10 // ~21 ticks
/** The line the ruler's 10sp numbers are set in. */
private val RULER_LABEL_LINE = 12.sp

@Composable
private fun MeasurementRuler(
    values: List<Double>,
    currentDisplay: Double,
    unit: MeasurementUnit,
    tickColor: Color,
    accentColor: Color,
    majorInterval: Int,
    showLabels: Boolean,
    fill: Color?,
    look: MeasurementRulerTicks = measurementRulerTicks(null),
    needle: MeasurementRulerNeedle = measurementRulerNeedle(null),
    /** The major ticks' own colour (`major_tick_color`); null = [tickColor]. */
    majorTickColor: Color? = null,
    onPick: (Double) -> Unit,
) {
    val sel = nearestMeasurementIndex(currentDisplay, values)
    val selState = rememberUpdatedState(sel)
    // `tick_spacing` is each column's width (the pitch); unset keeps today's 16dp. A narrower pitch draws more
    // ticks either side so the window still spans ~a phone's width.
    val tickWidth = look.spacing?.dp ?: 16.dp
    val radius = look.spacing?.let { maxOf(MEASUREMENT_RULER_RADIUS, kotlin.math.ceil(220.0 / it).toInt()) } ?: MEASUREMENT_RULER_RADIUS
    val major = maxOf(1, majorInterval)
    // The numbers' row over the ticks: 14dp, or the 12sp line the 10sp numbers are set in plus 2 when the user's font
    // scale makes that taller. The label is set in that line (not the theme's: under OnboardingActivity's MaterialTheme
    // an unstyled Text takes a 24sp line, the column overflowed the band and the band cut the top off a tall major).
    val labelRow = maxOf(14.0, with(LocalDensity.current) { RULER_LABEL_LINE.toDp().value } + 2.0)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            // The band is as tall as its tallest part, as the console draws it (`MRuler`): the ticks (and the
            // numbers over the majors) or the needle, at least 56. It was a fixed 84 with the tape CENTRED in it, so the
            // ticks floated ~10dp above the band's foot and a 70dp needle started 7dp below its top.
            .height(maxOf(56.0, look.majorHeight + (if (showLabels) labelRow else 0.0), needle.height ?: 0.0).dp)
            .clipToBounds()
            .pointerInput(values) {
                var acc = 0f
                detectHorizontalDragGestures(onDragEnd = { acc = 0f }) { _, dragAmount ->
                    acc += dragAmount
                    val stepPx = 16f
                    while (acc >= stepPx) {   // drag right → lower value
                        val n = (selState.value - 1).coerceIn(0, values.lastIndex)
                        onPick(values[n]); acc -= stepPx
                    }
                    while (acc <= -stepPx) {  // drag left → higher value
                        val n = (selState.value + 1).coerceIn(0, values.lastIndex)
                        onPick(values[n]); acc += stepPx
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        // the passed side of the tape: the band from the leading edge to the needle, behind the ticks.
        if (fill != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxWidth(0.5f)
                    .fillMaxHeight()
                    .background(fill)
                    .testTag("measurement.ruler_fill"),
            )
        }
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            // On the band's foot, and centred on the needle. The row of 2 x radius + 1 columns is wider than the
            // band; measured inside its width it was laid out from the LEFT edge, so the selected column (and every
            // major) sat off the needle. Unbounded, it is centred and clipped at both edges.
            Row(
                verticalAlignment = Alignment.Bottom,
                modifier = Modifier.align(Alignment.BottomCenter).wrapContentWidth(unbounded = true),
            ) {
                for (off in -radius..radius) {
                    val idx = sel + off
                    Column(
                        modifier = Modifier.width(tickWidth),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom,
                    ) {
                        if (idx in values.indices) {
                            val isMajor = idx % major == 0
                            val isCenter = off == 0
                            // The value over a major tick unless `ruler_labels: false` (today's look by default).
                            if (isMajor && showLabels) {
                                // Full formatted value as ONE string (not split).
                                Text(
                                    text = formatMeasurement(values[idx], unit),
                                    fontSize = 10.sp,
                                    lineHeight = RULER_LABEL_LINE,
                                    color = tickColor,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.height(labelRow.dp).wrapContentWidth(unbounded = true).testTag("measurement.ruler_label"),
                                )
                            } else if (showLabels) {
                                // the numbers' row over a minor tick; with `ruler_labels: false` there is no such row, so
                                // the band is the ticks' own height and a tall major is not cut at the top.
                                Spacer(Modifier.height(labelRow.dp))
                            }
                            Box(
                                modifier = Modifier
                                    .width(look.width.dp)
                                    .height(if (isMajor) look.majorHeight.dp else look.height.dp)
                                    .background(if (isCenter) accentColor else if (isMajor) (majorTickColor ?: tickColor) else tickColor)
                                    .testTag(if (isMajor) "measurement.ruler_tick_major" else "measurement.ruler_tick")
                                    .clickable { onPick(values[idx]) },
                            )
                        } else {
                            // Out-of-range placeholder keeps the current tick centered.
                            if (showLabels) Spacer(Modifier.height(labelRow.dp))
                            Spacer(Modifier.width(look.width.dp).height(look.height.dp))
                        }
                    }
                }
            }
        }
        // Fixed center caret over the middle (current-value) tick (`needle_width` / `needle_height`, else 2 x 46).
        Box(
            modifier = Modifier
                // From the band's top, as the console draws it (a needle as tall as the band spans it).
                .align(Alignment.TopCenter)
                .width((needle.width ?: 2.0).dp)
                .height((needle.height ?: 46.0).dp)
                .background(accentColor)
                .testTag("measurement.ruler_needle"),
        )
    }
}

// MARK: - Drum (wheel = flat; dial = perspective) — render-only, wrapper persists

// Fixed window of rows CENTERED on the current value (mirrors iOS `drumVisual`): the
// center row (off==0) sits on the track band, neighbors fade by |off|, and the `dial`
// variant adds a per-row SCALE (center 1.0 → smaller outward) for the rotary feel — NOT
// a per-row 3D rotation (which collapses layout). A scrollable list would not center in
// a static snapshot or reliably on device.
private const val MEASUREMENT_DRUM_RADIUS = 2 // 5 visible rows

/** The drum's three colours: the band, the value on it, and the rows around it. */
internal data class MeasurementDrumColors(val band: Color, val bandText: Color, val rowText: Color)

@Composable
private fun MeasurementDrum(
    values: List<Double>,
    currentDisplay: Double,
    unit: MeasurementUnit,
    colors: MeasurementDrumColors,
    perspective: Boolean,
    /** `show_value: false`: each row carries the unit ("120 lb"); null = the bare number (today's look). */
    rowUnit: String? = null,
    onPick: (Double) -> Unit,
) {
    val sel = nearestMeasurementIndex(currentDisplay, values)
    val selState = rememberUpdatedState(sel)
    val rowHeight = 30.dp

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(150.dp)
            .clipToBounds()
            .pointerInput(values) {
                var acc = 0f
                detectVerticalDragGestures(onDragEnd = { acc = 0f }) { _, dragAmount ->
                    acc += dragAmount
                    val stepPx = 30f
                    while (acc >= stepPx) {   // drag down → lower value
                        val n = (selState.value - 1).coerceIn(0, values.lastIndex)
                        onPick(values[n]); acc -= stepPx
                    }
                    while (acc <= -stepPx) {  // drag up → higher value
                        val n = (selState.value + 1).coerceIn(0, values.lastIndex)
                        onPick(values[n]); acc += stepPx
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        // Center highlight band (track).
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .background(colors.band, RoundedCornerShape(8.dp)),
        )
        // Fixed window of rows centered on the current value.
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            for (off in -MEASUREMENT_DRUM_RADIUS..MEASUREMENT_DRUM_RADIUS) {
                val idx = sel + off
                val a = abs(off)
                if (idx in values.indices) {
                    val isCenter = off == 0
                    val scale = if (perspective) (1f - 0.16f * a).coerceAtLeast(0.62f) else 1f
                    Box(
                        modifier = Modifier
                            .height(rowHeight)
                            .then(
                                if (perspective) Modifier.graphicsLayer { scaleX = scale; scaleY = scale }
                                else Modifier,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = formatMeasurement(values[idx], unit) + (rowUnit?.let { " $it" } ?: ""),
                            fontSize = if (isCenter) 22.sp else 16.sp,
                            fontWeight = if (isCenter) FontWeight.Bold else FontWeight.Normal,
                            color = if (isCenter) colors.bandText
                            else colors.rowText.copy(alpha = colors.rowText.alpha * measurementDrumRowAlpha(off)),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.clickable { onPick(values[idx]) },
                        )
                    }
                } else {
                    Spacer(Modifier.height(rowHeight))
                }
            }
        }
    }
}

/**
 * One column of the compound drum: five 30dp rows centred on `selected`, a chip behind the centre row, rows written
 * "N label" in the regular weight; tap a row or drag to pick. Twin of iOS `drumColumn`.
 */
@Composable
private fun MeasurementDrumColumn(
    values: List<Int>,
    selected: Int,
    label: String,
    colors: MeasurementDrumColors,
    perspective: Boolean,
    onPick: (Int) -> Unit,
) {
    val sel = values.indexOf(selected).takeIf { it >= 0 }
        ?: if (selected < (values.firstOrNull() ?: 0)) 0 else values.lastIndex.coerceAtLeast(0)
    val selState = rememberUpdatedState(sel)
    val pickState = rememberUpdatedState(onPick)
    val rowHeight = 30.dp
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(150.dp)
            .clipToBounds()
            .pointerInput(values) {
                var acc = 0f
                detectVerticalDragGestures(onDragEnd = { acc = 0f }) { _, dragAmount ->
                    acc += dragAmount
                    val stepPx = 30f
                    while (acc >= stepPx) {   // drag down -> lower value
                        val n = (selState.value - 1).coerceIn(0, values.lastIndex)
                        pickState.value(values[n]); acc -= stepPx
                    }
                    while (acc <= -stepPx) {  // drag up -> higher value
                        val n = (selState.value + 1).coerceIn(0, values.lastIndex)
                        pickState.value(values[n]); acc += stepPx
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .background(colors.band, RoundedCornerShape(8.dp)),
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            for (off in -MEASUREMENT_DRUM_RADIUS..MEASUREMENT_DRUM_RADIUS) {
                val idx = sel + off
                val a = abs(off)
                if (idx in values.indices) {
                    val isCenter = off == 0
                    val scale = if (perspective) (1f - 0.16f * a).coerceAtLeast(0.62f) else 1f
                    Box(
                        modifier = Modifier
                            .height(rowHeight)
                            .then(if (perspective) Modifier.graphicsLayer { scaleX = scale; scaleY = scale } else Modifier),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "${values[idx]} $label",
                            fontSize = if (isCenter) 18.sp else 16.sp,
                            fontWeight = FontWeight.Normal,
                            maxLines = 1,
                            color = if (isCenter) colors.bandText
                            else colors.rowText.copy(alpha = colors.rowText.alpha * measurementDrumRowAlpha(off)),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.clickable { if (!isCenter) onPick(values[idx]) },
                        )
                    }
                } else {
                    Spacer(Modifier.height(rowHeight))
                }
            }
        }
    }
}

// MARK: - Linear (vertical slider; bottom = min, top = max) — render-only, wrapper persists

internal data class MeasurementLinearColors(val track: Color, val fill: Color, val tick: Color, val thumb: Color)

@Composable
private fun MeasurementLinear(
    currentDisplay: Double,
    unit: MeasurementUnit,
    sizes: MeasurementLinearSizes,
    colors: MeasurementLinearColors,
    onMove: (Double) -> Unit,
    onCommit: () -> Unit,
) {
    val h = sizes.height.dp
    val tw = sizes.trackWidth.dp
    val ts = sizes.thumbSize.dp
    val frac = measurementLinearFraction(currentDisplay, unit).toFloat()
    val unitState = rememberUpdatedState(unit)
    val move = rememberUpdatedState(onMove)
    val commit = rememberUpdatedState(onCommit)
    val cxDp = maxOf(tw, ts) / 2
    val tickX = cxDp + tw / 2 + 6.dp
    val label = "${formatMeasurement(currentDisplay, unit)} ${unit.label}"
    Canvas(
        modifier = Modifier
            .width(tickX + 16.dp)
            .height(h + ts)
            .testTag("measurement.linear")
            .semantics {
                stateDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(frac, 0f..1f)
                setProgress { target ->
                    move.value(measurementLinearValue(target.toDouble(), unitState.value)); commit.value(); true
                }
            }
            .pointerInput(unit, sizes) {
                val top = ts.toPx() / 2f
                val height = h.toPx()
                fun at(y: Float) = measurementLinearValue((1.0 - (y - top) / height), unitState.value)
                detectTapGestures { p -> move.value(at(p.y)); commit.value() }
            }
            .pointerInput(unit, sizes) {
                val top = ts.toPx() / 2f
                val height = h.toPx()
                fun at(y: Float) = measurementLinearValue((1.0 - (y - top) / height), unitState.value)
                detectVerticalDragGestures(
                    onDragStart = { p -> move.value(at(p.y)) },
                    onDragEnd = { commit.value() },
                ) { change, _ -> move.value(at(change.position.y)) }
            },
    ) {
        val top = ts.toPx() / 2f
        val height = h.toPx()
        val cx = cxDp.toPx()
        val twPx = tw.toPx()
        val r = androidx.compose.ui.geometry.CornerRadius(twPx / 2f, twPx / 2f)
        drawRoundRect(colors.track, Offset(cx - twPx / 2f, top), Size(twPx, height), r)
        val filled = maxOf(twPx, height * frac)
        drawRoundRect(colors.fill, Offset(cx - twPx / 2f, top + height - filled), Size(twPx, filled), r)
        val tx = tickX.toPx()
        for (i in 0..10) {
            val y = top + height * (1f - i / 10f)
            drawRect(colors.tick, Offset(tx, y - 1.dp.toPx()), Size((if (i % 5 == 0) 14 else 8).dp.toPx(), 2.dp.toPx()))
        }
        drawCircle(Color.Black.copy(alpha = 0.18f), ts.toPx() / 2f, Offset(cx, top + height * (1f - frac) + 1.dp.toPx()))
        drawCircle(colors.thumb, ts.toPx() / 2f, Offset(cx, top + height * (1f - frac)))
    }
}

// MARK: - Gauge (minimal radial arc + needle; reads units[] range ONLY)

@Composable
private fun MeasurementGauge(
    currentDisplay: Double,
    unit: MeasurementUnit,
    trackColor: Color,
    accentColor: Color,
    onPick: (Double) -> Unit,
) {
    val range = unit.max - unit.min
    val frac = if (range > 0) minOf(1.0, maxOf(0.0, (currentDisplay - unit.min) / range)) else 0.0
    val startDeg = 135.0
    val sweepDeg = 270.0

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(170.dp)
            .padding(horizontal = 24.dp)
            .pointerInput(unit) {
                detectDragGestures { change, _ ->
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    var deg = Math.toDegrees(
                        atan2((change.position.y - cy).toDouble(), (change.position.x - cx).toDouble()),
                    ) // -180..180
                    if (deg < startDeg) deg += 360.0 // map into 135..405
                    val f = minOf(1.0, maxOf(0.0, (deg - startDeg) / sweepDeg))
                    onPick(unit.min + f * range)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 12f
            val cx = size.width / 2f
            val cy = size.height / 2f
            val radius = minOf(size.width, size.height) / 2f - 8f
            val arcSize = Size(radius * 2f, radius * 2f)
            val topLeft = Offset(cx - radius, cy - radius)
            // Track arc.
            drawArc(
                color = trackColor,
                startAngle = startDeg.toFloat(),
                sweepAngle = sweepDeg.toFloat(),
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
            // Value arc.
            drawArc(
                color = accentColor,
                startAngle = startDeg.toFloat(),
                sweepAngle = (sweepDeg * frac).toFloat(),
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
            // Needle.
            val ang = Math.toRadians(startDeg + sweepDeg * frac)
            val needleLen = radius - 16f
            drawLine(
                color = accentColor,
                start = Offset(cx, cy),
                end = Offset(
                    (cx + cos(ang) * needleLen).toFloat(),
                    (cy + sin(ang) * needleLen).toFloat(),
                ),
                strokeWidth = 3f,
                cap = StrokeCap.Round,
            )
            drawCircle(color = accentColor, radius = 6f, center = Offset(cx, cy))
        }
    }
}
