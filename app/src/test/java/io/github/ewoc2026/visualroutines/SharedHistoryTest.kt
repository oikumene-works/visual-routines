package io.github.ewoc2026.visualroutines

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class SharedHistoryTest {
    private val today = HistoryDay.of(2024, 3, 1)
    private val leap = HistoryDay.of(2024, 2, 29)
    private val first = HistoryDay.of(2023, 12, 1)
    private val unlimited = RecordingPolicy("first", false, null, first)
    private val timed = RecordingPolicy("second", true, 2, first)
    private val settings = RecordingFile(1, listOf(unlimited, timed), emptyList())

    @Test fun monthlyAndDailyTotalsMatchEachRoutineAcrossRetentionBoundariesAndGaps() {
        val records = listOf(unlimited, timed).flatMap { policy ->
            syntheticHistory(policy.routineId, LocalDate.of(2023, 12, 1), LocalDate.of(2024, 3, 2)) {
                when (it.toString()) {
                    "2023-12-01", "2024-02-28", "2024-03-01" -> 1
                    "2024-02-29" -> 2
                    else -> 0
                }
            }
        }
        // One already committed receipt and one genuinely pending run in an otherwise empty month.
        val pending = syntheticHistory("first", LocalDate.of(2024, 1, 1), LocalDate.of(2024, 1, 2)) { 1 }
        val snapshot = HistorySnapshot(settings.copy(staged = pending + records.last()), HistoryFile(1, records))
        val shared = requireNotNull(snapshot.sharedHistory(today))
        assertEquals(mapOf("first" to 2, "second" to 2), shared.counts(leap))
        assertFalse(shared.showGuidance(true))
        val feb = shared.Month(HistoryMonth(2024, 2))
        assertEquals(2, feb.routines)
        assertEquals(5, feb.total)
        assertEquals(4, feb.count(leap))
        assertEquals(1, feb.count(HistoryDay.of(2024, 2, 28)))
        val jan = shared.Month(feb.month.previous())
        assertEquals(0, jan.total)
        assertTrue(jan.hasPrevious && jan.hasNext)
        val december = shared.Month(jan.month.previous())
        assertFalse(december.hasPrevious)
        assertEquals(1, december.total)
        assertEquals(1, december.routines)
        for (now in listOf(today, HistoryDay.of(2024, 3, 2))) {
            val current = requireNotNull(snapshot.sharedHistory(now))
            for (month in listOf(feb.month, HistoryMonth.containing(now))) {
                val expected = settings.policies.sumOf { snapshot.routine(it.routineId)!!.month(month.year, month.month, now).total }
                assertEquals(expected, current.Month(month).total)
            }
        }
    }

    @Test fun unreadableIsDistinctFromEmptyAndGuidanceNeedsAllThreeConditions() {
        val empty = HistoryFile(1, emptyList())
        val paused = settings.copy(policies = listOf(unlimited))
        assertNull(HistorySnapshot(paused, null).sharedHistory(today))
        assertFalse(HistorySnapshot(settings, empty).sharedHistory(today)!!.showGuidance(true))
        val off = HistorySnapshot(paused, empty).sharedHistory(today)!!
        assertFalse(off.showGuidance(false))
        assertTrue(off.showGuidance(true))
        val records = syntheticHistory("first", LocalDate.of(2023, 12, 1), LocalDate.of(2023, 12, 2)) { 1 }
        val old = HistorySnapshot(paused, HistoryFile(1, records)).sharedHistory(today)!!
        assertEquals(0, old.Month(null).total)
        assertFalse(old.showGuidance(true))
    }

    @Test fun localAlphabetAndStableIdsKeepSameNamedAndUnknownRoutinesSeparate() {
        val names = listOf("Öiset", "Åland", "Äiti", "Zebra", "Aurinko", "Aurinko")
        val routines = names.mapIndexed { i, name -> Routine("r$i", name, emptyList()) }.reversed()
        val counts = (0..6).associate { "r$it" to it + 1 }
        val finnish = counts.dayRows(routines, "fi")
        assertEquals(listOf("r4", "r5", "r3", "r1", "r2", "r0", "r6"), finnish.map { it.id })
        assertNull(finnish.last().name)
        assertEquals(7, finnish.last().count)
        assertEquals("Zebra", counts.dayRows(routines, "en").last { it.name != null }.name)
    }
}
