package io.github.ewoc2026.visualroutines

import java.util.UUID
import kotlinx.serialization.Serializable

/** Bind the confirmation to raw identities and to the visible counts on the reviewed date. */
internal data class RoutineDeletionHistory(val records: RoutineRecords, val counts: HistoryCounts)

internal fun HistorySnapshot.forDeletion(id: String, today: HistoryDay): RoutineDeletionHistory? {
    val target = requireNotNull(records(id))
    return if (target.policy == null) null else RoutineDeletionHistory(target, target.counts(today))
}

internal fun RoutineCatalog.verifiesPersonal(target: Routine) =
    userRoutineLoadError == null && !userRoutineDocumentMissing && target.id in userRoutineIds &&
        routines.singleOrNull { it.id == target.id } == target

/** Keep receipts until filtering: a recorded completion may still have a matching cleanup request. */
internal data class RoutineRecords(
    val id: String,
    val policy: RecordingPolicy?,
    val recorded: List<Completion>,
    val staged: List<Completion>,
) {
    val enabled get() = policy?.enabled == true
    val suggestedDays get() = if (policy == null) 90 else policy.keepDays

    fun counts(today: HistoryDay): HistoryCounts {
        val known = recorded.mapTo(mutableSetOf()) { it.id }
        return HistoryCounts(
            recorded.count { policy?.retains(it.date, today) == true },
            staged.count { it.id !in known && policy?.retains(it.date, today) == true },
        )
    }

    /** Apply both cutoffs so extending a period cannot revive dates awaiting automatic cleanup. */
    fun plan(action: HistoryAction, today: HistoryDay): HistoryChange {
        val after = when (action) {
            HistoryAction.Pause -> copy(policy = requireNotNull(policy).copy(enabled = false))
            HistoryAction.Delete -> copy(recorded = emptyList(), staged = emptyList())
            is HistoryAction.Enable -> {
                val next = RecordingPolicy(id, true, action.days, policy?.since ?: today)
                fun keep(entry: Completion) = policy?.retains(entry.date, today) == true && next.retains(entry.date, today)
                copy(policy = next, recorded = recorded.filter(::keep), staged = staged.filter(::keep))
            }
        }
        val visible = counts(today)
        val kept = after.counts(today)
        val removed = HistoryCounts(visible.recorded - kept.recorded, visible.pending - kept.pending)
        return HistoryChange(this, action, after, removed)
    }
}

internal data class HistoryCounts(val recorded: Int, val pending: Int) {
    val any get() = recorded > 0 || pending > 0
}

internal sealed interface HistoryAction {
    data class Enable(val days: Int?) : HistoryAction
    data object Pause : HistoryAction
    data object Delete : HistoryAction
}

/** Compare identities as well as counts on confirmation, retry and read-only verification. */
internal data class HistoryChange(
    val before: RoutineRecords,
    val action: HistoryAction,
    val after: RoutineRecords,
    val removed: HistoryCounts,
) {
    val needsConfirmation get() = action == HistoryAction.Delete || removed.any
}

internal enum class HistoryOutcome { Applied, Unchanged, Unverified, Stale }

/**
 * A replacement of history.json is the commit point when both documents must change.
 * Before it, the old policy and receipts are authoritative. Afterwards, use the new policy
 * and keep just the specified receipts for this routine. No other routine is touched.
 */
@Serializable
internal data class PreparedHistoryChange(
    val previous: String?,
    val replacement: String,
    val policy: RecordingPolicy,
    val keptRequests: List<String>,
) {
    init {
        require(UUID.fromString(replacement).toString() == replacement && previous != replacement)
        require(keptRequests.distinct().size == keptRequests.size)
    }

    fun resolve(source: RecordingFile, committed: String?): RecordingFile {
        val original = source.copy(prepared = null)
        if (committed == previous) return original
        require(committed == replacement)
        val ids = keptRequests.toSet()
        val retained = source.staged.filter { it.routineId != policy.routineId || it.id in ids }
        require(retained.count { it.routineId == policy.routineId } == ids.size)
        return original.withPolicy(policy).copy(staged = retained)
    }
}
