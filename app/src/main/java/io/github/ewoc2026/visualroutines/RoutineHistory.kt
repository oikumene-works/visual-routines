package io.github.ewoc2026.visualroutines

import java.util.GregorianCalendar
import java.util.TimeZone
import java.util.UUID
import kotlinx.serialization.Serializable

/** Calendar arithmetic on local dates, independent of the length of a day or later zone changes. */
@Serializable
@JvmInline
internal value class HistoryDay(val epochDay: Int) : Comparable<HistoryDay> {
    init {
        require(epochDay in -719162..2932896) // Gregorian years 1 through 9999.
    }

    override fun compareTo(other: HistoryDay) = epochDay.compareTo(other.epochDay)

    /** UTC represents the recorded date's fields even after a device time zone change. */
    fun calendar() = utcCalendar().apply { timeInMillis = epochDay * MILLIS_PER_DAY }

    companion object {
        private const val MILLIS_PER_DAY = 86_400_000L

        private fun utcCalendar() = GregorianCalendar(TimeZone.getTimeZone("UTC")).apply {
            gregorianChange = java.util.Date(Long.MIN_VALUE)
            isLenient = false
        }

        fun local(millis: Long, zone: TimeZone): HistoryDay {
            val local = millis + zone.getOffset(millis)
            return HistoryDay(kotlin.math.floor(local.toDouble() / MILLIS_PER_DAY).toInt())
        }

        /** GregorianCalendar also works on API 23. UTC here represents calendar fields, not an instant of completion. */
        fun of(year: Int, month: Int, day: Int): HistoryDay {
            val calendar = utcCalendar().apply {
                clear()
                set(year, month - 1, day)
            }
            return HistoryDay((calendar.timeInMillis / MILLIS_PER_DAY).toInt())
        }
    }
}

/** Read the current zone at each finish, even if the app stayed open during travel. */
internal fun interface HistoryClock {
    fun today(): HistoryDay

    companion object {
        val Device = HistoryClock { HistoryDay.local(System.currentTimeMillis(), TimeZone.getDefault()) }
    }
}

/** A null limit means keep until deleted. Absence of a policy means the user has never opted in. */
@Serializable
internal data class RecordingPolicy(
    val routineId: String,
    val enabled: Boolean,
    val keepDays: Int?,
    val since: HistoryDay,
) {
    init {
        require(routineId.isNotBlank())
        require(keepDays == null || keepDays > 0)
    }

    fun retains(day: HistoryDay, today: HistoryDay) =
        keepDays == null || today.epochDay - day.epochDay < keepDays
}

/** The saved run UUID becomes the immutable completion ID. No step marks, text or timestamps leave progress. */
@Serializable
internal data class Completion(val id: String, val routineId: String, val date: HistoryDay) {
    init {
        require(UUID.fromString(id).toString() == id && routineId.isNotBlank())
    }
}

/** Result of this visit only. Recreating a screen never submits a recording request. */
internal sealed interface RecordingFinish {
    data object Off : RecordingFinish
    data object Unsaved : RecordingFinish
    data object Declined : RecordingFinish
    // Keep the last mark and its date for this visit. A failed read is not a request to record.
    class Unavailable(val run: OpenRun, val finalSession: ActiveSession, val day: HistoryDay) : RecordingFinish
    data object Saving : RecordingFinish
    data class Attempt(
        val entry: Completion,
        val result: RecordingResult,
        val preserved: Boolean,
        val attempt: Int,
    ) : RecordingFinish {
        val atRisk get() = !preserved && (result == RecordingResult.NotSaved || result == RecordingResult.Uncertain)
    }
}

internal fun RecordingFinish?.needsAttention() = this == RecordingFinish.Saving || this is RecordingFinish.Unavailable ||
    (this is RecordingFinish.Attempt && result != RecordingResult.Recorded && result != RecordingResult.Expired)

internal data class RecordedMonth(
    val byDate: Map<HistoryDay, Int>,
    val oldest: HistoryDay?,
    val lastRecorded: HistoryDay?,
    val consecutiveDays: Int,
    val atLeast: Boolean,
) {
    val total get() = byDate.values.sum()
}

/** Counts come solely from verified entries. The current streak is independent of the browsed month. */
internal class RoutineHistory(val policy: RecordingPolicy?, private val entries: List<Completion>) {
    fun month(year: Int, month: Int, today: HistoryDay): RecordedMonth {
        val first = HistoryDay.of(year, month, 1)
        val next = when {
            month < 12 -> HistoryDay.of(year, month + 1, 1)
            year < 9999 -> HistoryDay.of(year + 1, 1, 1)
            else -> null
        }
        val dates = entries.asSequence()
            .filter { policy != null && it.routineId == policy.routineId && policy.retains(it.date, today) }
            .groupingBy { it.date }.eachCount()
        val days = dates.keys.mapTo(mutableSetOf()) { it.epochDay }
        var cursor = today.epochDay
        if (cursor !in days) cursor--
        var length = 0
        while (cursor in days) {
            length++
            cursor--
        }
        val limit = policy?.keepDays
        val atLeast = length > 0 && limit != null && cursor >= policy.since.epochDay &&
            today.epochDay - cursor >= limit
        val counts = dates.filterKeys { it >= first && (next == null || it < next) }
        return RecordedMonth(counts, dates.keys.minOrNull(), dates.keys.maxOrNull(), length, atLeast)
    }
}
