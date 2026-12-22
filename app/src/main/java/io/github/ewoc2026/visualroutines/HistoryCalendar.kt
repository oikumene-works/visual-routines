package io.github.ewoc2026.visualroutines

import java.util.Calendar

/** Calendar arithmetic stays on recorded local dates, independent of DST and the current device zone. */
internal data class HistoryMonth(val year: Int, val month: Int) {
    val first = HistoryDay.of(year, month, 1)
    val length = first.calendar().getActualMaximum(Calendar.DAY_OF_MONTH)
    // 1 January 1970 was a Thursday. Modulo must also work before the Unix epoch.
    val leadingBlanks = ((first.epochDay + 3) % 7 + 7) % 7
    val weeks = (leadingBlanks + length + 6) / 7

    fun day(number: Int): HistoryDay {
        require(number in 1..length)
        return HistoryDay(first.epochDay + number - 1)
    }

    fun previous() = if (month == 1) HistoryMonth(year - 1, 12) else HistoryMonth(year, month - 1)
    fun next() = if (month == 12) HistoryMonth(year + 1, 1) else HistoryMonth(year, month + 1)

    companion object {
        fun containing(date: HistoryDay) = date.calendar().let {
            HistoryMonth(it.get(Calendar.YEAR), it.get(Calendar.MONTH) + 1)
        }
    }
}

internal data class CalendarPosition(val month: HistoryMonth, val selected: HistoryDay? = null) {
    init {
        require(selected == null || selected.epochDay - month.first.epochDay in 0 until month.length)
    }
}

/** Empty intervening months are reachable. Expiry can remove the browsed month while the view is open. */
internal abstract class HistoryCalendar(val today: HistoryDay, requested: HistoryMonth?, oldest: HistoryDay?) {
    private val current = HistoryMonth.containing(today)
    private val first = oldest?.let(HistoryMonth::containing) ?: current
    val month = requested?.takeIf { it.first in first.first..current.first } ?: current
    val hasPrevious = month.first > first.first
    val hasNext = month.first < current.first

    fun selection(position: CalendarPosition?): HistoryDay? =
        if (position == null || position.month != month) today else position.selected

    abstract fun count(day: HistoryDay): Int
}

internal class RoutineCalendar(
    records: RoutineRecords,
    today: HistoryDay,
    requested: HistoryMonth?,
) : HistoryCalendar(today, requested, records.oldestRetained(today)) {
    val counts = RoutineHistory(records.policy, records.recorded).month(month.year, month.month, today)
    override fun count(day: HistoryDay) = counts.byDate[day] ?: 0
}

private fun RoutineRecords.oldestRetained(today: HistoryDay) = recorded.asSequence()
    .filter { it.routineId == policy?.routineId && policy.retains(it.date, today) }
    .minOfOrNull { it.date }
