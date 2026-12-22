package io.github.ewoc2026.visualroutines

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.util.TimeZone
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class RoutineHistoryTest {
    private val clock = TestHistoryClock()
    private val first = HistoryDay.of(2023, 1, 1)
    private val daily = RecordingPolicy("daily", true, null, first)
    private val sparse = RecordingPolicy("sparse", true, null, first)

    @Test fun twoYearsAreRepeatableAndSeparateDatesFromCountsForEveryMonth() = runBlocking {
        val frequent = syntheticHistory(daily.routineId) { if (it.dayOfMonth == 1) 3 else 1 }
        val weekly = syntheticHistory(sparse.routineId) { if (it.dayOfWeek.value == 1) 1 else 0 }
        assertEquals(731 + 48, frequent.size)
        assertEquals(105, weekly.size)
        assertEquals(frequent, syntheticHistory("daily") { if (it.dayOfMonth == 1) 3 else 1 })
        val entries = frequent + weekly
        assertEquals(entries.size, entries.distinctBy { it.id }.size)
        val settings = RecordingAtomicDocumentBackend(
            Json.encodeToString(RecordingFile(1, listOf(daily, sparse), emptyList())).encodeToByteArray(),
        )
        val history = RecordingAtomicDocumentBackend(Json.encodeToString(HistoryFile(1, entries)).encodeToByteArray())
        val store = HistoryStore(AtomicDocumentIo(settings), AtomicDocumentIo(history), clock)
        val data = requireNotNull(store.load())
        val dailyRuns = requireNotNull(data.routine("daily"))
        val weeklyRuns = requireNotNull(data.routine("sparse"))
        clock.on("2025-01-01")
        for (i in 0L..23L) {
            val month = YearMonth.of(2023, 1).plusMonths(i)
            val summary = dailyRuns.month(month.year, month.monthValue, clock.today())
            assertEquals(month.lengthOfMonth() + 2, summary.total)
            assertEquals(month.lengthOfMonth(), summary.byDate.size)
            assertEquals(3, summary.byDate[HistoryDay.of(month.year, month.monthValue, 1)])
            assertEquals(731, summary.consecutiveDays)
            assertFalse(summary.atLeast)
            val mondays = (1..month.lengthOfMonth()).count { month.atDay(it).dayOfWeek.value == 1 }
            val occasional = weeklyRuns.month(month.year, month.monthValue, clock.today())
            assertEquals(mondays, occasional.total)
            assertEquals(0, occasional.consecutiveDays)
        }
        assertEquals(0, dailyRuns.month(2025, 1, clock.today()).total)
        assertEquals(0, history.commitCount)
    }

    @Test fun localDatesSurviveBothClockChangesTravelAndLeapDay() {
        clock.zone = TimeZone.getTimeZone("Europe/Helsinki")
        val dates = listOf(
            "2023-12-31T21:59:59Z" to "2023-12-31", "2023-12-31T22:00:00Z" to "2024-01-01",
            "2024-02-28T22:00:00Z" to "2024-02-29", "2024-02-29T22:00:00Z" to "2024-03-01",
            "2024-03-30T22:00:00Z" to "2024-03-31", "2024-03-31T21:00:00Z" to "2024-04-01",
            "2024-10-26T21:00:00Z" to "2024-10-27", "2024-10-27T21:59:59Z" to "2024-10-27",
            "2024-10-27T22:00:00Z" to "2024-10-28",
        )
        for ((instant, local) in dates) {
            clock.instant = Instant.parse(instant)
            assertEquals(local, LocalDate.parse(local).toEpochDay().toInt(), clock.today().epochDay)
        }
        val finished = clock.today()
        clock.zone = TimeZone.getTimeZone("America/New_York")
        assertEquals(HistoryDay.of(2024, 10, 27), clock.today())
        assertEquals(HistoryDay.of(2024, 10, 28), finished)
        assertThrows(IllegalArgumentException::class.java) { HistoryDay.of(2023, 2, 29) }
    }

    @Test fun retainedStreakIsALowerBoundOnlyWhenTheStartCanHaveExpired() {
        val entries = syntheticHistory("daily", LocalDate.of(2024, 3, 31), LocalDate.of(2024, 5, 1)) { 2 }
        clock.on("2024-05-01")
        val limited = daily.copy(keepDays = 30, enabled = false)
        val summary = RoutineHistory(limited, entries).month(2024, 4, clock.today())
        assertEquals(58, summary.total)
        assertEquals(29, summary.consecutiveDays)
        assertTrue(summary.atLeast)
        val known = limited.copy(since = HistoryDay.of(2024, 4, 2))
        assertFalse(RoutineHistory(known, entries.drop(4)).month(2024, 4, clock.today()).atLeast)
        clock.on("2024-05-02")
        assertEquals(0, RoutineHistory(limited, entries).month(2024, 4, clock.today()).consecutiveDays)
    }
}
