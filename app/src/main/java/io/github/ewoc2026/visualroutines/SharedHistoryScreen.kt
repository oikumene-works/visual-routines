package io.github.ewoc2026.visualroutines

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp

/** These scroll positions live for the visit, including the detour into one routine's history. */
@Composable
internal fun HistoryScreens(app: VisualRoutinesState, screen: AppScreen) {
    val routine = (screen as? AppScreen.History)?.view
    val shared = (screen as? AppScreen.SharedHistory)?.view ?: routine?.fromDay
    val monthScroll = rememberScrollState()
    val previous = previousPage(screen)
    val day = shared?.day
    val previousDay = previousPage(day)
    val list = key(day) { rememberLazyListState() }
    if (routine != null) {
        val name = if (shared == null) app.routine(routine.id).name else app.routines.first { it.id == routine.id }.name
        RoutineHistoryScreen(routine, name)
        return
    }

    requireNotNull(shared)
    val today = historyToday(shared.clock)
    val snapshot = app.progress.historySnapshot
    val history = remember(snapshot, today) { snapshot?.sharedHistory(today) }
    val retry = { app.refreshSharedHistory(shared) }
    if (day != null) {
        val returning = remember { ReturningRow((previous as? AppScreen.History)?.view?.id) }
        SharedDayScreen(day, history, app.routines, app.personalNames, list, shared::closeDay, app.progressBusy, retry, returning) {
            app.openHistoryFromDay(shared, it)
        }
    } else {
        HistoryIntro(stringResource(R.string.history_title), app::backHome, true, monthScroll) {
            if (history == null) {
                ReadProblem(app.progressBusy, retry)
            } else {
                val position = shared.position
                val month = remember(history, position?.month) { history.Month(position?.month) }
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CalendarContent(
                        month, month.selection(position), calendarLabels(), shared::browse,
                        today = { shared.openDay(today) },
                        dayActionLabel = stringResource(R.string.calendar_open_day_action),
                        select = shared::openDay,
                        returnDay = previousDay,
                    ) {
                        SharedSummary(month.routines, month.total)
                        if (history.showGuidance(app.homeSettings.allowRoutineEditing)) RecordingGuidance()
                    }
                }
            }
        }
    }
}

@Composable
private fun ReadProblem(busy: Boolean, retry: () -> Unit) {
    if (busy) return
    Text(stringResource(R.string.history_unavailable), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    HistoryButton(R.string.retry_read_routines_action, true, retry)
}

@Composable
private fun RecordingGuidance() {
    val title = stringResource(R.string.history_title)
    val help = stringResource(R.string.shared_recording_off, title)
    Text(buildAnnotatedString {
        append(help)
        val start = help.lastIndexOf(title)
        if (start >= 0) addStyle(SpanStyle(fontWeight = FontWeight.Bold), start, start + title.length)
    })
}

@Composable
private fun SharedSummary(routines: Int, total: Int) {
    val summary = if (total == 0) stringResource(R.string.history_empty) else {
        val names = pluralStringResource(R.plurals.shared_routines, routines, routines)
        stringResource(R.string.shared_summary, names, completionCount(total))
    }
    Text(summary, Modifier.fillMaxWidth().pauseAtSeparators(summary), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
}

@Composable
private fun SharedDayScreen(
    day: HistoryDay,
    history: SharedHistory?,
    routines: List<Routine>,
    names: PersonalRoutineNames?,
    list: LazyListState,
    back: () -> Unit,
    busy: Boolean,
    retry: () -> Unit,
    returning: ReturningRow<String>,
    open: (String) -> Unit,
) {
    BackHandler(onBack = back)
    val language = stringResource(R.string.interface_language_tag)
    val rows = remember(history, day, routines, language) { history?.counts(day)?.dayRows(routines, language) }
    ScreenSurface(applyTopContentPadding = false, applyBottomContentPadding = false) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().padding(vertical = 8.dp).semantics { isTraversalGroup = true },
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = back, modifier = Modifier.size(48.dp).semantics { traversalIndex = 1f }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back_action))
                }
                val date = calendarLabels().date(day)
                val spoken = stringResource(R.string.shared_day_accessibility_label, date)
                Text(
                    text = date,
                    modifier = Modifier.weight(1f).semantics {
                        heading()
                        if (spoken != date) contentDescription = spoken
                    },
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            HorizontalDivider()
            LazyColumn(
                state = list,
                modifier = Modifier.weight(1f).fillMaxWidth().testTag("shared-history-day"),
                contentPadding = PaddingValues(top = 16.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when {
                    rows == null -> item { Column { ReadProblem(busy, retry) } }
                    rows.isEmpty() -> item { Text(stringResource(R.string.calendar_empty_day)) }
                    else -> {
                        item { SharedSummary(rows.size, rows.sumOf { it.count }) }
                        items(rows, key = { it.id }) { row ->
                            val match = names?.match(row.id)
                            val focus = returning.matches(row.id)
                            if (match == null) DayRoutine(row, focus) { open(row.id) }
                            else {
                                val name = correctionLabel(match)
                                val count = completionCount(row.count)
                                HistoryButton("$name · $count", !busy, { open(row.id) },
                                    returning = focus, spoken = "$name, $count")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayRoutine(row: SharedDayRow, returning: Boolean, open: () -> Unit) {
    val count = completionCount(row.count)
    val name = row.name
    if (name == null) {
        val label = stringResource(R.string.pending_unavailable_name) + " · " + count
        Text(label, Modifier.pauseAtSeparators(label))
        return
    }
    val description = stringResource(R.string.calendar_day_description, name, count)
    OutlinedButton(
        onClick = open,
        modifier = Modifier.readerOnEntry(returning).fillMaxWidth().heightIn(min = 48.dp)
            .semantics { contentDescription = description },
        shape = MaterialTheme.shapes.medium,
    ) {
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(textDecoration = TextDecoration.Underline)) { append(name) }
                // Keep the separator and count with the last word when a long title wraps.
                append("\u00a0·\u00a0")
                append(row.count.toString())
            },
            modifier = Modifier.fillMaxWidth().clearAndSetSemantics { },
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}
