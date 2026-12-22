package io.github.ewoc2026.visualroutines

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** A notice belongs to one return to Home. Its lifetime follows the accessibility timeout. */
internal sealed interface PendingNotice {
    class Finish(val name: String) : PendingNotice
    class Deferred(val count: Int) : PendingNotice
    class Deleted(val routineId: String?, val count: Int) : PendingNotice
}

internal sealed interface PendingPage {
    class Scope(val deleting: Boolean = false) : PendingPage
    class Summary(val batch: PendingBatch) : PendingPage
    class Selector(val batch: PendingBatch, val from: PendingPage) : PendingPage {
        val deleting = (from as? Scope)?.deleting == true
        var selected by mutableStateOf<String?>(null)
            internal set
    }
    class Confirm(val batch: PendingBatch, val from: PendingPage) : PendingPage
    class Result(val batch: PendingBatch, val remaining: PendingBatch?) : PendingPage
    class Unknown(val batch: PendingBatch, val deleting: Boolean) : PendingPage
    class DeleteFailed(val batch: PendingBatch) : PendingPage
    data object Changed : PendingPage
}

/** A visit owns its selection and result. Recreating the composition never starts an operation. */
internal class PendingState(
    private val app: VisualRoutinesState,
    private val initial: PendingBatch,
    val clock: HistoryClock,
) {
    private val root = if (initial.groups.size == 1) {
        PendingPage.Summary(initial.single(initial.groups.keys.single()))
    } else PendingPage.Scope()

    var page by mutableStateOf<PendingPage>(root)
        private set
    private var previousSelector: PendingPage.Selector? = null
    val busy get() = app.progressBusy
    val editable get() = app.homeSettings.allowRoutineEditing
    val routines get() = app.routines
    val names get() = app.personalNames
    val atRoot get() = page === root
    val initialCount get() = initial.count

    private fun current(source: PendingPage) = !busy && page === source &&
        (app.screen as? AppScreen.Pending)?.view === this

    fun back() {
        val from = page
        if (!current(from)) return
        when {
            from is PendingPage.Result -> app.leavePending(this,
                from.remaining?.let { PendingNotice.Deferred(it.count) })
            from === root || from is PendingPage.Unknown || from is PendingPage.DeleteFailed ||
                from is PendingPage.Changed -> app.leavePending(this)
            from is PendingPage.Confirm -> page = from.from
            from is PendingPage.Selector -> {
                previousSelector = from
                page = from.from
            }
            else -> page = root
        }
    }

    fun all(from: PendingPage.Scope) {
        if (!current(from)) return
        if (initial.groups.keys.any(app::redirectMatchingName)) return
        if (!from.deleting) page = PendingPage.Summary(initial)
        else if (editable) page = PendingPage.Confirm(initial, from)
    }

    fun choose(from: PendingPage) {
        if (!current(from)) return
        val batch = when (from) {
            is PendingPage.Scope -> if (!from.deleting || editable) initial else return
            is PendingPage.Result -> from.remaining ?: return
            else -> return
        }
        if (batch.groups.size > 1) {
            page = previousSelector?.takeIf { it.from === from } ?: PendingPage.Selector(batch, from)
        }
    }

    fun select(from: PendingPage.Selector, id: String) {
        if (!current(from) || id !in from.batch.groups || app.redirectMatchingName(id)) return
        if (!from.deleting) from.selected = id
        else if (editable) page = PendingPage.Confirm(from.batch.single(id), from)
    }

    fun requestDeletion(from: PendingPage) {
        if (!current(from) || !atRoot || !editable) return
        page = if (from is PendingPage.Summary) PendingPage.Confirm(from.batch, from)
            else PendingPage.Scope(deleting = true)
    }

    fun cancelEditing() {
        val from = page
        if (from is PendingPage.Confirm || from is PendingPage.Scope && from.deleting ||
            from is PendingPage.Selector && from.deleting) page = root
    }

    /** Invalidate an old preview on expiry, including when a day rolls over with the screen open. */
    fun refreshDate(today: HistoryDay) {
        if (current(page)) afterExpiry(app.progress.historySnapshot, today)
    }

    fun afterExpiry(snapshot: HistorySnapshot?, today: HistoryDay = clock.today()) {
        val from = page
        if (from is PendingPage.Unknown || from is PendingPage.Changed) return
        val expected = when (from) {
            is PendingPage.Result -> from.remaining ?: return
            is PendingPage.Selector -> from.batch
            is PendingPage.DeleteFailed -> from.batch
            else -> initial
        }
        val visible = snapshot?.pending(today)?.toSet() ?: return
        if (!visible.containsAll(expected.entries)) page = PendingPage.Changed
    }

    fun start(from: PendingPage) {
        if (!current(from)) return
        val batch = when (from) {
            is PendingPage.Summary -> from.batch
            is PendingPage.Selector -> if (from.deleting) return else from.batch.single(from.selected ?: return)
            is PendingPage.Result -> from.remaining ?: return
            else -> return
        }
        if (batch.groups.keys.any(app::redirectMatchingName)) return
        app.runPendingCommand(this) {
            previousSelector = null
            val pending = app.progress.refreshHistory()?.pending(clock.today())
            when {
                pending == null -> page = PendingPage.Unknown(batch, deleting = false)
                !batch.matches(pending) -> page = PendingPage.Changed
                else -> {
                    app.progress.retryPending(batch)
                    checkRecording(batch)
                }
            }
        }
    }

    private suspend fun checkRecording(batch: PendingBatch) {
        val snapshot = app.progress.refreshHistory()
        if (snapshot?.history == null) {
            page = PendingPage.Unknown(batch, deleting = false)
            return
        }
        val pending = batch.remaining(snapshot, clock.today())
        page = if (pending == null) PendingPage.Changed else PendingPage.Result(
            batch, pending.takeIf { it.isNotEmpty() }?.let { PendingBatch(it, batch.routineId) },
        )
    }

    fun delete(from: PendingPage) {
        if (!current(from) || !editable) return
        val batch = when (from) {
            is PendingPage.Confirm -> from.batch
            is PendingPage.DeleteFailed -> from.batch
            else -> return
        }
        app.runPendingCommand(this) {
            if (editable) deletionResult(batch, app.deletePending(batch))
        }
    }

    fun check(from: PendingPage.Unknown) {
        if (!current(from)) return
        app.runPendingCommand(this) {
            if (from.deleting) {
                val snapshot = app.progress.refreshHistory()
                deletionResult(from.batch, from.batch.deletionOutcome(snapshot, clock.today()))
            } else checkRecording(from.batch)
        }
    }

    private fun deletionResult(batch: PendingBatch, result: HistoryOutcome) {
        when (result) {
            HistoryOutcome.Applied -> app.leavePending(this, PendingNotice.Deleted(batch.routineId, batch.count))
            HistoryOutcome.Unchanged -> page = PendingPage.DeleteFailed(batch)
            HistoryOutcome.Unverified -> page = PendingPage.Unknown(batch, deleting = true)
            HistoryOutcome.Stale -> page = PendingPage.Changed
        }
    }
}
