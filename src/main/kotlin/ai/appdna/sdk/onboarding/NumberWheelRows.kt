package ai.appdna.sdk.onboarding

/**
 * The vertical number wheel's (`wheel_picker`) drum: its height, the padding that lets the first and last value reach
 * the centre, and the row pitch. Shared fixture: `dto_parsing/number_wheel_rows`.
 *
 * `visible_items` divides the drum into rows of [AUTHORED_ROW], as iOS does (`authoredRowHeight` 34 in
 * `ThemedNumberWheel`, drum `visible_items * 34`). Android used to size the drum at 44 per row and let each row be as
 * tall as its text plus 8 above and below, so the 22sp selected value stood 45 apart from its 16sp neighbours and a
 * seven-row wheel stood 308 tall where iOS draws 238. Nothing authored keeps the legacy drum (150 tall, rows as tall as
 * their text); an authored `wheel_height` without `visible_items` keeps its height and the legacy rows.
 */
internal object NumberWheelRows {
    const val AUTHORED_ROW = 34.0

    /** [row] is the fixed row pitch, or null for the legacy rows (text height plus 8 above and below). */
    data class Drum(val height: Double, val padding: Double, val row: Double?)

    fun resolve(wheelHeight: Double?, visibleItems: Int?): Drum {
        val row = visibleItems?.let { AUTHORED_ROW }
        val height = wheelHeight ?: visibleItems?.let { it.coerceIn(1, 9) * AUTHORED_ROW } ?: return Drum(150.0, 55.0, null)
        return Drum(height, ((height - (row ?: 44.0)) / 2.0).coerceAtLeast(0.0), row)
    }
}
