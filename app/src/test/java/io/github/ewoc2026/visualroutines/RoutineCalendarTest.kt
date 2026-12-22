package io.github.ewoc2026.visualroutines

import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.*
import org.junit.Test

class RoutineCalendarTest {
    private val clock = TestHistoryClock()
    private val id = "workout"
    private val policy = RecordingPolicy(id, true, null, HistoryDay.of(2022, 1, 1))
    private fun month(records: RoutineRecords, requested: HistoryMonth? = null) =
        RoutineCalendar(records, clock.today(), requested)

    @Test fun mondayFirstWeeksAgreeWithGregorianDatesAcrossLeapYearsAndTheEpoch() {
        for (year in listOf(1, 1500, 1582, 1900, 1969, 1970, 2000, 2023, 2024, 2100, 9999)) {
            for (number in 1..12) {
                val expected = YearMonth.of(year, number)
                val actual = HistoryMonth(year, number)
                assertEquals(expected.lengthOfMonth(), actual.length)
                assertEquals(expected.atDay(1).dayOfWeek.value - 1, actual.leadingBlanks)
                assertEquals((actual.leadingBlanks + expected.lengthOfMonth() + 6) / 7, actual.weeks)
                assertEquals(expected.atEndOfMonth().toEpochDay().toInt(), actual.day(actual.length).epochDay)
                assertEquals(actual, HistoryMonth.containing(actual.day(actual.length)))
            }
        }
    }

    @Test fun visitsStartOnTodayAndIncludeEveryEmptyMonthBetweenTheOldestAndCurrent() {
        val entries = syntheticHistory(id, LocalDate.of(2023, 11, 1), LocalDate.of(2024, 3, 2)) {
            when (it) {
                LocalDate.of(2023, 11, 4) -> 1
                LocalDate.of(2024, 2, 29) -> 2
                LocalDate.of(2024, 3, 1) -> 1
                else -> 0
            }
        }
        val records = RoutineRecords(id, policy.copy(enabled = false), entries, emptyList())
        clock.on("2024-03-02")
        var cursor = month(records)
        assertFalse(cursor.hasNext)
        assertEquals(clock.today(), cursor.selection(null))
        assertEquals(HistoryDay.of(2023, 11, 4), cursor.counts.oldest)
        for (total in listOf(2, 0, 0, 1)) {
            assertTrue(cursor.hasPrevious)
            val previous = cursor.month.previous()
            assertEquals(cursor.month, previous.next())
            cursor = month(records, previous)
            assertNull(cursor.selection(CalendarPosition(previous)))
            assertTrue(cursor.hasNext)
            assertEquals(total, cursor.counts.total)
            assertEquals(2, cursor.counts.consecutiveDays)
        }
        assertFalse(cursor.hasPrevious)
        assertEquals(HistoryMonth(2023, 11), cursor.month)
        assertEquals(HistoryDay.of(2023, 11, 4), cursor.selection(CalendarPosition(cursor.month, cursor.month.day(4))))
        clock.on("2024-03-03")
        assertEquals(0, month(records, cursor.month).counts.consecutiveDays)
    }

    @Test fun expiredPendingAndOtherRoutinesCannotOpenAnEarlierMonthOrContributeToTheCount() {
        val entries = syntheticHistory(id) { 1 }
        clock.on("2024-03-30")
        val old = HistoryMonth(2024, 2)
        val pending = entries.first { it.date == HistoryDay.of(2024, 3, 30) }
        val foreign = pending.copy(routineId = "other", date = old.day(29))
        val records = RoutineRecords(id, policy.copy(keepDays = 30),
            listOf(foreign, entries.first { it.date == old.day(29) }), listOf(pending))
        val empty = month(records, old)
        assertEquals(HistoryMonth(2024, 3), empty.month)
        assertFalse(empty.hasPrevious || empty.hasNext)
        assertNull(empty.counts.oldest)
        assertEquals(0, empty.counts.total)
        assertEquals(0, empty.counts.consecutiveDays)
        assertEquals(clock.today(), empty.selection(CalendarPosition(old, old.day(29))))
    }

    @Test fun expiryAcrossALeapDayClosesTheMonthAndKeepsTheStreakAsALowerBound() {
        val entries = syntheticHistory(id, LocalDate.of(2024, 2, 16), LocalDate.of(2024, 4, 1)) { 1 }
        val records = RoutineRecords(id, policy.copy(keepDays = 30), entries, emptyList())
        val feb = HistoryMonth(2024, 2)
        clock.on("2024-03-29")
        assertEquals(1, month(records, feb).counts.total)
        clock.on("2024-03-31")
        val march = month(records, feb)
        assertEquals(HistoryMonth(2024, 3), march.month)
        assertEquals(HistoryDay.of(2024, 3, 2), march.counts.oldest)
        assertEquals(0, march.count(march.month.day(1)))
        assertEquals(30, march.counts.total)
        assertEquals(30, march.counts.consecutiveDays)
        assertTrue(march.counts.atLeast)
        assertFalse(march.hasPrevious || march.hasNext)
    }

    @Test fun monthNavigationIsBoundedEvenAtTheFirstAndLastSupportedDates() {
        for (date in listOf("0001-01-01", "9999-12-31")) {
            clock.on(date)
            val empty = month(RoutineRecords(id, null, emptyList(), emptyList()))
            assertFalse(empty.hasPrevious || empty.hasNext)
            assertEquals(clock.today(), empty.selection(null))
            assertEquals(0, empty.counts.total)
        }
    }
}
