package io.github.ewoc2026.visualroutines

import java.text.Collator
import java.util.Locale

/** Group once per snapshot and local day. Staged receipts never contribute to either total. */
internal fun HistorySnapshot.sharedHistory(today: HistoryDay): SharedHistory? {
    val entries = history?.recorded ?: return null
    val policies = recording.policies.associateBy { it.routineId }
    val dates = mutableMapOf<HistoryDay, MutableMap<String, Int>>()
    for (entry in entries) {
        if (policies[entry.routineId]?.retains(entry.date, today) != true) continue
        val counts = dates.getOrPut(entry.date) { mutableMapOf() }
        counts[entry.routineId] = (counts[entry.routineId] ?: 0) + 1
    }
    return SharedHistory(today, dates, recording.policies.any { it.enabled })
}

internal class SharedHistory(
    val today: HistoryDay,
    private val dates: Map<HistoryDay, Map<String, Int>>,
    private val recording: Boolean,
) {
    fun showGuidance(editable: Boolean) = editable && !recording && dates.isEmpty()

    fun counts(date: HistoryDay) = dates[date].orEmpty()

    inner class Month(requested: HistoryMonth?) : HistoryCalendar(today, requested, dates.keys.minOrNull()) {
        private val entries = (1..month.length).map { counts(month.day(it)) }
        val routines = entries.flatMapTo(mutableSetOf()) { it.keys }.size
        val total = entries.sumOf { it.values.sum() }
        override fun count(day: HistoryDay) = counts(day).values.sum()
    }
}

/** A temporarily missing catalog name must not hide a saved run or open a different routine. */
internal data class SharedDayRow(val id: String, val name: String?, val count: Int)

internal fun Map<String, Int>.dayRows(routines: List<Routine>, language: String): List<SharedDayRow> {
    val names = routines.associate { it.id to it.name }
    val order = Collator.getInstance(Locale.forLanguageTag(language)).apply { strength = Collator.SECONDARY }
    return map { (id, count) -> SharedDayRow(id, names[id], count) }
        .sortedWith(compareBy<SharedDayRow, String?>(nullsLast(order)) { it.name }.thenBy { it.id })
}
