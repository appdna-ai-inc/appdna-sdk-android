package ai.appdna.sdk.onboarding

/**
 * A unit choice that drives a number input: `field_config.unit_binding` on `input_slider`, `input_stepper` and
 * `input_number`. Twins: iOS `UnitBinding.swift`, console `src/lib/onboarding/unit-binding.ts`; shared fixture
 * `dto_parsing/unit_choice_link`. The arithmetic is the measurement picker's. Decimals follow the step, so the number shown
 * is the number stored.
 */
internal class UnitBinding(val fieldId: String, val units: List<MeasurementUnit>) {
    /** The unit the choice's answer names (a one-item list counts as its item); none or unknown = the base unit. */
    fun selected(answer: Any?): MeasurementUnit {
        val a = if (answer is Collection<*>) answer.singleOrNull() else answer
        return units.firstOrNull { it.id == a } ?: units[0]
    }

    fun shown(base: Double, unit: MeasurementUnit): Double = measurementSnap(measurementFromBase(base, unit), unit)

    /** Where the input starts, in the base unit: the saved answer with its saved unit, else the default, else the minimum. */
    fun initialBase(saved: Any?, savedUnit: Any?, defaultValue: Double?): Double =
        number(saved)?.let { measurementToBase(it, selected(savedUnit)) } ?: defaultValue ?: units[0].min

    companion object {
        /** The block's binding, or null when absent or unusable (the input then draws unbound). */
        fun of(block: ContentBlock): UnitBinding? {
            if (block.type !in setOf("input_slider", "input_stepper", "input_number")) return null
            val raw = block.field_config?.get("unit_binding") as? Map<*, *> ?: return null
            val fieldId = (raw["field_id"] as? String)?.takeIf { it.isNotEmpty() } ?: return null
            val list = raw["units"] as? List<*> ?: return null
            val units = ArrayList<MeasurementUnit>()
            for (el in list) {
                val d = el as? Map<*, *> ?: return null
                val id = (d["id"] as? String)?.takeIf { it.isNotEmpty() } ?: return null
                if (units.any { it.id == id }) return null
                val mn = number(d["min"]) ?: return null
                val mx = number(d["max"]) ?: return null
                val st = number(d["step"]) ?: return null
                val fc = number(d["factor"]) ?: return null
                if (fc == 0.0 || st <= 0.0 || mn >= mx) return null
                val step = if (block.type == "input_stepper") maxOf(1.0, measurementRoundHalfAway(st)) else st
                units.add(MeasurementUnit(id, (d["label"] as? String) ?: id, mn, mx, step, if (step % 1.0 != 0.0) 1 else 0, fc, number(d["offset"]) ?: 0.0))
            }
            return if (units.size >= 2) UnitBinding(fieldId, units) else null
        }

        fun number(v: Any?): Double? = when (v) {
            is Number -> v.toDouble()
            is String -> v.trim().toDoubleOrNull()
            else -> null
        }?.takeIf { it.isFinite() }

        /** The answer: the number shown, with the unit it is shown in. */
        fun store(shown: Double, unit: MeasurementUnit, fieldId: String, into: MutableMap<String, Any>) {
            into[fieldId] = measurementScalar(shown)
            into["${fieldId}_unit"] = unit.id
        }
    }
}
