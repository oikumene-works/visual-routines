package io.github.ewoc2026.visualroutines

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.delay

/** Keep an open screen current across midnight, manual clock changes and travel. */
@Composable
internal fun historyToday(clock: HistoryClock): HistoryDay {
    val context = LocalContext.current
    var date by remember(clock) { mutableStateOf(clock.today()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { date = clock.today() }
    DisposableEffect(clock, context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                date = clock.today()
            }
        }
        val filter = IntentFilter(Intent.ACTION_DATE_CHANGED).apply {
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }
    return date
}

@Composable
internal fun RoutineHistoryEntry(state: VisualRoutinesState, id: String, returning: Boolean = false) {
    val today = historyToday(state.historyClock ?: return)
    val entry = state.historyEntry(id, today)
    if (entry == HistoryEntry.Hidden) return
    val saved = entry == HistoryEntry.WithCompletions
    val colors = MaterialTheme.colorScheme
    OutlinedButton(
        onClick = state::openHistory,
        enabled = !state.progressBusy,
        modifier = Modifier.readerOnEntry(returning).fillMaxWidth().heightIn(min = 48.dp),
        colors = if (saved) ButtonDefaults.outlinedButtonColors(
            containerColor = colors.secondaryContainer,
            contentColor = colors.onSecondaryContainer,
        ) else ButtonDefaults.outlinedButtonColors(),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(R.string.history_title), textAlign = TextAlign.Center)
            if (saved) Text(stringResource(R.string.history_saved_hint),
                style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        }
    }
}

private val announce = Modifier.semantics { liveRegion = LiveRegionMode.Polite }

@Composable
internal fun RoutineHistoryScreen(view: RoutineHistoryState, name: String) {
    val page = view.page
    val today = historyToday(view.clock)
    val previous = previousPage(page)
    // Keep focus and scroll position when a different duration is selected.
    key(page::class) {
        HistoryIntro(name, view::back, page is HistoryPage.Overview) {
            val current = view.records
            when {
                current == null && !view.busy -> key(page) {
                    Text(stringResource(R.string.history_unavailable), announce)
                    HistoryButton(R.string.retry_read_routines_action, true, view::refresh)
                }
                current == null -> Unit
                page is HistoryPage.Overview -> HistoryOverview(view, page, current, today, previous)
                page is HistoryPage.Picker -> PeriodPicker(view, page, current.enabled)
                page is HistoryPage.Confirm -> ConfirmHistoryChange(view, page)
                page is HistoryPage.Problem -> key(page) { HistoryProblem(view, page) }
            }
            if (view.busy) {
                var show by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) { delay(500); show = true }
                if (show) Text(stringResource(R.string.history_working), announce)
            }
        }
    }
}

@Composable
internal fun HistoryIntro(
    name: String,
    onBack: () -> Unit,
    overview: Boolean,
    scrollState: ScrollState = rememberScrollState(),
    content: @Composable () -> Unit,
) {
    BoxWithConstraints {
        // Keep seven 48 dp dates side by side on ordinary phones before switching to shorter week rows.
        val padding = if (overview) ((maxWidth - 340.dp) / 2).coerceIn(8.dp, 24.dp) else 24.dp
        RoutineIntro(name, onBack, padding, scrollState, content)
    }
}

@Composable
private fun HistoryHeading(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Normal,
        modifier = modifier.semantics { heading() })
}

@Composable
internal fun HistoryButton(
    label: Int,
    enabled: Boolean,
    onClick: () -> Unit,
    primary: Boolean = false,
    returning: Boolean = false,
) = HistoryButton(stringResource(label), enabled, onClick, primary, returning)

@Composable
internal fun HistoryButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    primary: Boolean = false,
    returning: Boolean = false,
    spoken: String = label,
) {
    val modifier = Modifier.readerOnEntry(returning).fillMaxWidth().heightIn(min = 48.dp)
    val content = @Composable {
        Text(label, if (spoken == label) Modifier else Modifier.spokenText(spoken), textAlign = TextAlign.Center)
    }
    if (primary) {
        Button(onClick, modifier, enabled) { content() }
    } else {
        OutlinedButton(onClick, modifier, enabled) { content() }
    }
}

@Composable
internal fun periodLabel(days: Int?): String = when (days) {
    null -> stringResource(R.string.history_unlimited)
    365 -> stringResource(R.string.history_year)
    else -> pluralStringResource(R.plurals.history_days, days, days)
}

@Composable
private fun HistoryOverview(
    view: RoutineHistoryState,
    page: HistoryPage.Overview,
    current: RoutineRecords,
    today: HistoryDay,
    previous: HistoryPage?,
) {
    val counts = remember(current, today) { current.counts(today) }
    val notice = page.notice
    HistoryHeading(if (counts.recorded == 0) stringResource(R.string.history_empty)
        else stringResource(R.string.history_saved, counts.recorded))
    val enabledNow = notice == HistoryNotice.Enabled && current.enabled
    val returnToPeriod = notice == null && (previous is HistoryPage.Picker ||
        previous is HistoryPage.Confirm && previous.change.action is HistoryAction.Enable)
    val returnToDelete = notice == null && previous is HistoryPage.Confirm &&
        !previous.justPaused && previous.change.action == HistoryAction.Delete
    val status = when {
        enabledNow -> {
            val days = current.suggestedDays
            val result = if (days == null) stringResource(R.string.history_enabled_unlimited)
                else stringResource(R.string.history_enabled, pluralStringResource(R.plurals.history_days, days, days))
            Modifier.readerOnEntry(true).spokenText(result)
        }
        returnToPeriod || returnToDelete -> Modifier
        else -> announce
    }
    Text(stringResource(if (current.enabled) R.string.history_on else R.string.history_off), status)
    if (counts.pending > 0) Text(stringResource(R.string.history_pending, counts.pending))
    if (notice == HistoryNotice.Deleted) {
        val accessibility = LocalAccessibilityManager.current
        var visible by remember(page) { mutableStateOf(true) }
        LaunchedEffect(page) {
            delay(accessibility?.calculateRecommendedTimeoutMillis(5_000, containsText = true) ?: 5_000)
            visible = false
        }
        if (visible) Text(stringResource(R.string.history_deleted), announce)
    }
    if (notice == HistoryNotice.ChangedElsewhere) Text(stringResource(R.string.history_stale), announce)
    val ready = !view.busy
    if (view.editable && !current.enabled && !counts.any) {
        HistoryButton(R.string.history_enable, ready, view::choosePeriod, primary = true, returning = returnToPeriod)
    }
    val quietEntry = enabledNow || returnToPeriod || returnToDelete
    RoutineCalendarView(view, current, today, quietEntry)
    if (!view.editable) return
    if (current.enabled) {
        val days = current.suggestedDays
        val period = when {
            notice != HistoryNotice.ChangedPeriod -> stringResource(R.string.history_period, periodLabel(days))
            days == null -> stringResource(R.string.history_changed_unlimited)
            else -> pluralStringResource(R.plurals.history_changed, days, days)
        }
        if (counts.recorded == 0 || notice == HistoryNotice.ChangedPeriod) {
            Text(period, (if (quietEntry) Modifier else announce).pauseAtSeparators(period))
        }
        HistoryButton(R.string.history_change, ready, view::choosePeriod, returning = returnToPeriod)
        HistoryButton(R.string.history_pause, ready, view::pause)
    } else if (counts.any) {
        HistoryButton(R.string.history_enable, ready, view::choosePeriod, primary = true, returning = returnToPeriod)
    }
    if (counts.any) HistoryButton(R.string.history_delete, ready, view::requestDeletion, returning = returnToDelete)
}

@Composable
private fun PeriodPicker(view: RoutineHistoryState, page: HistoryPage.Picker, enabled: Boolean) {
    HistoryHeading(stringResource(R.string.history_period_question), Modifier.readerOnEntry(!enabled))
    Column(Modifier.selectableGroup()) {
        for (days in RoutineHistoryState.periods) {
            val selected = days == page.days
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .selectable(selected, enabled = !view.busy, role = Role.RadioButton) { view.select(days) }
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected, onClick = null, enabled = !view.busy)
                Text(periodLabel(days))
            }
        }
    }
    if (!enabled) Text(stringResource(R.string.history_device_transfer))
    HistoryButton(if (enabled) R.string.save_action else R.string.history_enable,
        !view.busy, { view.savePeriod(page) }, primary = true)
    HistoryButton(R.string.history_cancel, !view.busy, view::back)
}

@Composable
private fun ConfirmHistoryChange(view: RoutineHistoryState, page: HistoryPage.Confirm) {
    val removed = page.change.removed
    val deleting = page.change.action == HistoryAction.Delete
    val pending = pluralStringResource(R.plurals.history_pending_count, removed.pending, removed.pending)
    if (deleting) {
        if (page.justPaused) Text(stringResource(R.string.history_off), announce)
        HistoryHeading(stringResource(R.string.history_delete_question))
        val saved = pluralStringResource(R.plurals.history_recorded_count, removed.recorded, removed.recorded)
        Text(stringResource(R.string.history_delete_explanation, saved, pending))
    } else {
        val days = requireNotNull(page.change.after.suggestedDays)
        HistoryHeading(pluralStringResource(R.plurals.history_shorten_question, days, days))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.history_shorten_explanation))
            if (removed.recorded > 0) {
                Text(pluralStringResource(R.plurals.history_excluded_count, removed.recorded, removed.recorded))
            }
            if (removed.pending > 0) Text(pending)
        }
    }
    HistoryButton(if (deleting) R.string.history_keep else R.string.history_cancel, !view.busy, view::back)
    HistoryButton(if (deleting) R.string.history_confirm_delete else R.string.history_confirm_shorten,
        !view.busy, { view.confirm(page) })
}

@Composable
private fun HistoryProblem(view: RoutineHistoryState, page: HistoryPage.Problem) {
    val change = page.change
    val days = change.after.suggestedDays
    val previous = change.before.suggestedDays
    val (message, action) = when {
        page.uncertain -> when (change.action) {
            HistoryAction.Delete -> stringResource(R.string.history_delete_unknown) to R.string.history_check_delete
            HistoryAction.Pause -> stringResource(R.string.history_pause_unknown) to R.string.history_check_recording
            is HistoryAction.Enable -> when {
                !change.before.enabled -> stringResource(R.string.history_enable_unknown) to R.string.history_check_recording
                days == null -> stringResource(R.string.history_unlimited_unknown) to R.string.history_check_change
                else -> pluralStringResource(R.plurals.history_change_unknown, days, days) to R.string.history_check_change
            }
        }
        change.action == HistoryAction.Delete -> stringResource(R.string.history_delete_failed) to R.string.history_retry_delete
        change.action == HistoryAction.Pause -> stringResource(R.string.history_pause_failed) to R.string.retry_read_routines_action
        !change.before.enabled -> stringResource(R.string.history_enable_failed) to R.string.retry_read_routines_action
        else -> {
            val kept = if (previous == null) stringResource(R.string.history_preserved_unlimited)
                else pluralStringResource(R.plurals.history_preserved, previous, previous)
            stringResource(R.string.history_change_failed) + "\n\n" + kept to R.string.history_retry_change
        }
    }
    Text(message, announce)
    HistoryButton(action, !view.busy, { view.resolve(page) }, primary = true)
    HistoryButton(R.string.history_return, !view.busy, view::back)
}
