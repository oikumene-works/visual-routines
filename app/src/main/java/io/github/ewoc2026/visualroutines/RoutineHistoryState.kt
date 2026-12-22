package io.github.ewoc2026.visualroutines

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** A change belongs to one visit and the exact records displayed when the user chose it. */
internal sealed interface HistoryPage {
    class Overview(val notice: HistoryNotice? = null) : HistoryPage
    class Picker(val days: Int?) : HistoryPage
    class Confirm(val change: HistoryChange, val justPaused: Boolean = false) : HistoryPage
    class Problem(val change: HistoryChange, val uncertain: Boolean) : HistoryPage
}

internal enum class HistoryNotice { Enabled, ChangedPeriod, Deleted, ChangedElsewhere }
internal enum class HistoryEntry { Hidden, Plain, WithCompletions }

/** Returning from a routine restores the original day, even after browsing other months there. */
internal class SharedHistoryState(val clock: HistoryClock) {
    var position by mutableStateOf<CalendarPosition?>(null)
        private set
    var day by mutableStateOf<HistoryDay?>(null)
        private set

    fun browse(month: CalendarPosition) {
        position = month
    }

    fun openDay(date: HistoryDay) {
        position = CalendarPosition(HistoryMonth.containing(date), date)
        day = date
    }

    fun closeDay() {
        day = null
    }
}

/** The ViewModel retains this visit across configuration changes. A new process starts with a fresh read. */
internal class RoutineHistoryState(
    val id: String,
    private val app: VisualRoutinesState,
    val clock: HistoryClock,
    val fromDay: SharedHistoryState? = null,
) {
    var page by mutableStateOf<HistoryPage>(HistoryPage.Overview())
        private set
    var records by mutableStateOf<RoutineRecords?>(null)
        private set

    // Null follows today's local date. An arrow deliberately leaves the new month unselected.
    var calendar by mutableStateOf(fromDay?.position)
        private set

    fun browse(position: CalendarPosition?) {
        if (active() && page is HistoryPage.Overview && !busy) calendar = position
    }

    val editable get() = app.homeSettings.allowRoutineEditing
    val busy get() = app.progressBusy

    private fun active() = (app.screen as? AppScreen.History)?.view === this
    private fun mayEdit() = active() && !busy && editable

    fun refresh() {
        if (!active()) return
        app.runHistoryCommand(this) {
            records = app.progress.refreshHistory()?.records(id)
            page = HistoryPage.Overview()
        }
    }

    /** Keep an open picker and its selection. A confirmation belongs to the old entries. */
    fun afterExpiry(snapshot: HistorySnapshot?) {
        val current = snapshot?.records(id)
        if (current == records) return
        records = current
        if (page is HistoryPage.Confirm || current == null) {
            page = HistoryPage.Overview(HistoryNotice.ChangedElsewhere)
        }
    }

    /** Permission loss cancels any unconfirmed mutation, even when the previous page is restored. */
    fun cancelEditing() {
        if (page is HistoryPage.Problem) refresh() else page = HistoryPage.Overview()
    }

    fun back() {
        if (!active() || busy) return
        when (page) {
            is HistoryPage.Overview -> app.leaveHistory(this)
            is HistoryPage.Problem -> refresh()
            else -> page = HistoryPage.Overview()
        }
    }

    fun choosePeriod() {
        if (!mayEdit() || page !is HistoryPage.Overview) return
        val current = records ?: return
        page = HistoryPage.Picker(current.suggestedDays)
    }

    fun select(days: Int?) {
        if (!mayEdit() || page !is HistoryPage.Picker || days !in periods) return
        page = HistoryPage.Picker(days)
    }

    fun savePeriod(selection: HistoryPage.Picker) {
        if (!mayEdit() || page !== selection) return
        val current = records ?: return
        if (current.enabled && current.policy?.keepDays == selection.days) {
            page = HistoryPage.Overview()
            return
        }
        val change = current.plan(HistoryAction.Enable(selection.days), clock.today())
        if (change.needsConfirmation) page = HistoryPage.Confirm(change) else submit(change)
    }

    fun pause() {
        if (!mayEdit() || page !is HistoryPage.Overview) return
        val current = records?.takeIf { it.enabled } ?: return
        submit(current.plan(HistoryAction.Pause, clock.today()))
    }

    fun requestDeletion() {
        if (!mayEdit() || page !is HistoryPage.Overview) return
        val current = records ?: return
        val today = clock.today()
        if (current.counts(today).any) page = HistoryPage.Confirm(current.plan(HistoryAction.Delete, today))
    }

    fun confirm(question: HistoryPage.Confirm) {
        if (mayEdit() && page === question) submit(question.change)
    }

    fun resolve(problem: HistoryPage.Problem) {
        if (page !== problem || !active() || busy || (!problem.uncertain && !editable)) return
        submit(problem.change, checkOnly = problem.uncertain)
    }

    private fun submit(change: HistoryChange, checkOnly: Boolean = false) {
        app.runHistoryCommand(this) {
            if (!checkOnly && !editable) return@runHistoryCommand
            val result = app.applyHistoryChange(change, checkOnly)
            if (result == HistoryOutcome.Applied || result == HistoryOutcome.Stale) {
                records = app.progress.refreshHistory()?.records(id)
            }
            page = when {
                !editable -> HistoryPage.Overview()
                result == HistoryOutcome.Unverified -> HistoryPage.Problem(change, uncertain = true)
                result == HistoryOutcome.Unchanged -> HistoryPage.Problem(change, uncertain = false)
                result == HistoryOutcome.Stale -> HistoryPage.Overview(HistoryNotice.ChangedElsewhere)
                else -> success(change)
            }
        }
    }

    private fun success(change: HistoryChange): HistoryPage {
        val current = records ?: return HistoryPage.Overview()
        if (current != change.after) return HistoryPage.Overview(HistoryNotice.ChangedElsewhere)
        return when (change.action) {
            HistoryAction.Delete -> {
                calendar = null
                HistoryPage.Overview(HistoryNotice.Deleted)
            }
            HistoryAction.Pause -> {
                // Turning recording off has already committed. Back from this question keeps the entries.
                val today = clock.today()
                if (current.counts(today).any) {
                    HistoryPage.Confirm(current.plan(HistoryAction.Delete, today), justPaused = true)
                } else HistoryPage.Overview()
            }
            is HistoryAction.Enable -> HistoryPage.Overview(
                if (change.before.enabled) HistoryNotice.ChangedPeriod else HistoryNotice.Enabled,
            )
        }
    }

    companion object {
        val periods = listOf(30, 90, 365, null)
    }
}
