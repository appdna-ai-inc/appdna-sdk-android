package ai.appdna.sdk.onboarding

import kotlin.math.floor

// MARK: - Compound units and a shared unit switch for the measurement wheel
//
// Two opt-in additions to the `wheel_picker` measurement mode, both under `field_config`:
//
// - `units[].parts: [{ "label": "ft", "factor": 12 }, { "label": "in" }]` makes one unit COMPOUND: its value (here, in
//   inches) is drawn as two columns, feet and inches. `factor` is how many minor units one major unit holds. It applies
//   only to a whole-number unit (`step` 1, `decimals` 0); anything else draws one column as before.
// - `field_config.unit_source: { "field_id": "metric", "on": "cm", "off": "in" }` makes the wheel follow ANOTHER
//   block's answer on the same step instead of drawing its own unit toggle. A Boolean answer picks `on` / `off`; a
//   string answer names a unit id. Each wheel converts with its base value held, so the stored base never drifts.
//
// Twins: iOS `MeasurementCompound.swift`, console `src/lib/onboarding/measurement-compound.ts`; shared fixture
// `dto_parsing/measurement_compound`.

/** A compound unit: one whole-number value drawn as a major and a minor column (feet + inches). */
data class MeasurementCompound(
    val majorLabel: String,
    val minorLabel: String,
    /** Minor units per major unit (12 for ft + in). */
    val factor: Int,
)

/**
 * `units[].parts`: exactly two parts, each with a string label, the first with a whole `factor` of 2-1000, on a unit
 * whose step is 1 and decimals 0. Anything else is null (one column, today's look).
 */
fun measurementCompound(raw: Any?, step: Double, decimals: Int): MeasurementCompound? {
    val parts = raw as? List<*> ?: return null
    if (parts.size != 2) return null
    val p0 = parts[0] as? Map<*, *> ?: return null
    val p1 = parts[1] as? Map<*, *> ?: return null
    val l0 = p0["label"] as? String ?: return null
    val l1 = p1["label"] as? String ?: return null
    val f = UnitBinding.number(p0["factor"]) ?: return null
    if (f < 2 || f > 1000 || f != floor(f) || step != 1.0 || decimals != 0) return null
    return MeasurementCompound(l0, l1, f.toInt())
}

/**
 * The major and minor parts of a display value. The value is rounded to a whole number FIRST, so a value that rounds
 * up across a boundary (71.5 in) becomes the next major (6 ft 0 in), never 5 ft 12 in.
 */
fun measurementCompoundSplit(display: Double, c: MeasurementCompound): Pair<Int, Int> {
    val total = measurementRoundHalfAway(display).toInt()
    val major = floor(total.toDouble() / c.factor).toInt()
    return major to (total - major * c.factor)
}

/** The display value a pick of (major, minor) lands on: `major * factor + minor`, snapped and clamped to the range. */
fun measurementCompoundCompose(major: Int, minor: Int, c: MeasurementCompound, unit: MeasurementUnit): Double =
    measurementSnap((major * c.factor + minor).toDouble(), unit)

/** The major column's values: every major the unit's range touches. */
fun measurementCompoundMajors(unit: MeasurementUnit, c: MeasurementCompound): List<Int> {
    val lo = floor(unit.min / c.factor).toInt()
    val hi = floor(unit.max / c.factor).toInt()
    return if (hi >= lo) (lo..hi).toList() else listOf(lo)
}

/** The minor column's values: 0 to factor - 1. */
fun measurementCompoundMinors(c: MeasurementCompound): List<Int> = (0 until c.factor).toList()

/** The value written out: "5 ft 11 in". */
fun measurementCompoundText(display: Double, c: MeasurementCompound): String {
    val (major, minor) = measurementCompoundSplit(display, c)
    return "$major ${c.majorLabel} $minor ${c.minorLabel}"
}

/** `field_config.unit_source`: the answer the wheel's unit follows. */
data class MeasurementUnitSource(
    val fieldId: String,
    /** The unit id a `true` answer selects. */
    val on: String?,
    /** The unit id a `false` answer selects. */
    val off: String?,
)

/** `{ field_id, on, off }` with a non-blank `field_id` (trimmed); `on` / `off` are optional non-blank strings. */
fun measurementUnitSource(cfg: Map<String, Any?>?): MeasurementUnitSource? {
    val d = cfg?.get("unit_source") as? Map<*, *> ?: return null
    val f = (d["field_id"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    fun s(k: String): String? = (d[k] as? String)?.trim()?.takeIf { it.isNotEmpty() }
    return MeasurementUnitSource(f, s("on"), s("off"))
}

/**
 * The unit the source's answer selects, as an index into `units`: a Boolean picks `on` / `off`, a string (or a
 * one-item list of one) names a unit id. null when the answer is absent or names no unit (the wheel keeps its unit).
 */
fun measurementSourcedUnitIndex(s: MeasurementUnitSource, answer: Any?, units: List<MeasurementUnit>): Int? {
    val id: String? = when (answer) {
        is Boolean -> if (answer) s.on else s.off
        is String -> answer
        is List<*> -> if (answer.size == 1) answer[0] as? String else null
        else -> null
    }
    if (id == null) return null
    return units.indexOfFirst { it.id == id }.takeIf { it >= 0 }
}

/** `field_config.show_value`: only a real `false` hides the value echoed above the picker (absent = today's look). */
fun measurementShowValue(cfg: Map<String, Any?>?): Boolean = cfg?.get("show_value") != false

/**
 * `field_config.label_off` on an `input_toggle`: the label drawn on the switch's OFF side, which turns the row into a
 * centred two-sided switch ("Imperial (o) Metric"; `field_label` is the ON side). `inactive_label_color` colours the
 * side not selected. Twins: iOS `ToggleSideLabels`, console `toggleSideLabels`; fixture `dto_parsing/toggle_side_labels`.
 */
data class ToggleSideLabels(val offLabel: String, val inactiveColor: String) {
    companion object {
        const val DEFAULT_INACTIVE_COLOR = "#C7C7CC"

        /** null when `label_off` is absent, blank or not a string (the row keeps today's label-and-switch look). */
        fun of(cfg: Map<String, Any?>?): ToggleSideLabels? {
            val off = (cfg?.get("label_off") as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            val c = (cfg.get("inactive_label_color") as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: DEFAULT_INACTIVE_COLOR
            return ToggleSideLabels(off, c)
        }
    }
}
