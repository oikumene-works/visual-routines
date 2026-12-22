package io.github.ewoc2026.visualroutines

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.TimeZone
import java.util.UUID

/** Existing first-opt-in fixtures must not silently switch a test routine to a different period. */
internal suspend fun HistoryStore.enable(id: String, keepDays: Int?): Boolean {
    val records = load()?.records(id) ?: return false
    if (records.policy != null && records.policy.keepDays != keepDays) return false
    return change(records.plan(HistoryAction.Enable(keepDays), clock.today())) == HistoryOutcome.Applied
}

internal suspend fun HistoryStore.pause(id: String): Boolean {
    val records = load()?.records(id) ?: return false
    return !records.enabled || change(records.plan(HistoryAction.Pause, clock.today())) == HistoryOutcome.Applied
}

/** Only the injected clock moves. Neither Android nor the test JVM's global zone is changed. */
internal class TestHistoryClock(
    var instant: Instant = Instant.parse("2024-01-31T12:00:00Z"),
    var zone: TimeZone = TimeZone.getTimeZone("UTC"),
) : HistoryClock {
    override fun today() = HistoryDay.local(instant.toEpochMilli(), zone)

    fun on(date: String) {
        instant = LocalDate.parse(date).atTime(12, 0).toInstant(ZoneOffset.UTC)
    }
}

/** Stable across generation order, overlapping ranges and calendar test runs. Zero creates a gap. */
internal fun syntheticHistory(
    routineId: String,
    from: LocalDate = LocalDate.of(2023, 1, 1),
    until: LocalDate = LocalDate.of(2025, 1, 1),
    runsOn: (LocalDate) -> Int,
): List<Completion> = buildList {
    var date = from
    while (date < until) {
        repeat(runsOn(date)) { index ->
            val id = UUID.nameUUIDFromBytes("$routineId/$date/$index".encodeToByteArray())
            add(Completion(id.toString(), routineId, HistoryDay(date.toEpochDay().toInt())))
        }
        date = date.plusDays(1)
    }
}
