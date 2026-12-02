package ai.appdna.sdk.onboarding

/**
 * flows10 — what a month calendar (`calendar_month`) draws: its months (with the arrows moved `nav` months from the
 * authored one), the greyed-out future days, whether the ‹ › arrows show and which way they go, and its ink. Twin of
 * iOS `CalendarMonthModel` and the console's `calendarMonthModel` (src/lib/onboarding/calendar-month.ts); shared
 * fixture `dto_parsing/calendar_month_model`. Every new key unset = the calendar as it shipped.
 */
internal data class CalendarMonthModel(
    val months: List<Month>,
    val showNav: Boolean,
    val canPrev: Boolean,
    val canNext: Boolean,
    val useIso: Boolean,
    val dayColor: String?,
    val weekdayColor: String?,
    val monthLabelColor: String?,
) {
    data class Month(
        val index: Int,          // months from the authored one
        val label: String,
        val year: Int,
        val month: Int,          // 1..12
        val days: Int,
        val offset: Int,         // weekday of the 1st, 0 = Sunday
        val today: Int,          // -1 when today is not in this month
        val disabledFrom: Int?,  // days from this one on are greyed and cannot be picked
    )

    /** The one-line summary the shared fixture compares across the three renderers. */
    val summary: String
        get() {
            val ms = months.joinToString(";") { "${it.label}|${it.days}|${it.offset}|${it.today}|${it.disabledFrom ?: "-"}" }
            return "$ms|nav:${if (showNav) 1 else 0}${if (canPrev) "<" else ""}${if (canNext) ">" else ""}" +
                "|iso:${if (useIso) 1 else 0}|ink:${dayColor ?: "-"},${weekdayColor ?: "-"},${monthLabelColor ?: "-"}"
        }

    companion object {
        const val NAV_LIMIT = 120
        val MONTH_NAMES = listOf(
            "January", "February", "March", "April", "May", "June",
            "July", "August", "September", "October", "November", "December",
        )

        fun daysIn(year: Int, month: Int): Int {
            val table = intArrayOf(31, 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31)
            val m = month.coerceIn(1, 12)
            if (m == 2 && ((year % 4 == 0 && year % 100 != 0) || year % 400 == 0)) return 29
            return table[m - 1]
        }

        fun addMonths(year: Int, month: Int, delta: Int): Pair<Int, Int> {
            val total = (month - 1) + delta
            return Pair(year + Math.floorDiv(total, 12), Math.floorMod(total, 12) + 1)
        }

        /** "June 2026" → (2026, 6); falls back to (2026, 6) so all surfaces agree. */
        fun parseBaseMonth(label: String): Pair<Int, Int> {
            var month = 6
            var year = 2026
            label.lowercase().split(" ").forEach { p ->
                if (p.isBlank()) return@forEach
                val idx = MONTH_NAMES.indexOfFirst { it.lowercase().startsWith(p) || p.startsWith(it.lowercase()) }
                if (idx >= 0) month = idx + 1 else p.toIntOrNull()?.let { if (it in 1901..2999) year = it }
            }
            return Pair(year, month)
        }

        private fun colour(v: Any?): String? = (v as? String)?.takeIf { it.isNotBlank() }

        fun resolve(cfg: Map<String, Any?>?, navOffset: Int = 0): CalendarMonthModel {
            val monthLabel = (cfg?.get("month_label") as? String) ?: "June 2026"
            val daysInMonth = ((cfg?.get("days_in_month") as? Number)?.toInt() ?: 30).coerceIn(0, 31)
            val startOffset = ((cfg?.get("start_offset") as? Number)?.toInt() ?: 0).coerceIn(0, 6)
            val today = (cfg?.get("today") as? Number)?.toInt() ?: -1
            val monthsShown = ((cfg?.get("months_shown") as? Number)?.toInt() ?: 1).coerceIn(1, 12)
            val showNav = cfg?.get("show_nav_arrows") == true && monthsShown == 1
            val disableFuture = cfg?.get("disable_future") == true && today >= 1
            val upper = if (disableFuture) 0 else NAV_LIMIT
            val nav = if (showNav) navOffset.coerceIn(-NAV_LIMIT, upper) else 0
            val (baseYear, baseMonth) = parseBaseMonth(monthLabel)

            fun offsetAt(index: Int): Int {
                var off = startOffset
                if (index > 0) {
                    var prevDays = daysInMonth
                    for (i in 1..index) {
                        off = (off + prevDays) % 7
                        val (y, m) = addMonths(baseYear, baseMonth, i)
                        prevDays = daysIn(y, m)
                    }
                } else if (index < 0) {
                    for (i in -1 downTo index) {
                        val (y, m) = addMonths(baseYear, baseMonth, i)
                        off = Math.floorMod(off - daysIn(y, m), 7)
                    }
                }
                return off
            }

            val months = (0 until monthsShown).map { i ->
                val index = nav + i
                val disabledFrom = when {
                    !disableFuture || index < 0 -> null
                    index > 0 -> 1
                    today + 1 <= daysInMonth -> today + 1
                    else -> null
                }
                if (index == 0) {
                    Month(0, monthLabel, baseYear, baseMonth, daysInMonth, startOffset, today, disabledFrom)
                } else {
                    val (y, m) = addMonths(baseYear, baseMonth, index)
                    Month(index, "${MONTH_NAMES[m - 1]} $y", y, m, daysIn(y, m), offsetAt(index), -1, disabledFrom)
                }
            }
            return CalendarMonthModel(
                months = months,
                showNav = showNav,
                canPrev = showNav && nav > -NAV_LIMIT,
                canNext = showNav && nav < upper,
                useIso = monthsShown > 1 || showNav,
                dayColor = colour(cfg?.get("day_color")),
                weekdayColor = colour(cfg?.get("weekday_color")),
                monthLabelColor = colour(cfg?.get("month_label_color")),
            )
        }
    }
}

/**
 * #2788 — a month calendar's type: the weekday header's letters (`weekday_format`: `letter` S M T, the default; `short`
 * Sun Mon; `short_upper` SUN MON) and size (`weekday_font_size`, 8–24, unset 12), the day numerals' size
 * (`day_font_size`, 10–32, unset 15), the month heading's size (`month_label_font_size`, 12–36, unset 20) and weight
 * (`month_label_font_weight`, 100–900, unset 700), and a › after the heading (`month_label_chevron`). Unset = the
 * calendar as it shipped. Twin of iOS `CalendarMonthLook` and the console's `calendarMonthLook`; shared fixture
 * `dto_parsing/calendar_month_look`.
 */
internal data class CalendarMonthLook(
    val weekdays: List<String>,
    val weekdayFontSize: Double,
    val dayFontSize: Double,
    val monthLabelFontSize: Double,
    val monthLabelFontWeight: Int,
    val monthLabelChevron: Boolean,
) {
    /** The one-line summary the shared fixture compares across the three renderers. */
    val summary: String
        get() = "wd:${weekdays.joinToString(",")}@${fmt(weekdayFontSize)}|day:${fmt(dayFontSize)}" +
            "|label:${fmt(monthLabelFontSize)}/$monthLabelFontWeight|chev:${if (monthLabelChevron) 1 else 0}"

    companion object {
        private val WEEKDAYS = mapOf(
            "letter" to listOf("S", "M", "T", "W", "T", "F", "S"),
            "short" to listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"),
            "short_upper" to listOf("SUN", "MON", "TUE", "WED", "THU", "FRI", "SAT"),
        )

        private fun fmt(n: Double): String = if (n == Math.rint(n)) n.toLong().toString() else n.toString()

        private fun num(raw: Any?, fallback: Double, lo: Double, hi: Double): Double =
            BlockLooks.number(raw)?.let { BlockLooks.clamp(it, lo, hi) } ?: fallback

        fun resolve(cfg: Map<String, Any?>?): CalendarMonthLook {
            val fmt = (cfg?.get("weekday_format") as? String)?.trim()?.lowercase() ?: ""
            val chev = cfg?.get("month_label_chevron")
            return CalendarMonthLook(
                weekdays = WEEKDAYS[fmt] ?: WEEKDAYS.getValue("letter"),
                weekdayFontSize = num(cfg?.get("weekday_font_size"), 12.0, 8.0, 24.0),
                dayFontSize = num(cfg?.get("day_font_size"), 15.0, 10.0, 32.0),
                monthLabelFontSize = num(cfg?.get("month_label_font_size"), 20.0, 12.0, 36.0),
                monthLabelFontWeight = Math.round(num(cfg?.get("month_label_font_weight"), 700.0, 100.0, 900.0) / 100.0).toInt() * 100,
                monthLabelChevron = chev == true || chev == "true",
            )
        }
    }
}
