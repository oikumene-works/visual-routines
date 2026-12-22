package io.github.ewoc2026.visualroutines

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import java.util.Calendar
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeScreen(state: VisualRoutinesState, scrollState: ScrollState, previous: AppScreen? = null) {
    val pending = (previous as? AppScreen.Pending)?.view?.page
    val recordedLast = pending is PendingPage.Result && pending.remaining == null
    val saved = (previous as? AppScreen.CreateRoutine)?.savedName?.let {
        stringResource(R.string.created_routine_announcement, it)
    }
    BackHandler(enabled = false) {}
    val appName = stringResource(R.string.app_name)
    val manageRoutinesText = stringResource(R.string.manage_routines_action)
    val historyText = stringResource(R.string.home_history_accessibility_label)
    val settingsText = stringResource(R.string.settings_title)

    Scaffold(
        topBar = {
            TopAppBar(
                modifier = Modifier.semantics {
                    isTraversalGroup = true
                    traversalIndex = 0f
                },
                title = {
                    Text(
                        text = appName,
                        modifier = Modifier.padding(end = 8.dp).readerOnEntry(recordedLast).semantics {
                            heading()
                            traversalIndex = 0f
                        },
                    )
                },
                actions = {
                    if (state.historyClock != null) {
                        IconButton(
                            onClick = state::openSharedHistory,
                            modifier = Modifier
                                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                .readerOnEntry(previous is AppScreen.SharedHistory)
                                .semantics {
                                    contentDescription = historyText
                                    traversalIndex = 1f
                                },
                        ) {
                            Icon(painterResource(R.drawable.ic_history_clock), contentDescription = null)
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                    if (state.homeSettings.allowRoutineEditing) {
                        IconButton(
                            onClick = state::openManageRoutines,
                            modifier = Modifier
                                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                .readerOnEntry(previous == AppScreen.ManageRoutines)
                                .semantics {
                                    contentDescription = manageRoutinesText
                                    traversalIndex = 2f
                                },
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = null)
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                    IconButton(
                        onClick = state::openSettings,
                        modifier = Modifier
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .readerOnEntry(previous == AppScreen.Settings)
                            .semantics {
                                contentDescription = settingsText
                                traversalIndex = 3f
                            },
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = null)
                    }
                    // On narrow phones give the full-size title room for "Routines" on one line.
                    val width = LocalWindowInfo.current.containerSize.width
                    val narrow = with(LocalDensity.current) { fontScale > 1.5f && width.toDp() < 360.dp }
                    val compact = narrow && state.homeSettings.allowRoutineEditing && state.historyClock != null
                    Spacer(modifier = Modifier.width(if (compact) 4.dp else 12.dp))
                },
            )
        },
        modifier = Modifier
            .statusBarsPadding()
            .semantics { isTraversalGroup = true },
    ) { padding ->
        ScreenSurface(
            modifier = Modifier
                .padding(padding)
                .semantics {
                    traversalIndex = 1f
                    // On this return the reader already announces the focused app heading.
                    if (!recordedLast) paneTitle = saved ?: appName
                },
            applySystemBarsPadding = false,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("home-routines")
                    .verticalScroll(scrollState),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                val paused = state.unfinishedRuns
                val checks = state.runsToCheck
                val choices = state.startChoices
                state.pendingNotice?.let { notice ->
                    val accessibility = LocalAccessibilityManager.current
                    LaunchedEffect(notice) {
                        delay(accessibility?.calculateRecommendedTimeoutMillis(5_000, containsText = true) ?: 5_000)
                        state.clearPendingNotice(notice)
                    }
                    DisposableEffect(notice) { onDispose { state.clearPendingNotice(notice) } }
                    RoutineFeedback(pendingFeedback(state.routines, notice), notice, isError = false)
                }
                if (state.routineReadFailures > 0) RoutineReadError(state)
                if (state.progress.historyUnavailable && checks.isEmpty()) {
                    val interrupted = state.progress.historySnapshot?.recording?.removingRoutine != null
                    val message = if (interrupted) R.string.delete_routine_history_interrupted else R.string.history_unavailable
                    RoutineFeedback(stringResource(message), state.progress.readAttempts) {
                        OutlinedButton(onClick = state::reloadProgress,
                            modifier = Modifier.fillMaxWidth().sizeIn(minHeight = 52.dp)) {
                            Text(stringResource(if (interrupted) R.string.delete_routine_history_recover
                                else R.string.retry_read_routines_action))
                        }
                    }
                }
                if (state.progress.unreadable || state.progress.readProblem && state.routineReadFailures == 0) {
                    ProgressReadError(state, previous == AppScreen.ChooseTemporary)
                }
                checks.forEach { run -> key(run.id) { FinishCheckCard(state, run, checks.size == 1, scrollState) } }
                if (state.checkedFinishes.isNotEmpty()) CheckedFinishes(state, scrollState)
                PendingHomeEntry(state, returning = pending != null && !recordedLast)
                NameCorrectionLinks(state)

                paused.forEach { run ->
                    key(run.id) {
                        ActiveRoutineCard(state, run, scrollState)
                    }
                }
                val hasRunCards = paused.isNotEmpty() || checks.isNotEmpty() || state.checkedFinishes.isNotEmpty()
                if (hasRunCards) HorizontalDivider()
                if (choices.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.home_supporting_text),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
                if (!hasRunCards && choices.isNotEmpty()) HorizontalDivider()
                if (choices.isEmpty() && state.routineReadFailures == 0 && !state.progress.readProblem &&
                    state.personalNames?.groups.isNullOrEmpty()) {
                    Text(
                        text = stringResource(
                            if (!hasRunCards) R.string.no_routines_to_show else R.string.no_other_routines_to_show,
                        ),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else if (choices.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        choices.forEach { routine ->
                            RoutineCard(routine, returning = (previous as? AppScreen.RoutineStart)?.routineId == routine.id) {
                                state.openRoutine(routine.id)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Modifier.revealOnHome(
    state: VisualRoutinesState,
    scrollState: ScrollState,
    routineId: String,
    focusDescription: String? = null,
): Modifier {
    val request = state.homeReveal?.takeIf { it.routineId == routineId } ?: return this
    val view = LocalView.current
    val window = LocalWindowInfo.current
    val requester = remember { BringIntoViewRequester() }
    var size by remember { mutableStateOf(IntSize.Zero) }
    // A long warning can exceed the viewport. Keep the name and start of the message visible.
    LaunchedEffect(request, focusDescription) {
        ReaderReturn(view).use { pending ->
            val height = snapshotFlow { minOf(size.height, scrollState.viewportSize) }.first { it > 0 }
            if (state.homeReveal !== request || !pending.stillCurrent()) return@use
            requester.bringIntoView(Rect(0f, 0f, size.width.toFloat(), height.toFloat()))
            if (focusDescription != null && view.touchExplorationEnabled()) {
                // The confirmation dialog can still own the window during Home's first layout.
                snapshotFlow { window.isWindowFocused }.first { it }
                withFrameNanos { }
                if (state.homeReveal === request && pending.stillCurrent()) {
                    view.focusHomeTarget(request, focusDescription)
                }
            }
        }
        state.revealed(request)
    }
    return bringIntoViewRequester(requester).onSizeChanged { size = it }
}

@Composable
private fun FinishCheckCard(state: VisualRoutinesState, run: OpenRun, onlyCard: Boolean, scrollState: ScrollState) {
    val failure = state.failedFinishCheck?.takeIf { it.runId == run.id }
    val name = state.routine(run.routineId).name
    OutlinedCard(Modifier.fillMaxWidth().semantics { isTraversalGroup = true }) {
        Column(Modifier.padding(20.dp).revealOnHome(state, scrollState, run.routineId),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(name, Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleLarge)
            // Announce just the card the user chose. Other cards must not scroll the page away.
            key(failure) {
                val message = if (failure == null) R.string.finish_check_needed else R.string.finish_check_failed
                Text(stringResource(message), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.semantics {
                        if (onlyCard || failure != null) liveRegion = LiveRegionMode.Polite
                    })
            }
            val retry = stringResource(R.string.retry_read_routines_action)
            val label = if (onlyCard) null else stringResource(R.string.finish_check_retry_named, retry, name)
            val buttonLabel = if (label == null) Modifier else Modifier.semantics { contentDescription = label }
            val textLabel = if (label == null) Modifier else Modifier.semantics { hideFromAccessibility() }
            OutlinedButton(onClick = { state.retryFinishCheck(run) }, enabled = !state.progressBusy,
                modifier = Modifier.fillMaxWidth().sizeIn(minHeight = 52.dp).then(buttonLabel)) {
                Text(retry, textLabel)
            }
        }
    }
}

@Composable
private fun CheckedFinishes(state: VisualRoutinesState, scrollState: ScrollState) {
    val today = historyToday(state.historyClock ?: return)
    val weekdays = stringArrayResource(R.array.finish_check_weekdays)
    DisposableEffect(state) {
        onDispose { if (state.screen != AppScreen.Home) state.clearCheckedFinishes() }
    }
    for (finish in state.checkedFinishes) {
        val day = finish.entry.date
        val routine = state.routines.find { it.id == finish.entry.routineId } ?: continue
        // A weekday alone would be ambiguous for a run from a previous week.
        val whenDone = if (today.epochDay - day.epochDay in 0..6) {
            weekdays[day.calendar().get(Calendar.DAY_OF_WEEK) - 1]
        } else stringResource(R.string.finish_check_date, calendarLabels().short(day))
        val message = stringResource(
            if (finish.recorded) R.string.finish_check_recorded else R.string.finish_check_pending, whenDone,
        )
        val description = "${routine.name}\n$message"
        val request = state.homeReveal?.takeIf { it.routineId == routine.id }
        // Focus announces the selected result. Live regions would also announce unrelated finishes.
        Column(Modifier.revealOnHome(state, scrollState, routine.id, description)
            .homeFocusTarget(request, AnnotatedString(description)),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(routine.name, style = MaterialTheme.typography.titleMedium)
            Text(message)
        }
    }
}

@Composable
private fun ProgressReadError(state: VisualRoutinesState, returning: Boolean = false) {
    val temporary = state.screen == AppScreen.Home && state.temporaryChoices.isNotEmpty()
    val explanation = when {
        temporary -> stringResource(R.string.progress_unreadable) + "\n\n" + stringResource(R.string.temporary_choice)
        state.progress.unreadable -> stringResource(R.string.progress_unreadable)
        else -> stringResource(R.string.progress_read_failed)
    }
    RoutineFeedback(explanation, state.progress.readAttempts) {
        OutlinedButton(
            onClick = state::reloadProgress,
            modifier = Modifier.fillMaxWidth().sizeIn(minHeight = 52.dp),
        ) { Text(stringResource(R.string.retry_read_routines_action)) }
        if (temporary) {
            OutlinedButton(
                onClick = state::chooseTemporaryRoutine,
                modifier = Modifier.readerOnEntry(returning).fillMaxWidth().sizeIn(minHeight = 52.dp),
            ) { Text(stringResource(R.string.choose_without_saving)) }
        }
    }
}

@Composable
internal fun TemporaryRoutineChooser(state: VisualRoutinesState, previous: AppScreen.RoutineStart? = null) {
    RoutineIntro(stringResource(R.string.choose_without_saving), state::backHome) {
        Text(stringResource(R.string.home_supporting_text), style = MaterialTheme.typography.bodyLarge)
        state.temporaryChoices.forEach { routine ->
            RoutineCard(routine, returning = previous?.routineId == routine.id) { state.previewTemporary(routine.id) }
        }
    }
}

@Composable
private fun RoutineReadError(state: VisualRoutinesState) {
    RoutineFeedback(
        text = stringResource(R.string.personal_routines_read_failed),
        attempt = state.routineReadFailures,
    ) {
        OutlinedButton(
            onClick = state::retryRoutineLoad,
            modifier = Modifier.fillMaxWidth().sizeIn(minHeight = 52.dp),
        ) {
            Text(stringResource(R.string.retry_read_routines_action))
        }
    }
}

@Composable
internal fun SettingsToggle(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val stateText = stringResource(if (checked) R.string.setting_on else R.string.setting_off)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .sizeIn(minHeight = 48.dp)
            .clickable(
                role = Role.Switch,
                onClick = { onCheckedChange(!checked) },
            )
            .clearAndSetSemantics {
                contentDescription = "$label, $stateText"
                role = Role.Switch
                onClick {
                    onCheckedChange(!checked)
                    true
                }
            }
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = checked,
            onCheckedChange = null,
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ManageRoutinesScreen(
    state: VisualRoutinesState,
    scrollState: ScrollState = rememberScrollState(),
    previous: AppScreen? = null,
) {
    BackHandler(onBack = state::backHome)
    val backActionText = stringResource(R.string.back_action)
    val reorderRoutinesText = stringResource(R.string.reorder_routines_action)
    // Let Android resolve the same language as the editor, including fallback resources.
    val editorLanguage = RoutineReadingLanguage.forLanguageTag(stringResource(R.string.interface_language_tag))

    Scaffold(
        topBar = {
            TopAppBar(
                modifier = Modifier.semantics {
                    isTraversalGroup = true
                    traversalIndex = 0f
                },
                title = {
                    Text(
                        text = stringResource(R.string.manage_routines_title),
                        modifier = Modifier.semantics {
                            heading()
                            traversalIndex = 0f
                        },
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = state::backHome,
                        modifier = Modifier
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .semantics {
                                contentDescription = backActionText
                                traversalIndex = 1f
                            },
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = null,
                        )
                    }
                },
                actions = {
                    if (state.routineReadFailures == 0 && state.personalChoices.size > 1) {
                        IconButton(
                            onClick = state::openReorderRoutines,
                            modifier = Modifier
                                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                .readerOnEntry(previous == AppScreen.ReorderRoutines)
                                .semantics {
                                    contentDescription = reorderRoutinesText
                                    traversalIndex = 2f
                                },
                        ) {
                            Icon(Icons.Default.SwapVert, contentDescription = null)
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                    }
                },
            )
        },
        modifier = Modifier
            .statusBarsPadding()
            .semantics { isTraversalGroup = true },
    ) { padding ->
        ScreenSurface(
            modifier = Modifier
                .padding(padding)
                .semantics { traversalIndex = 1f },
            applySystemBarsPadding = false,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (state.routineReadFailures > 0) RoutineReadError(state)
                val blankLabel = stringResource(R.string.create_routine_accessible)
                val copyLabel = stringResource(R.string.copy_routine_accessible)
                OutlinedCard(shape = MaterialTheme.shapes.small) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            stringResource(R.string.create_routine_heading),
                            modifier = Modifier.semantics { heading() },
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Button(
                            onClick = { state.openCreateRoutineFromManage(editorLanguage) },
                            modifier = Modifier.fillMaxWidth().sizeIn(minHeight = 56.dp)
                                .readerOnEntry(previous is AppScreen.CreateRoutine &&
                                    previous.returnDestination == CreateRoutineReturnDestination.ManageRoutines)
                                .semantics { contentDescription = blankLabel },
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null)
                            Text(stringResource(R.string.create_routine_action),
                                Modifier.padding(start = 8.dp).semantics { hideFromAccessibility() })
                        }
                        OutlinedButton(
                            onClick = state::openCopyChooser,
                            enabled = state.canChooseCopySource,
                            modifier = Modifier.fillMaxWidth().sizeIn(minHeight = 56.dp)
                                .readerOnEntry(previous == AppScreen.ChooseRoutine)
                                .semantics { contentDescription = copyLabel },
                        ) {
                            Text(stringResource(R.string.copy_routine_action),
                                Modifier.semantics { hideFromAccessibility() })
                        }
                    }
                }
                if (state.routineReadFailures > 0) return@Column
                if (state.progress.readProblem) ProgressReadError(state)
                val userRoutines = state.personalChoices
                NameCorrectionLinks(state)
                if (state.userRoutineIds.isEmpty()) {
                    Text(
                        text = stringResource(R.string.no_personal_routines),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    userRoutines.forEach { routine ->
                        ManagedRoutineCard(
                            routine = routine,
                            canEdit = state.canEdit(routine.id),
                            returning = (previous as? AppScreen.EditRoutine)?.routineId == routine.id,
                            canResume = routine.id in state.progress.runs && !state.progress.unavailable(routine.id),
                            onEdit = { state.openEditRoutine(routine.id) },
                            onDelete = { state.requestDeleteRoutine(routine.id) },
                        )
                    }
                }
            }
        }
    }
}

// Each attempt has its own identity so even an identical retry produces a new live region.
private class RoutineMoveFeedback(val routineId: String, val text: String, val isError: Boolean)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReorderRoutinesScreen(state: VisualRoutinesState) {
    BackHandler(onBack = state::backToManageRoutines)
    val backActionText = stringResource(R.string.back_action)
    val routineMovedUp = stringResource(R.string.routine_moved_up_announcement)
    val routineMovedDown = stringResource(R.string.routine_moved_down_announcement)
    val notSaved = stringResource(R.string.routine_order_not_saved)
    val unconfirmed = stringResource(R.string.routine_order_unconfirmed)
    var feedback by remember { mutableStateOf<RoutineMoveFeedback?>(null) }
    val userRoutines = state.personalChoices

    fun move(routine: Routine, offset: Int) {
        val result = state.moveUserRoutine(routine.id, offset)
        val text = when (result) {
            RoutineMoveResult.Moved -> (if (offset < 0) routineMovedUp else routineMovedDown).format(routine.name)
            RoutineMoveResult.NotSaved -> notSaved
            RoutineMoveResult.Unconfirmed -> unconfirmed
            RoutineMoveResult.Ignored -> return
        }
        feedback = RoutineMoveFeedback(routine.id, text, isError = result != RoutineMoveResult.Moved)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                modifier = Modifier.semantics {
                    isTraversalGroup = true
                    traversalIndex = 0f
                },
                title = {
                    Text(
                        text = stringResource(R.string.reorder_routines_title),
                        modifier = Modifier.semantics {
                            heading()
                            traversalIndex = 0f
                        },
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = state::backToManageRoutines,
                        modifier = Modifier
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .semantics {
                                contentDescription = backActionText
                                traversalIndex = 1f
                            },
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    }
                },
            )
        },
        modifier = Modifier
            .statusBarsPadding()
            .semantics { isTraversalGroup = true },
    ) { padding ->
        ScreenSurface(
            modifier = Modifier
                .padding(padding)
                .semantics { traversalIndex = 1f },
            applySystemBarsPadding = false,
            applyTopContentPadding = false,
            applyBottomContentPadding = false,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                userRoutines.forEachIndexed { index, routine ->
                    key(routine.id) {
                        ReorderRoutineCard(
                            routine = routine,
                            canMoveUp = index > 0,
                            canMoveDown = index < userRoutines.lastIndex,
                            feedback = feedback?.takeIf { it.routineId == routine.id },
                            onMoveUp = { move(routine, -1) },
                            onMoveDown = { move(routine, 1) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ActiveRoutineCard(state: VisualRoutinesState, run: OpenRun, scrollState: ScrollState) {
    val session = run.session
    val routine = state.routine(run.routineId)
    val pausedRoutineText = stringResource(R.string.paused_routine)
    val resumeStep = routine.stepIndex(session.currentStepId) + 1
    val position = stepPositionText(resumeStep, routine.steps.size)
    val visibleProgress = stringResource(R.string.routine_progress, routine.name, position.visible)
    val name = languageTaggedText(routine.name, state.exampleLanguage(session))
    val description = buildAnnotatedString {
        append("$pausedRoutineText, ")
        append(name)
        append(". ${position.spoken}")
    }
    val focusRequest = state.homeReveal?.takeIf { it.routineId == routine.id && it.pausedRunId == run.id }
    OutlinedCard(
        colors = CardDefaults.outlinedCardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
        ),
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.fillMaxWidth().semantics { isTraversalGroup = true },
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier.revealOnHome(state, scrollState, routine.id, focusRequest?.let { description.text }),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(
                    modifier = Modifier.homeFocusTarget(focusRequest, description, isHeading = true),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = pausedRoutineText,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = visibleProgress,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
                if (run.withoutSaving || run.saveFailed) {
                    Text(
                        stringResource(if (run.withoutSaving) R.string.home_without_saving else R.string.home_save_failed),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Button(
                    onClick = { state.continueRoutine(run) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .sizeIn(minHeight = 52.dp),
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                    Text(
                        stringResource(R.string.resume_from_step, resumeStep),
                        modifier = Modifier.padding(start = 8.dp),
                        style = MaterialTheme.typography.labelLarge.copy(lineBreak = LineBreak.Heading),
                    )
                }
            }
            val issue = run.discard
            if (issue == null) {
                val discard = stringResource(R.string.discard_run_action)
                val label = name + AnnotatedString(". $discard")
                TextButton(
                    onClick = { state.requestReset(run) },
                    modifier = Modifier.sizeIn(minHeight = 48.dp).semantics {
                        if (label.spanStyles.isEmpty()) contentDescription = label.text else text = label
                    },
                ) {
                    Text(
                        discard,
                        if (label.spanStyles.isEmpty()) Modifier.semantics { hideFromAccessibility() }
                        else Modifier.clearAndSetSemantics {},
                    )
                }
            } else {
                RoutineFeedback(
                    stringResource(if (issue.uncertain) R.string.discard_unconfirmed else R.string.discard_failed),
                    issue,
                ) {
                    OutlinedButton(
                        onClick = { state.retryDiscard(run) },
                        modifier = Modifier.fillMaxWidth().sizeIn(minHeight = 48.dp),
                    ) { Text(stringResource(R.string.retry_discard)) }
                }
            }
        }
    }
}

@Composable
internal fun RoutineCard(
    routine: Routine,
    accessibilityLabel: String? = null,
    returning: Boolean = false,
    onClick: () -> Unit,
) {
    val stepCount = pluralStringResource(
        R.plurals.step_count,
        routine.steps.size,
        routine.steps.size,
    )
    // At a lazy list edge, the individual text nodes can be entirely outside
    // the viewport while a sliver of this clickable card is still exposed.
    val cardLabel = if (accessibilityLabel != null) Modifier.semantics {
        contentDescription = accessibilityLabel
    } else Modifier
    val textLabel = if (accessibilityLabel != null) Modifier.semantics { hideFromAccessibility() } else Modifier
    OutlinedCard(
        onClick = onClick,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier
            .fillMaxWidth()
            .sizeIn(minHeight = 92.dp)
            .readerOnEntry(returning)
            .then(cardLabel),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = routine.name,
                modifier = textLabel,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = stepCount,
                modifier = textLabel,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Keep the Home action recognizable within a single, non-interactive instruction. */
@Composable
internal fun discardRunGuidance(@StringRes message: Int): AnnotatedString {
    val discard = stringResource(R.string.discard_run_action)
    val hint = stringResource(message, discard)
    return buildAnnotatedString {
        append(hint)
        val start = hint.indexOf(discard)
        if (start >= 0) addStyle(SpanStyle(fontWeight = FontWeight.Bold), start, start + discard.length)
    }
}

@Composable
private fun ManagedRoutineCard(
    routine: Routine,
    canEdit: Boolean,
    returning: Boolean,
    canResume: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val stepCount = pluralStringResource(
        R.plurals.step_count,
        routine.steps.size,
        routine.steps.size,
    )
    val editRoutineText = stringResource(R.string.edit_routine_action, routine.name)
    val deleteRoutineText = stringResource(R.string.delete_routine_action, routine.name)
    OutlinedCard(
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.fillMaxWidth().semantics { isTraversalGroup = true },
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = routine.name,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.semantics { traversalIndex = 0f },
            )
            Text(
                text = stepCount,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics { traversalIndex = 1f },
            )
            if (canResume) {
                Text(
                    text = discardRunGuidance(R.string.active_routine_editing_unavailable),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.semantics { traversalIndex = 2f },
                )
            } else if (canEdit) {
                val excess = remember(routine.name) { routineNameLength(routine.name) - ROUTINE_NAME_LIMIT }
                if (excess > 0) {
                    Text(
                        pluralStringResource(R.plurals.name_legacy, excess, excess),
                        Modifier.semantics { traversalIndex = 1.5f },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .readerOnEntry(returning)
                            .semantics {
                                contentDescription = editRoutineText
                                traversalIndex = 2f
                            },
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null)
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .semantics {
                                contentDescription = deleteRoutineText
                                traversalIndex = 3f
                            },
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null)
                    }
                }
            }
        }
    }
}

@Composable
private fun ReorderRoutineCard(
    routine: Routine,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    feedback: RoutineMoveFeedback?,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
) {
    val stepCount = pluralStringResource(R.plurals.step_count, routine.steps.size, routine.steps.size)
    val moveUpText = stringResource(R.string.move_routine_up_action, routine.name)
    val moveDownText = stringResource(R.string.move_routine_down_action, routine.name)
    OutlinedCard(
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .padding(20.dp)
                .semantics { isTraversalGroup = true },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = routine.name,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.semantics { traversalIndex = 0f },
                )
                Text(
                    text = stepCount,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.semantics { traversalIndex = 1f },
                )
            }
            IconButton(
                onClick = onMoveUp,
                enabled = canMoveUp,
                modifier = Modifier
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .semantics {
                        contentDescription = moveUpText
                        traversalIndex = 2f
                    },
            ) {
                Icon(Icons.Default.KeyboardArrowUp, contentDescription = null)
            }
            IconButton(
                onClick = onMoveDown,
                enabled = canMoveDown,
                modifier = Modifier
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .semantics {
                        contentDescription = moveDownText
                        traversalIndex = 3f
                    },
            ) {
                Icon(Icons.Default.KeyboardArrowDown, contentDescription = null)
            }
        }
        if (feedback != null) {
            RoutineFeedback(
                text = feedback.text,
                attempt = feedback,
                isError = feedback.isError,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
            )
        }
    }
}

/** Reveal the result and retry together. Only the live region changes identity on each attempt. */
@Composable
internal fun RoutineFeedback(
    text: String,
    attempt: Any?,
    modifier: Modifier = Modifier,
    isError: Boolean = true,
    action: @Composable () -> Unit = {},
) {
    val requester = remember { BringIntoViewRequester() }
    Column(
        modifier = modifier.fillMaxWidth().bringIntoViewRequester(requester),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (attempt != null) {
            key(attempt) {
                LaunchedEffect(Unit) {
                    withFrameNanos { }
                    requester.bringIntoView()
                }
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }
        action()
    }
}
