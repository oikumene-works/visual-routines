package io.github.ewoc2026.visualroutines

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Locale
import kotlinx.coroutines.delay

/** Date formatting follows the app's resource language, including on API 23 and after travel. */
internal class CalendarLabels(language: String, month: String, date: String, short: String) {
    private val locale = Locale.forLanguageTag(language)
    private fun formatter(pattern: String) = SimpleDateFormat(pattern, locale).apply {
        calendar = HistoryDay(0).calendar()
    }
    private val monthFormat = formatter(month)
    private val dateFormat = formatter(date)
    private val shortFormat = formatter(short)

    fun month(first: HistoryDay) = monthFormat.format(first.calendar().time).replaceFirstChar { it.titlecase(locale) }
    fun date(day: HistoryDay) = dateFormat.format(day.calendar().time)
    fun short(day: HistoryDay) = shortFormat.format(day.calendar().time)

    /**
     * The Finnish date field uses "maanantai" where the calendar uses "maanantaina".
     * Calendar.LONG_STANDALONE requires API 26. Weekday indices start at 1.
     */
    fun standaloneDate(day: HistoryDay, names: Array<String>): String {
        val format = dateFormat.clone() as SimpleDateFormat
        format.dateFormatSymbols = format.dateFormatSymbols.apply { weekdays = arrayOf("", *names) }
        return format.format(day.calendar().time)
    }
}

@Composable
internal fun calendarLabels(): CalendarLabels {
    val language = stringResource(R.string.interface_language_tag)
    val month = stringResource(R.string.calendar_month_pattern)
    val date = stringResource(R.string.calendar_date_pattern)
    val short = stringResource(R.string.calendar_short_pattern)
    return remember(language, month, date, short) { CalendarLabels(language, month, date, short) }
}

@Composable
internal fun completionCount(count: Int) = pluralStringResource(R.plurals.calendar_count, count, count)

@Composable
internal fun RoutineCalendarView(
    view: RoutineHistoryState,
    records: RoutineRecords,
    today: HistoryDay,
    quietEntry: Boolean = false,
) {
    // When the page has its own focused response, wait for the user to browse the
    // calendar before announcing its month and selected date.
    var announce by remember { mutableStateOf(!quietEntry) }
    fun browse(next: CalendarPosition?) {
        announce = true
        view.browse(next)
    }
    val position = view.calendar
    val calendar = remember(records, today, position?.month) { RoutineCalendar(records, today, position?.month) }
    val selected = calendar.selection(position)
    val labels = calendarLabels()
    val details = remember { BringIntoViewRequester() }
    var reveal by remember { mutableIntStateOf(0) }
    // Only an explicit day choice scrolls. A fresh visit and a rotation keep the reader's place.
    LaunchedEffect(reveal) {
        if (reveal > 0) {
            withFrameNanos { }
            details.bringIntoView()
        }
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        HorizontalDivider()
        CalendarContent(
            calendar, selected, labels, ::browse,
            today = { browse(null); reveal++ },
            dayActionLabel = stringResource(R.string.calendar_select_day_action),
            announceMonth = announce,
            select = { day ->
                browse(CalendarPosition(calendar.month, day))
                reveal++
            },
        ) { RoutineMonthSummary(calendar.counts) }
        if (selected != null) {
            val count = calendar.count(selected)
            Column(
                Modifier.fillMaxWidth().bringIntoViewRequester(details)
                    .semantics(mergeDescendants = true) { if (announce) liveRegion = LiveRegionMode.Polite },
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(labels.date(selected), style = MaterialTheme.typography.titleMedium)
                Text(if (count == 0) stringResource(R.string.calendar_empty_day) else completionCount(count))
            }
        }
        HorizontalDivider()
        val oldest = calendar.counts.oldest
        val policy = records.policy
        if (policy != null) {
            val range = when {
                oldest == null -> stringResource(R.string.calendar_since, labels.short(policy.since))
                policy.keepDays == null -> stringResource(R.string.calendar_oldest_unlimited, labels.short(oldest))
                else -> stringResource(R.string.calendar_oldest, labels.short(oldest), periodLabel(policy.keepDays))
            }
            Text(range, Modifier.pauseAtSeparators(range), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
internal fun ColumnScope.CalendarContent(
    calendar: HistoryCalendar,
    selected: HistoryDay?,
    labels: CalendarLabels,
    browse: (CalendarPosition) -> Unit,
    today: () -> Unit,
    dayActionLabel: String,
    select: (HistoryDay) -> Unit,
    announceMonth: Boolean = true,
    returnDay: HistoryDay? = null,
    summary: @Composable () -> Unit,
) {
    val month = calendar.month
    val title = labels.month(month.first)
    val host = LocalView.current
    var readerMonth by remember { mutableStateOf<HistoryMonth?>(null) }
    fun changeMonth(target: HistoryMonth) {
        readerMonth = target.takeIf { host.touchExplorationEnabled() }
        browse(CalendarPosition(target))
    }

    // TalkBack can drop the heading update among the click and the new grid.
    // Give that change one response, leaving the arrow ready for another click.
    LaunchedEffect(month, selected) {
        if (month != readerMonth || selected != null) return@LaunchedEffect
        ReaderReturn(host).use { reader ->
            delay(350)
            if (host.hasWindowFocus() && host.touchExplorationEnabled() && reader.stillCurrent()) {
                host.announceAccessibilityMessage(title)
            }
        }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(
            onClick = { changeMonth(month.previous()) },
            enabled = calendar.hasPrevious,
            modifier = Modifier.size(48.dp),
        ) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.calendar_previous))
        }
        Text(
            title,
            modifier = Modifier.weight(1f).semantics {
                heading()
                if (announceMonth && month != readerMonth) liveRegion = LiveRegionMode.Polite
            },
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
        )
        IconButton(
            onClick = { changeMonth(month.next()) },
            enabled = calendar.hasNext,
            modifier = Modifier.size(48.dp),
        ) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.calendar_next))
        }
    }
    summary()
    if (calendar.hasNext) {
        OutlinedButton(
            onClick = today,
            modifier = Modifier.align(Alignment.CenterHorizontally).heightIn(min = 48.dp),
        ) { Text(stringResource(R.string.calendar_today)) }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Mark()
        Text(stringResource(R.string.calendar_legend), style = MaterialTheme.typography.bodyMedium)
    }
    val returning = remember { ReturningRow(returnDay) }
    DayGrid(calendar, selected, labels, dayActionLabel, select, returning)
}

@Composable
private fun RoutineMonthSummary(counts: RecordedMonth) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(completionCount(counts.total), style = MaterialTheme.typography.titleMedium)
        if (counts.oldest != null) {
            val days = pluralStringResource(R.plurals.history_days, counts.consecutiveDays, counts.consecutiveDays)
            val streak = if (counts.atLeast) stringResource(R.string.calendar_at_least, days) else days
            val label = if (counts.consecutiveDays == 0) stringResource(R.string.calendar_no_streak)
                else stringResource(R.string.calendar_streak, streak)
            Text(
                label, Modifier.pauseAtSeparators(label),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun Mark() {
    Spacer(Modifier.size(7.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
}

/** On a narrow window each week wraps after Thursday, with weekday labels on the dates themselves. */
@Composable
private fun DayGrid(
    calendar: HistoryCalendar,
    selected: HistoryDay?,
    labels: CalendarLabels,
    dayActionLabel: String,
    select: (HistoryDay) -> Unit,
    returning: ReturningRow<HistoryDay>,
) {
    val month = calendar.month
    val weekdays = stringArrayResource(R.array.calendar_weekdays)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = if (maxWidth >= 336.dp) 7 else 4
        Column(Modifier.fillMaxWidth().semantics { isTraversalGroup = true }) {
            if (columns == 7) {
                Row(Modifier.fillMaxWidth().clearAndSetSemantics { }) {
                    weekdays.forEach { label ->
                        Text(label, Modifier.weight(1f), textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    }
                }
            }
            repeat(month.weeks) { week ->
                if (columns < 7 && week > 0) HorizontalDivider(Modifier.padding(vertical = 4.dp))
                for (offset in 0..6 step columns) {
                    val first = week * 7 - month.leadingBlanks + offset + 1
                    if (first > month.length || first + minOf(columns, 7 - offset) <= 1) continue
                    Row(Modifier.fillMaxWidth()) {
                        repeat(columns) { col ->
                            val number = first + col
                            val weekday = offset + col
                            if (number in 1..month.length && weekday < 7) {
                                val day = month.day(number)
                                val date = remember(labels, day) { labels.date(day) }
                                val today = day == calendar.today
                                val count = calendar.count(day)
                                val spoken = stringResource(R.string.calendar_day_description,
                                    if (today) stringResource(R.string.calendar_today_date, date) else date,
                                    completionCount(count))
                                DayButton(
                                    Modifier.weight(1f).readerOnEntry(returning.matches(day)),
                                    number, if (columns < 7) weekdays[weekday] else null,
                                    spoken, dayActionLabel, count > 0, today, day == selected,
                                ) { select(day) }
                            } else Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayButton(
    modifier: Modifier,
    number: Int,
    weekday: String?,
    description: String,
    actionLabel: String,
    marked: Boolean,
    today: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier.heightIn(min = 48.dp).clip(shape)
            .then(if (today) Modifier.background(colors.secondaryContainer) else Modifier)
            .then(if (selected) Modifier.border(2.dp, colors.primary, shape) else Modifier)
            // A date stays selected. Describe what activating it does in this calendar.
            .clickable(onClickLabel = actionLabel, role = Role.Button, onClick = onClick)
            .semantics {
                this.selected = selected
                contentDescription = description
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(Modifier.clearAndSetSemantics { }.padding(vertical = 5.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            if (weekday != null) Text(weekday, style = MaterialTheme.typography.bodyMedium)
            Text(number.toString(), style = MaterialTheme.typography.bodyLarge,
                color = if (today) colors.onSecondaryContainer else colors.onSurface,
                fontWeight = if (today) FontWeight.Bold else FontWeight.Normal)
            Spacer(Modifier.height(2.dp))
            if (marked) Mark() else Spacer(Modifier.size(7.dp))
        }
    }
}
