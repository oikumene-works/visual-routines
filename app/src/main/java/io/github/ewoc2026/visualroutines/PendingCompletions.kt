package io.github.ewoc2026.visualroutines

/** The IDs and dates shown to the user travel with the action, even after a partial result. */
internal class PendingBatch(val entries: List<Completion>, val routineId: String? = null) {
    val groups = entries.groupBy { it.routineId }
    val count get() = entries.size

    init {
        require(entries.isNotEmpty() && entries.distinctBy { it.id }.size == entries.size)
        require(routineId == null || groups.keys == setOf(routineId))
    }

    fun single(id: String) = PendingBatch(groups.getValue(id), id)

    /** Never extend an approved scope to new arrivals, even if a routine's total stayed the same. */
    fun matches(pending: List<Completion>) =
        pending.filter { routineId == null || it.routineId == routineId }.toSet() == entries.toSet()

    /** Every reported success or pending item must match a fresh, retained record. */
    fun remaining(snapshot: HistorySnapshot, today: HistoryDay): List<Completion>? {
        val known = snapshot.history?.recorded?.toSet() ?: return null
        val pending = snapshot.pending(today)!!.toSet()
        val policies = snapshot.recording.policies.associateBy { it.routineId }
        if (entries.any { it !in pending && (it !in known || policies[it.routineId]?.retains(it.date, today) != true) }) {
            return null
        }
        return entries.filter { it in pending }
    }

    /** Missing from the visible count alone cannot establish deletion. Check both raw documents. */
    fun deletionOutcome(snapshot: HistorySnapshot?, today: HistoryDay): HistoryOutcome {
        val history = snapshot?.history ?: return HistoryOutcome.Unverified
        val ids = entries.mapTo(mutableSetOf()) { it.id }
        return when {
            history.recorded.any { it.id in ids } -> HistoryOutcome.Stale
            snapshot.recording.staged.none { it.id in ids } -> HistoryOutcome.Applied
            matches(snapshot.pending(today)!!) -> HistoryOutcome.Unchanged
            else -> HistoryOutcome.Stale
        }
    }
}
