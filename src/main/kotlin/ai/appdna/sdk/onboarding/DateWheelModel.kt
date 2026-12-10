package ai.appdna.sdk.onboarding

import java.util.Calendar
import java.util.GregorianCalendar
import java.util.Locale

/** The selection band of a wheel (date or number) is its highlight colour at this opacity, as on iOS (`DateWheelBand`). */
internal object WheelBand {
    const val OPACITY = 0.1
}

/** The date logic of the themed wheel: what exists and may be picked, the same rules iOS answers. */
internal object DateWheelModel {
    data class Ymd(val year: Int, val month: Int, val day: Int) : Comparable<Ymd> {
        override fun compareTo(other: Ymd) = compareValuesBy(this, other, Ymd::year, Ymd::month, Ymd::day)
    }

    /** The day, month and year columns in the order this locale writes a date. */
    fun dateColumns(locale: Locale): List<String> {
        val pattern = android.text.format.DateFormat.getBestDateTimePattern(locale, "yMMMd")
        val seen = mutableListOf<String>()
        for (ch in pattern) {
            val column = when (ch) {
                'y', 'Y', 'u' -> "year"
                'M', 'L' -> "month"
                'd' -> "day"
                else -> null
            }
            if (column != null && column !in seen) seen.add(column)
        }
        return if (seen.size == 3) seen else listOf("month", "day", "year")
    }

    /** A day row's label: unpadded, Latin digits, as iOS `ThemedDateWheel` numbers its days. */
    fun dayLabel(day: Int): String = String.format(Locale.US, "%d", day)

    /**
     * Whether the time wheel is 24-hour: `time_format` "24h" → yes, any other authored value ("12h") → no, unset → the
     * device's setting, as iOS `ThemedDateWheel.is24Hour` follows the locale.
     */
    fun is24Hour(timeFormat: String?, deviceIs24: Boolean): Boolean =
        timeFormat?.trim()?.takeIf { it.isNotEmpty() }?.lowercase()?.let { it == "24h" } ?: deviceIs24

    /** The hour rows: 00–23 for a 24-hour wheel; 12, 1 … 11 (one half of the day) for a 12-hour one, as iOS. */
    fun hourLabels(is24: Boolean): List<String> =
        if (is24) (0..23).map { String.format(Locale.US, "%02d", it) }
        else (0..11).map { if (it == 0) "12" else String.format(Locale.US, "%d", it) }

    /** The row [hour] (0–23) sits on. */
    fun hourIndex(hour: Int, is24: Boolean): Int = if (is24) hour.coerceIn(0, 23) else hour.coerceIn(0, 23) % 12

    /** The hour (0–23) a row picks: a 12-hour row stays in the half [currentHour] is in (the AM/PM drum moves it). */
    fun hourAt(index: Int, currentHour: Int, is24: Boolean): Int =
        if (is24) index.coerceIn(0, 23) else (if (currentHour >= 12) 12 else 0) + index.coerceIn(0, 11)

    /** [hour] moved to the morning or the afternoon, the same on the clock face. */
    fun withMeridiem(hour: Int, pm: Boolean): Int = hour.coerceIn(0, 23) % 12 + if (pm) 12 else 0

    /** A date-and-time wheel draws its date wheel above its time wheel, as iOS stacks them. */
    fun stacksTimeUnderDate(mode: String): Boolean = mode == "datetime" || mode == "date_time"

    /**
     * The key under which a date wheel marks its stored answer as the untouched authored default (Bool true). A user move
     * removes it; [CtaDependencies] reads a marked wheel as nothing picked. iOS stores the same key.
     */
    fun untouchedKey(fieldId: String): String = "${fieldId}_untouched"

    fun daysInMonth(year: Int, month: Int): Int =
        GregorianCalendar(year, month - 1, 1).getActualMaximum(Calendar.DAY_OF_MONTH)

    /**
     * A parsed bound, or today when the author refused the other side of it. Today is the day [nowMs] falls on in
     * [zone], the app's ([wheelZone]): the phone's today named another day near midnight in an app set to another zone.
     */
    fun bound(parsed: Calendar?, untilToday: Boolean, zone: java.util.TimeZone = AnswerTime.zone, nowMs: Long = System.currentTimeMillis()): Ymd? {
        val c = parsed ?: if (untilToday) Calendar.getInstance(zone).apply { timeInMillis = nowMs } else return null
        return Ymd(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
    }

    /**
     * The days a wheel may be set to: the authored `min_date` / `max_date` (read by [parseDateWheelSeed] on the
     * calendar of [zone]), narrowed to today by `allow_past` / `allow_future` == false. iOS `DateWheelPickerBlockView.dateRange`.
     */
    fun bounds(minDate: String?, maxDate: String?, allowPast: Boolean?, allowFuture: Boolean?, zone: java.util.TimeZone, nowMs: Long): Pair<Ymd?, Ymd?> =
        bound(parseDateWheelSeed(null, minDate, zone, nowMs), allowPast == false, zone, nowMs) to
            bound(parseDateWheelSeed(null, maxDate, zone, nowMs), allowFuture == false, zone, nowMs)

    /**
     * The zone a wheel draws, takes and stores in, whatever its mode: the app's ([AnswerTime.zone], UTC unless set in
     * the console). A date-only wheel used the phone's, so near midnight it named another day than a date-and-time wheel
     * on the same screen. iOS `DateWheelPickerBlockView.wheelZone(mode:)`.
     */
    @Suppress("UNUSED_PARAMETER")
    fun wheelZone(mode: String): java.util.TimeZone = AnswerTime.zone

    /**
     * Where a wheel with no saved answer and no `default_date_value` opens: today in [zone] at 12:00, as iOS opens
     * (`DateWheelPickerBlockView.unsetOpening`). It opened at 00:00 here and at noon on iOS. Nothing is stored until the
     * wheel is moved.
     */
    fun unsetOpening(nowMs: Long, zone: java.util.TimeZone): Calendar =
        Calendar.getInstance(zone).apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, 12); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }

    /** Whether [mode] has a time column: its wheel works in the app's zone ([AnswerTime.zone]). */
    fun hasTime(mode: String) = mode == "datetime" || mode == "date_time" || mode == "time"

    /**
     * What the wheel stores for a pick: four digits for a year, `yyyy-MM-dd` for a date, and for a time or a
     * date-and-time the wall time the wheel shows in [zone] with that zone's offset ([AnswerTime]), as iOS stores them.
     */
    fun answer(mode: String, date: Ymd, hour: Int, minute: Int, zone: java.util.TimeZone = AnswerTime.zone): String = when {
        mode == "year" -> String.format(Locale.US, "%04d", date.year)
        mode == "time" -> AnswerTime.timeString(date.year, date.month, date.day, hour, minute, zone)
        hasTime(mode) -> AnswerTime.dateTimeString(date.year, date.month, date.day, hour, minute, zone)
        else -> String.format(Locale.US, "%04d-%02d-%02d", date.year, date.month, date.day)
    }

    /**
     * A stored answer read back as the date the wheel shows, in [zone]: what [readSaved] reads; a year-only answer, as
     * the middle of that year (as iOS reads it); or an ISO instant, which iOS stored for a date before it stored the
     * calendar date, read as the local date it was picked on. Null for anything else.
     */
    /** The calendar date a Material date picker's selection names: the picker returns that day's UTC midnight. */
    fun pickedYmd(utcMillis: Long): Ymd {
        val c = java.util.GregorianCalendar(java.util.TimeZone.getTimeZone("UTC"), Locale.US).apply { timeInMillis = utcMillis }
        return Ymd(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
    }

    /** [ymd]'s UTC midnight: what a Material date picker takes as its selection. */
    fun utcMidnight(ymd: Ymd): Long =
        java.util.GregorianCalendar(java.util.TimeZone.getTimeZone("UTC"), Locale.US).apply { clear(); set(ymd.year, ymd.month - 1, ymd.day) }.timeInMillis

    private val formDateLegacy = Regex("""^(\d{4}-\d{2}-\d{2})T00:00:00Z$""")

    /**
     * A stored `input_date` / `input_time` / `input_datetime` answer read back in [zone], as [readAnswer] reads the wheel's.
     * One older Android shape differs: a date was stored as its UTC midnight (`2000-03-15T00:00:00Z`), which names that
     * calendar day, not a moment, so in `date` mode it is read as the day.
     */
    fun readFormAnswer(saved: String?, mode: String, zone: java.util.TimeZone): Calendar? {
        val t = saved?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (mode == "date") formDateLegacy.matchEntire(t)?.let { return readSaved(it.groupValues[1], zone) }
        return readAnswer(t, zone)
    }

    private val offsetSuffix = Regex("""(Z|[+-]\d{2}:?\d{2})$""")
    private val localTime = Regex("""^(\d{2}):(\d{2})$""")

    fun readAnswer(saved: String?, zone: java.util.TimeZone = java.util.TimeZone.getDefault()): Calendar? {
        val t = saved?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (Regex("""^\d{4}$""").matches(t)) {
            return Calendar.getInstance(zone).apply { clear(); set(t.toInt(), Calendar.JUNE, 15, 12, 0) }
        }
        // A time or date-and-time carrying an offset, an older UTC instant included: the moment it names, seen in [zone].
        // The phone-local older shapes (`HH:mm`, `yyyy-MM-dd HH:mm`) are read below, as wall time in [zone].
        if (t.contains('T') || offsetSuffix.containsMatchIn(t)) {
            val ms = AnswerTime.epochMs(t, zone) ?: ai.appdna.sdk.core.IsoInstant.parseEpochMs(t) ?: return null
            return Calendar.getInstance(zone).apply { timeInMillis = ms }
        }
        localTime.matchEntire(t)?.let { m ->
            return Calendar.getInstance(zone).apply { set(Calendar.HOUR_OF_DAY, m.groupValues[1].toInt()); set(Calendar.MINUTE, m.groupValues[2].toInt()); set(Calendar.SECOND, 0) }
        }
        return readSaved(t, zone)
    }

    /**
     * A date as the wheel writes it, read in [zone]: `yyyy-MM-dd`, optionally followed by ` HH:mm`. Null for anything
     * else, so a garbled value falls back to the authored default.
     */
    fun readSaved(saved: String?, zone: java.util.TimeZone = java.util.TimeZone.getDefault()): Calendar? {
        val t = saved?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val datePart = t.substringBefore(' ')
        val m = Regex("""^(\d{4})-(\d{2})-(\d{2})$""").find(datePart) ?: return null
        val (y, mo, d) = m.destructured
        // Reject an out-of-range month or day: a lenient Calendar would roll "2000-13-45" over to a real but wrong date.
        if (mo.toInt() !in 1..12 || d.toInt() !in 1..31) return null
        val cal = Calendar.getInstance(zone)
        cal.isLenient = false
        cal.set(y.toInt(), mo.toInt() - 1, d.toInt())
        try { cal.time } catch (e: Exception) { return null }  // Feb 30
        cal.isLenient = true
        // A bare date is that day's midnight, as iOS reads it: a date-and-time wheel seeded from one opens at 00:00, not
        // at whatever time it happens to be.
        cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0); cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
        Regex("""(\d{2}):(\d{2})""").find(t.substringAfter(' ', ""))?.let { tm ->
            val (h, mi) = tm.destructured
            cal.set(Calendar.HOUR_OF_DAY, h.toInt())
            cal.set(Calendar.MINUTE, mi.toInt())
        }
        return cal
    }

    /** The nearest real, allowed date: the day comes down for a shorter month, then the bounds apply. */
    fun clamp(date: Ymd, minimum: Ymd?, maximum: Ymd?): Ymd {
        var result = date.copy(day = date.day.coerceIn(1, daysInMonth(date.year, date.month)))
        if (minimum != null && result < minimum) result = minimum
        if (maximum != null && result > maximum) result = maximum
        return result
    }
}

/**
 * The hour and minute columns loop, as the system time wheel's do: their rows repeat, the wheel opens on the middle
 * copy, and after each settle it moves silently back to the middle copy of the same value, so there are always rows
 * above and below the band and scrolling past 59 or 23 wraps round. The day and month columns loop the same way
 * ([isCyclic]); year and AM/PM stay finite. iOS `CyclicWheel`.
 */
internal object CyclicWheel {
    /** Rows a looping column holds at least, so no single fling can reach either end before the column recentres. */
    const val MINIMUM_ROWS = 240

    /** Copies of a [count]-row cycle: odd, so one sits in the middle, and at least three. */
    fun cycles(count: Int): Int {
        if (count <= 0) return 1
        val n = maxOf(3, (MINIMUM_ROWS + count - 1) / count)
        return if (n % 2 == 0) n + 1 else n
    }

    /** How many rows a looping column of [count] values draws. */
    fun rowCount(count: Int): Int = count * cycles(count)

    /** The index in one cycle that [row] shows. */
    fun valueIndex(row: Int, count: Int): Int = if (count > 0) ((row % count) + count) % count else 0

    /** The row of the middle copy that shows [valueIndex]: where a column opens. */
    fun middleRow(valueIndex: Int, count: Int): Int = count * (cycles(count) / 2) + valueIndex

    /** The middle copy of whatever [row] shows: the same value, drawn identically, with a full set of rows either side. */
    fun recentred(row: Int, count: Int): Int = middleRow(valueIndex(row, count), count)

    /** The row showing [valueIndex] nearest to [near], so a tapped row glides the short way into the band. */
    fun nearestRow(valueIndex: Int, near: Int, count: Int): Int {
        if (count <= 0) return 0
        val base = near - valueIndex(near, count) + valueIndex
        return listOf(base - count, base, base + count).filter { it in 0 until rowCount(count) }
            .minByOrNull { kotlin.math.abs(it - near) } ?: middleRow(valueIndex, count)
    }

    /**
     * Whether a date wheel column loops: day, month, hour and minute do (the day and month by owner decision, as the
     * console and the system date wheel draw them); year and AM/PM stay finite. The renderer builds those four drums
     * from [rowCount] / [middleRow] / [recentred], the others as plain lists.
     */
    fun isCyclic(column: String): Boolean = column in setOf("day", "month", "hour", "minute")

    /** The labels of the rows from [radius] above the band to [radius] below, as a looping drum opens on [valueIndex]. */
    fun rowsAround(labels: List<String>, valueIndex: Int, radius: Int): List<String> {
        val opening = middleRow(valueIndex, labels.size)
        return (opening - radius..opening + radius).map { labels[valueIndex(it, labels.size)] }
    }

    /** One cycle of the hour (00-23) or minute (00-59) column's labels, as the wheel draws them. */
    fun timeLabels(column: String): List<String> =
        (0 until if (column == "hour") 24 else 60).map { String.format(Locale.US, "%02d", it) }
}
