package io.github.ewoc2026.visualroutines

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

@Composable
internal fun PendingHomeEntry(state: VisualRoutinesState, returning: Boolean = false) {
    val snapshot = state.progress.historySnapshot ?: return
    if (snapshot.recording.staged.isEmpty() || snapshot.history == null) return
    val today = historyToday(state.historyClock ?: return)
    val count = remember(snapshot, today) { snapshot.pending(today)?.size ?: 0 }
    if (count > 0) HistoryButton(stringResource(R.string.history_pending, count), !state.progressBusy, state::openPending,
        returning = returning)
}

@Composable
private fun routineName(routines: List<Routine>, id: String): String =
    routines.find { it.id == id }?.name ?: stringResource(R.string.pending_unavailable_name)

@Composable
internal fun pendingFeedback(routines: List<Routine>, notice: PendingNotice): String = when (notice) {
    is PendingNotice.Finish -> stringResource(R.string.pending_on_home, notice.name)
    is PendingNotice.Deferred -> pluralStringResource(R.plurals.pending_preservation, notice.count)
    is PendingNotice.Deleted -> if (notice.routineId == null) {
        stringResource(R.string.pending_deleted_all, notice.count)
    } else pluralStringResource(R.plurals.pending_deleted_selected, notice.count,
        routineName(routines, notice.routineId), notice.count)
}

private val feedback = Modifier.semantics { liveRegion = LiveRegionMode.Polite }

@Composable
private fun PendingState.title(batch: PendingBatch): String =
    batch.routineId?.let { routineName(routines, it) } ?: stringResource(R.string.pending_all)

@Composable
internal fun PendingScreen(view: PendingState) {
    val page = view.page
    val previous = previousPage(page)
    val today = historyToday(view.clock)
    LaunchedEffect(page, today, view.busy) { view.refreshDate(today) }

    // Preserve the partial result's position while the user visits its shared chooser.
    val result = (page as? PendingPage.Selector)?.from as? PendingPage.Result ?: page as? PendingPage.Result
    val resultScroll = key(result) { rememberScrollState() }
    var slow by remember(page, view.busy) { mutableStateOf(false) }
    if (view.busy) LaunchedEffect(page) { delay(500); slow = true }
    key(page) {
        when {
            slow -> {
                val message = when (page) {
                    is PendingPage.Confirm -> pluralStringResource(R.plurals.pending_deleting, page.batch.count)
                    is PendingPage.DeleteFailed -> pluralStringResource(R.plurals.pending_deleting, page.batch.count)
                    is PendingPage.Summary -> recordingProgress(page.batch.count)
                    is PendingPage.Result -> recordingProgress(page.remaining?.count ?: 0)
                    is PendingPage.Selector -> recordingProgress(page.batch.groups[page.selected]?.size ?: 0)
                    else -> stringResource(R.string.pending_checking)
                }
                BackHandler {}
                ScreenSurface { Text(message, feedback) }
            }
            page is PendingPage.Selector -> PendingSelector(view, page, previous as? PendingPage.Confirm)
            page is PendingPage.Result -> PendingResult(view, page, resultScroll, previous is PendingPage.Selector)
            page is PendingPage.Scope -> {
                val question = if (page.deleting) R.string.pending_delete_scope else R.string.pending_record_scope
                RoutineIntro(stringResource(question), view::back) {
                    HistoryButton(R.string.pending_scope_all, !view.busy, { view.all(page) },
                        returning = previous is PendingPage.Summary || previous is PendingPage.Confirm)
                    HistoryButton(R.string.pending_scope_one, !view.busy, { view.choose(page) },
                        returning = previous is PendingPage.Selector)
                    PendingDeletionEntry(view, page, returning = previous is PendingPage.Scope && previous.deleting)
                }
            }
            page is PendingPage.Summary -> RoutineIntro(view.title(page.batch), view::back) {
                val batch = page.batch
                if (batch.routineId == null) Text(stringResource(R.string.pending_routines, batch.groups.size))
                Text(stringResource(R.string.pending_total, batch.count))
                SingleCompletionDate(batch)
                HistoryButton(pluralStringResource(R.plurals.pending_start, batch.count), !view.busy,
                    { view.start(page) }, primary = true)
                PendingDeletionEntry(view, page, returning = previous is PendingPage.Confirm)
            }
            page is PendingPage.Confirm -> ConfirmPendingDeletion(view, page)
            page is PendingPage.DeleteFailed -> RoutineIntro(view.title(page.batch), view::back) {
                Text(pluralStringResource(R.plurals.pending_delete_failure, page.batch.count), feedback)
                if (view.editable) HistoryButton(R.string.history_retry_delete, !view.busy, { view.delete(page) })
                HistoryButton(R.string.go_to_home, !view.busy, view::back)
            }
            page is PendingPage.Unknown -> RoutineIntro(view.title(page.batch), view::back) {
                val check = when {
                    page.deleting -> R.string.pending_check_delete
                    page.batch.count == 1 -> R.string.check_recording
                    else -> R.string.pending_check
                }
                if (page.deleting) Text(stringResource(R.string.pending_delete_unknown), feedback)
                else {
                    Text(pluralStringResource(R.plurals.pending_unknown, page.batch.count), feedback)
                    SingleCompletionDate(page.batch)
                }
                HistoryButton(check, !view.busy, { view.check(page) }, primary = true)
                HistoryButton(R.string.go_to_home, !view.busy, view::back)
            }
            page is PendingPage.Changed -> RoutineIntro(stringResource(R.string.history_title), view::back) {
                Text(stringResource(R.string.pending_changed), feedback)
                HistoryButton(R.string.go_to_home, !view.busy, view::back)
            }
        }
    }
}

@Composable
private fun SingleCompletionDate(batch: PendingBatch) {
    val day = batch.entries.singleOrNull()?.date ?: return
    val date = calendarLabels().standaloneDate(day, stringArrayResource(R.array.pending_weekdays))
    Column(Modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.pending_completion_date), style = MaterialTheme.typography.titleMedium)
        Text(date)
    }
}

@Composable
private fun recordingProgress(count: Int) =
    stringResource(if (count == 1) R.string.recording_in_progress else R.string.pending_recording)

@Composable
private fun PendingDeletionEntry(view: PendingState, page: PendingPage, returning: Boolean) {
    if (view.editable && view.atRoot) {
        HorizontalDivider()
        HistoryButton(pluralStringResource(R.plurals.pending_delete_entry, view.initialCount), !view.busy,
            { view.requestDeletion(page) }, returning = returning)
    }
}

@Composable
private fun ConfirmPendingDeletion(view: PendingState, page: PendingPage.Confirm) {
    val batch = page.batch
    val all = batch.routineId == null
    val title = view.title(batch)
    RoutineIntro(title, view::back) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val question = if (all) stringResource(R.string.pending_delete_all)
                else pluralStringResource(R.plurals.pending_delete_selected, batch.count)
            val target = if (all) Modifier else Modifier.readerOnEntry(true).spokenText("$title. $question")
            Text(question, target.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            val count = if (all) R.plurals.pending_remove_all else R.plurals.pending_remove_selected
            Text(pluralStringResource(count, batch.count, batch.count))
            if (all) Text(stringResource(R.string.pending_routines, batch.groups.size))
            Text(stringResource(R.string.pending_unchanged))
            HistoryButton(R.string.pending_cancel_delete, !view.busy, view::back)
            HistoryButton(pluralStringResource(R.plurals.pending_confirm_delete, batch.count),
                view.editable && !view.busy, { view.delete(page) })
        }
    }
}

@Composable
private fun PendingHeader(title: String, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    Row(Modifier.fillMaxWidth().semantics { isTraversalGroup = true },
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack, modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .semantics { traversalIndex = 1f }) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back_action))
        }
        Text(title, Modifier.weight(1f).semantics { heading(); traversalIndex = 0f },
            style = MaterialTheme.typography.titleLarge)
    }
}

/** Recording has a persistent start button. A deletion row navigates to a separate confirmation. */
@Composable
private fun PendingSelector(view: PendingState, page: PendingPage.Selector, previous: PendingPage.Confirm?) {
    val returnId = previous?.takeIf { it.from === page }?.batch?.routineId
    val returning = remember { ReturningRow(returnId) }
    val groups = page.batch.groups
    val routines = view.routines
    val ids = remember(groups, routines) {
        // Use the stable catalog order, including hidden examples. Never identify a routine by its title.
        val ordered = routines.map { it.id }.filter { it in groups }
        ordered + (groups.keys - ordered.toSet())
    }
    val title = if (page.deleting) R.string.pending_delete_selector else R.string.pending_selector
    ScreenSurface(applyTopContentPadding = false, applyBottomContentPadding = false) {
        Column(Modifier.fillMaxSize().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PendingHeader(stringResource(title), view::back)
            val group = if (page.deleting) Modifier else Modifier.selectableGroup()
            val list = rememberLazyListState(initialFirstVisibleItemIndex = ids.indexOf(returnId ?: page.selected).coerceAtLeast(0))
            LazyColumn(Modifier.weight(1f).fillMaxWidth().then(group).testTag("pending-routines"), state = list) {
                items(ids, key = { it }) { id ->
                    val selected = page.selected == id
                    val count = groups.getValue(id).size
                    val action = { view.select(page, id) }
                    val match = view.names?.match(id)
                    val input = if (page.deleting || match != null) {
                        Modifier.clickable(enabled = !view.busy, role = Role.Button, onClick = action)
                    } else Modifier.selectable(selected, enabled = !view.busy, role = Role.RadioButton, onClick = action)
                    HorizontalDivider()
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).readerOnEntry(returning.matches(id))
                        .then(input).padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (!page.deleting && match == null) RadioButton(selected, onClick = null, enabled = !view.busy)
                        Column(Modifier.weight(1f)) {
                            Text(if (match == null) routineName(routines, id) else correctionLabel(match),
                                style = MaterialTheme.typography.titleMedium)
                            val label = if (page.deleting) R.plurals.history_pending_count else R.plurals.pending_short
                            Text(pluralStringResource(label, count, count), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
            if (!page.deleting) HistoryButton(pluralStringResource(R.plurals.pending_start_selected,
                groups[page.selected]?.size ?: page.batch.count),
                !view.busy && page.selected != null, { view.start(page) }, primary = true)
        }
    }
}

@Composable
private fun PendingResult(view: PendingState, page: PendingPage.Result, scroll: ScrollState, returning: Boolean) {
    val batch = page.batch
    val left = page.remaining
    val all = batch.routineId == null
    if (left == null) {
        RoutineIntro(view.title(batch), view::back) {
            val message = when {
                batch.count == 1 -> stringResource(R.string.pending_success_one)
                all -> stringResource(R.string.pending_success_all, batch.count)
                else -> stringResource(R.string.pending_success_selected, batch.count)
            }
            Text(message, feedback)
            SingleCompletionDate(batch)
            if (all) Text(stringResource(R.string.pending_routines, batch.groups.size))
            HistoryButton(R.string.go_to_home, !view.busy, view::back, primary = true)
        }
        return
    }

    val recorded = batch.count - left.count
    val summary = @Composable {
        val saved = if (all) R.plurals.pending_part_saved else R.plurals.pending_recorded
        val waiting = if (all) R.plurals.pending_part_waiting else R.plurals.pending_still_waiting
        Column(feedback.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(if (recorded == 0) pluralStringResource(R.plurals.pending_no_success, batch.count)
                else pluralStringResource(saved, recorded, recorded))
            if (batch.count == 1) SingleCompletionDate(batch)
            else {
                if (all && left.groups.size == 1) Text(routineName(view.routines, left.groups.keys.single()))
                Text(pluralStringResource(waiting, left.count, left.count))
            }
            Text(pluralStringResource(R.plurals.pending_preservation, left.count))
        }
        val retry = if (all && left.count > 1) stringResource(R.string.pending_retry_all)
            else pluralStringResource(R.plurals.pending_retry_selected, left.count)
        HistoryButton(retry, !view.busy, { view.start(page) }, primary = true)
        if (all && left.groups.size > 1) {
            HistoryButton(R.string.pending_pick_one, !view.busy, { view.choose(page) }, returning = returning)
        }
        HistoryButton(R.string.leave_pending, !view.busy, view::back)
    }
    if (all && batch.count > 1) {
        ScreenSurface(applyTopContentPadding = false, applyBottomContentPadding = false) {
            Column(Modifier.fillMaxSize().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                PendingHeader(pluralStringResource(R.plurals.pending_result, batch.count, batch.count), view::back)
                Column(Modifier.fillMaxWidth().verticalScroll(scroll).padding(bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp)) { summary() }
            }
        }
    } else RoutineIntro(routineName(view.routines, batch.groups.keys.single()), view::back) { summary() }
}
