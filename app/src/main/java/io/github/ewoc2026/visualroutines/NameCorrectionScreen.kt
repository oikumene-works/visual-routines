package io.github.ewoc2026.visualroutines

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.collectLatest

@Composable
internal fun nameProblemText(problem: RoutineNameProblem): String = when (problem) {
    RoutineNameProblem.NotVisible -> stringResource(R.string.name_invisible)
    RoutineNameProblem.Taken -> stringResource(R.string.name_taken)
    RoutineNameProblem.Stale -> stringResource(R.string.name_changed)
    is RoutineNameProblem.TooLong -> pluralStringResource(R.plurals.name_excess, problem.excess, problem.excess)
}

@Composable
internal fun correctionLabel(match: MatchingRoutine) =
    stringResource(R.string.name_link_row, match.name, match.number)

/** Replace indistinguishable controls with one route per group, even when every member is paused. */
@Composable
internal fun NameCorrectionLinks(app: VisualRoutinesState) {
    if (app.routineReadFailures > 0) return
    app.personalNames?.groups?.forEach { group ->
        val first = group.first()
        HistoryButton(pluralStringResource(R.plurals.name_link, group.size, first.name, group.size), !app.progressBusy,
            { app.redirectMatchingName(first.id) })
    }
}

private const val NAME_MARKER = "\u0001"

@Composable
private fun NamedText(template: Int, name: String, vararg rows: Int) {
    // Row labels identify routines and never select the grammatical number.
    val labels = rows.map { it.toString() }.toTypedArray()
    InsertName(stringResource(template, NAME_MARKER, *labels), name)
}

@Composable
private fun NamedGroupText(template: Int, name: String, size: Int) {
    InsertName(pluralStringResource(template, size, NAME_MARKER, size), name)
}

/** Format the sentence before inserting user text. Names may contain digits, markup or percent signs. */
@Composable
private fun InsertName(sentence: String, name: String) {
    Text(buildAnnotatedString {
        append(sentence.substringBefore(NAME_MARKER))
        withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(name) }
        append(sentence.substringAfter(NAME_MARKER))
    })
}

@Composable
internal fun NameCorrectionScreen(
    app: VisualRoutinesState,
    view: NameCorrectionState,
    fromSettings: Boolean = false,
) = key(view) {
    BackHandler(onBack = view::back)
    // Lazy lists may measure the previous content after Save changes the page. Capture the
    // page and its data together so a completed result never uses the old comparison rows.
    val page = view.page
    val previous = previousPage(page to view.editing?.id)
    val opener = remember(page, view.editing?.id) {
        ReturningRow(when {
            fromSettings && previous == null -> R.string.names_settings
            previous?.first in listOf(NamePage.Choose, NamePage.Preview, NamePage.Shorten) -> R.string.names_number
            else -> null
        })
    }
    val returnToEdit = remember(page, view.editing?.id) { ReturningRow(previous?.second) }
    val keeper = view.keeper
    val proposal = view.preview
    val rows = view.rows
    val comparing = page == NamePage.Compare
    val title = when (page) {
        NamePage.Compare -> when (rows.size) {
            2 -> stringResource(if (view.lastSaved == null) R.string.names_two else R.string.names_two_left)
            3 -> stringResource(R.string.names_three)
            10 -> stringResource(R.string.names_ten)
            else -> pluralStringResource(R.plurals.names_many, rows.size, rows.size)
        }
        NamePage.Choose -> stringResource(R.string.names_choose)
        NamePage.Shorten -> stringResource(R.string.names_shorten)
        NamePage.Preview -> if (rows.size > 2) stringResource(R.string.names_question_many)
            else stringResource(R.string.names_question, rows.single { it != keeper }.number)
        NamePage.Complete -> stringResource(R.string.names_complete)
        NamePage.Unconfirmed -> stringResource(R.string.names_unconfirmed)
        NamePage.Changed -> stringResource(R.string.name_changed)
    }
    // Keep the comparison position independent of the picker and its preview.
    val comparison = rememberLazyListState()
    val list = if (comparing) comparison else key(page) { rememberLazyListState() }
    var showAll by rememberSaveable(page) { mutableStateOf(false) }
    val busy = view.busy
    val saved = view.lastSaved
    LaunchedEffect(saved) {
        if (saved != null && comparing) comparison.scrollToItem(0)
    }
    ScreenSurface(Modifier.imePadding(), applyTopContentPadding = false, applyBottomContentPadding = false) {
        LazyColumn(
            state = list,
            contentPadding = PaddingValues(vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxSize().testTag("name-correction"),
        ) {
            // TalkBack reads the focused heading. Repeating it as the pane title can announce it twice.
            item("heading") {
                Text(title, Modifier.fillMaxWidth().semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
            }
            when (page) {
                NamePage.Compare, NamePage.Choose -> {
                    item("instructions") {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (comparing) ComparisonIntro(app, view, opener) else ChoiceIntro(view)
                        }
                    }
                    items(rows, key = { it.id }) { row ->
                        val collapsible = rows.size > 3
                        RoutineComparison(view, list, row, collapsible, !collapsible || view.expanded(row.id),
                            returnToEdit.matches(row.id)) {
                            view.toggleSteps(row.id)
                        }
                    }
                    if (rows.size > 3 && view.editing == null) item("return") {
                        if (comparing) HistoryButton(R.string.runner_home_action, !busy, view::home)
                        else HistoryButton(R.string.names_cancel_number, !busy, view::back)
                    }
                }
                NamePage.Shorten -> {
                    item { Text(stringResource(R.string.names_base_help)) }
                    item { NameInput(view, list, stringResource(R.string.names_base), R.string.names_review, view::shorten) }
                }
                NamePage.Preview, NamePage.Complete -> {
                    val complete = page == NamePage.Complete
                    val separateKeeper = complete && view.original.size > 3
                    val changes = when {
                        separateKeeper -> view.original.filter { view.savedName(it.id) != null }
                        complete -> view.original
                        else -> rows.filter { it != keeper }
                    }
                    if (separateKeeper) {
                        val keep = rows.single()
                        item { NamedText(R.string.names_unchanged, keep.name, keep.number) }
                        item { CompletionActions(app, view, opener) }
                    } else if (!complete) {
                        val keep = requireNotNull(keeper)
                        item { NamedText(R.string.names_keeper, keep.name, keep.number) }
                    }
                    if (!complete && changes.size > 1) item {
                        Text(pluralStringResource(R.plurals.names_proposed_many, changes.size, changes.size))
                    }
                    val longList = changes.size > 3
                    items(if (longList && !showAll) changes.take(3) else changes, key = { it.id }) { row ->
                        if (complete) {
                            val name = view.savedName(row.id)
                            val template = if (name == null) R.string.names_unchanged else R.string.names_saved
                            NamedText(template, name ?: row.name, row.number)
                        } else {
                            NamedText(R.string.names_proposed, requireNotNull(proposal).replacements.getValue(row.id),
                                row.number)
                        }
                    }
                    if (longList) item {
                        val label = if (showAll) stringResource(R.string.names_collapse)
                            else stringResource(R.string.names_expand, changes.size)
                        HistoryButton(label, !busy, { showAll = !showAll })
                    }
                    if (complete) {
                        if (!separateKeeper) item { CompletionActions(app, view, opener) }
                    } else item {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(pluralStringResource(R.plurals.names_later, changes.size))
                            SaveError(view)
                            val label = pluralStringResource(R.plurals.names_confirm, changes.size, changes.size)
                            HistoryButton(label, !busy && view.editable, view::confirm, primary = true)
                            HistoryButton(R.string.names_cancel, !busy, view::back)
                        }
                    }
                }
                NamePage.Unconfirmed, NamePage.Changed -> {
                    if (page == NamePage.Unconfirmed && view.editable) item {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            SaveError(view)
                            HistoryButton(R.string.names_retry, !busy, view::retry, primary = true)
                        }
                    }
                    item { HistoryButton(R.string.runner_home_action, !busy, view::home) }
                }
            }
        }
    }
}

@Composable
private fun ComparisonIntro(app: VisualRoutinesState, view: NameCorrectionState, opener: ReturningRow<Int>) {
    val rows = view.rows
    val name = rows.first().name
    view.lastSaved?.let {
        NamedText(R.string.names_saved_one, requireNotNull(view.savedName(it.id)), it.number)
    }
    when (rows.size) {
        2 -> if (view.lastSaved == null) NamedText(R.string.names_intro_two, name)
            else NamedText(R.string.names_two_remaining, name, rows.first().number, rows.last().number)
        3 -> NamedText(R.string.names_intro_three, name)
        else -> {
            NamedGroupText(R.plurals.names_intro_many, name, rows.size)
            Text(pluralStringResource(R.plurals.names_left, rows.size - 1, rows.size - 1))
        }
    }
    if (view.editable) {
        Text(stringResource(if (rows.size == 2) R.string.names_options_two else R.string.names_options_many))
        HistoryButton(R.string.names_number, !view.busy && view.editing == null, view::choose,
            returning = opener.matches(R.string.names_number))
    }
    Text(stringResource(R.string.names_other))
    if (!view.editable) {
        Text(stringResource(R.string.names_locked))
        HistoryButton(R.string.names_settings, !view.busy, app::openSettings, primary = true,
            returning = opener.matches(R.string.names_settings))
    }
    HistoryButton(R.string.runner_home_action, !view.busy && view.editing == null, view::home)
}

@Composable
private fun ChoiceIntro(view: NameCorrectionState) {
    val rows = view.rows
    val name = rows.first().name
    when {
        rows.size > 2 -> NamedGroupText(R.plurals.names_same, name, rows.size)
        view.lastSaved == null -> NamedText(R.string.names_both, name)
        else -> NamedText(R.string.names_remaining_pair, name, rows.first().number, rows.last().number)
    }
    if (rows.size == 2) {
        Text(stringResource(R.string.names_choose_two))
        Text(stringResource(R.string.names_before_save))
    } else Text(stringResource(R.string.names_choose_many))
    HistoryButton(R.string.names_cancel_number, !view.busy, view::back)
}

@Composable
private fun CompletionActions(app: VisualRoutinesState, view: NameCorrectionState, opener: ReturningRow<Int>) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(when (view.original.size) {
            2 -> stringResource(R.string.names_use_two)
            3 -> stringResource(R.string.names_use_three)
            else -> pluralStringResource(R.plurals.names_use_many, view.original.size, view.original.size)
        })
        HistoryButton(R.string.runner_home_action, !view.busy, view::home, primary = true)
        if (view.editingReminder) {
            Text(stringResource(R.string.names_reminder))
            HistoryButton(R.string.names_settings, !view.busy, app::openSettings,
                returning = opener.matches(R.string.names_settings))
        }
    }
}

@Composable
private fun RoutineComparison(
    view: NameCorrectionState,
    list: LazyListState,
    row: MatchingRoutine,
    collapsible: Boolean,
    expanded: Boolean,
    returning: Boolean,
    toggle: () -> Unit,
) {
    val steps = view.steps(row.id)
    OutlinedCard(Modifier.fillMaxWidth().semantics { isTraversalGroup = true }) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.names_row, row.number), Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleLarge)
            Text(row.name, fontStyle = FontStyle.Italic)
            Text(pluralStringResource(R.plurals.step_count, steps.size, steps.size))
            if (collapsible) {
                val description = stringResource(if (expanded) R.string.names_hide_row else R.string.names_show_row,
                    row.number)
                OutlinedButton(toggle, Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .semantics { contentDescription = description }) {
                    Text(stringResource(if (expanded) R.string.names_hide else R.string.names_show))
                }
            }
            if (expanded) steps.forEachIndexed { index, step ->
                Text("${index + 1}. ${step.instruction}")
                step.supportingInstruction?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            }
            when {
                !view.editable -> Unit
                view.page == NamePage.Choose -> HistoryButton(stringResource(R.string.names_select, row.number),
                    !view.busy, { view.select(row) }, primary = true)
                view.editing == row -> NameInput(view, list, stringResource(R.string.names_field, row.number),
                    R.string.save_action, view::saveManual)
                else -> HistoryButton(stringResource(R.string.names_rename, row.number),
                    !view.busy && view.editing == null, { view.edit(row) }, primary = true, returning = returning)
            }
        }
    }
}

@Composable
private fun SaveError(view: NameCorrectionState) {
    if (view.saveError != null) {
        Text(stringResource(R.string.names_not_saved), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            color = MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun NameInput(view: NameCorrectionState, list: LazyListState, label: String, action: Int, save: () -> Unit) {
    val focus = remember { FocusRequester() }
    val target = remember { BringIntoViewRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val errorText = view.problem?.let { nameProblemText(it) }
    // Scrolling the field out of a lazy list and back must not reopen a dismissed keyboard.
    var firstFocus by rememberSaveable { mutableStateOf(true) }
    LaunchedEffect(list, errorText, view.saveError) {
        if (firstFocus) {
            firstFocus = false
            focus.requestFocus()
            keyboard?.show()
        }
        // The keyboard can report visible before its animation finishes resizing the list.
        // Follow the measured viewport, without reacting to the user's own scrolling.
        snapshotFlow { list.layoutInfo.viewportSize }.collectLatest {
            withFrameNanos { }
            target.bringIntoView()
        }
    }
    Column(
        Modifier.fillMaxWidth().bringIntoViewRequester(target),
        verticalArrangement = Arrangement.spacedBy(if (landscape) 4.dp else 12.dp),
    ) {
        OutlinedTextField(
            value = view.input,
            onValueChange = view::type,
            label = { Text(label) },
            singleLine = true,
            isError = errorText != null,
            modifier = Modifier.fillMaxWidth().focusRequester(focus).semantics {
                if (errorText != null) error(errorText)
            },
        )
        if (errorText != null) Text(errorText, Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            color = MaterialTheme.colorScheme.error)
        SaveError(view)
        NameInputActions(view, action, save, landscape)
    }
}

@Composable
private fun NameInputActions(view: NameCorrectionState, action: Int, save: () -> Unit, landscape: Boolean) {
    Layout(content = {
        HistoryButton(action, !view.busy, save, primary = true)
        HistoryButton(R.string.names_cancel, !view.busy, view::back)
    }) { buttons, constraints ->
        // Use the buttons' actual label widths including padding. Long translations can stack.
        val gap = 12.dp.roundToPx()
        val half = (constraints.maxWidth - gap) / 2
        val inline = landscape && buttons.all { it.maxIntrinsicWidth(Constraints.Infinity) <= half }
        val width = if (inline) half else constraints.maxWidth
        val (primary, cancel) = buttons.map { it.measure(Constraints.fixedWidth(width)) }
        val height = if (inline) maxOf(primary.height, cancel.height) else primary.height + gap + cancel.height
        layout(constraints.maxWidth, height) {
            primary.placeRelative(0, 0)
            if (inline) cancel.placeRelative(constraints.maxWidth - width, 0)
            else cancel.placeRelative(0, primary.height + gap)
        }
    }
}
