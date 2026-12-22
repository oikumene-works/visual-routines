package io.github.ewoc2026.visualroutines

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ewoc2026.visualroutines.ui.theme.VisualRoutinesTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

@Composable
internal fun RoutineIntro(
    name: String,
    onBack: () -> Unit,
    horizontalPadding: Dp = 24.dp,
    scrollState: ScrollState = rememberScrollState(),
    content: @Composable () -> Unit,
) {
    BackHandler(onBack = onBack)
    val backActionText = stringResource(R.string.back_action)

    // A fixed bar can leave no room for Start when a long name wraps at large font sizes.
    ScreenSurface(applyTopContentPadding = false, applyBottomContentPadding = false, horizontalPadding = horizontalPadding) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(top = 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().semantics { isTraversalGroup = true },
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .semantics {
                            contentDescription = backActionText
                            traversalIndex = 1f
                        },
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                }
                Box(
                    modifier = Modifier.weight(1f).sizeIn(minHeight = 48.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(
                        text = name,
                        style = MaterialTheme.typography.titleLarge.copy(lineBreak = LineBreak.Heading),
                        modifier = Modifier.semantics {
                            heading()
                            traversalIndex = 0f
                        },
                    )
                }
            }
            content()
        }
    }
}

@Composable
internal fun StartScreen(
    state: VisualRoutinesState,
    routine: Routine,
    temporary: Boolean = false,
    returningFromHistory: Boolean = false,
) {
    RoutineIntro(routine.name, state::leaveStart) {
        Text(
            text = stringResource(R.string.routine_start_supporting_text),
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(
            text = pluralStringResource(
                R.plurals.step_count,
                routine.steps.size,
                routine.steps.size,
            ),
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            text = stringResource(if (temporary) R.string.temporary_start_note else R.string.routine_start_pause_note),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!temporary) RoutineHistoryEntry(state, routine.id, returningFromHistory)
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = { if (temporary) state.startTemporary(routine.id) else state.startRoutine(routine.id) },
            modifier = Modifier
                .fillMaxWidth()
                .sizeIn(minHeight = 56.dp),
        ) {
            Icon(Icons.Default.PlayArrow, contentDescription = null)
            Text(
                stringResource(if (temporary) R.string.start_without_saving else R.string.start_action),
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RunnerScreen(state: VisualRoutinesState) {
    val run = state.currentRun ?: return
    val session = run.session
    val accessibility = LocalAccessibilityManager.current
    val recovered = state.recoveredAt
    LaunchedEffect(recovered) {
        if (recovered != null) {
            delay(accessibility?.calculateRecommendedTimeoutMillis(5_000, containsText = true) ?: 5_000)
            state.clearRecovery(recovered)
        }
    }
    val routine = state.routine(session.routineId)
    val currentStepIndex = routine.stepIndex(session.currentStepId)
    val step = routine.steps[currentStepIndex]
    val exampleLanguage = state.exampleLanguage(session)
    val readingLanguage = exampleLanguage?.let { RoutineReadingLanguage.forLanguageTag(it) } ?: routine.readingLanguage
    val view = LocalView.current
    val position = stepPositionText(currentStepIndex + 1, routine.steps.size)
    val stepStatusText = when (session.statuses[step.id]) {
        StepStatus.DONE -> stringResource(R.string.step_status_done)
        StepStatus.SKIPPED -> stringResource(R.string.step_status_skipped)
        null -> null
    }
    val resolvedImage = step.image?.let { reference ->
        val painter = rememberStepImagePainter(reference.source, reference.assetId, ImportedImageStore.MAX_SIDE)
        val bundled = BundledImageLibrary.resolve(reference)
        val imageDescription = if (reference.semanticRole == RoutineImageSemanticRole.INFORMATIVE) {
            reference.descriptionOverride ?: bundled?.let { it.descriptionFor(readingLanguage) }
        } else null
        painter?.let { RunnerImagePresentation(contentDescription = imageDescription, painter = it) }
    }
    BackHandler(onBack = state::requestPause)
    KeepScreenAwake()

    // Changing steps replaces the pending request, even on a quick return with a new mark.
    // Observe Pause inside this request so Continue cannot launch another one.
    val enteringRunner = previousPage(step.id) == null
    val choosing = state.dialog is AppDialog.Record
    LaunchedEffect(routine.id, step.id, step.instruction, readingLanguage, position.spoken, stepStatusText, choosing) {
        if (choosing) return@LaunchedEffect
        ReaderReturn(view).use { reader ->
            val interrupted = withTimeoutOrNull(900) {
                snapshotFlow { state.dialog }.first { it != null }
            }
            if (interrupted != null || state.dialog != null) return@use
            // TalkBack can place its first focus on the routine title during the delay.
            if (!reader.stillCurrent() &&
                !(enteringRunner && !reader.hasTarget && view.hasReaderFocusOnHeading(routine.name))) return@use
            view.announceAccessibilityMessage(
                readingAnnouncement(position.spoken, step.instruction, readingLanguage, stepStatusText),
            )
        }
    }

    RunnerScreenContent(
        routineName = routine.name,
        exampleLanguage = exampleLanguage,
        stepId = step.id,
        stepPositionText = position.visible,
        spokenStepPosition = position.spoken,
        stepStatusText = stepStatusText,
        instruction = step.instruction,
        supportingInstruction = step.supportingInstruction,
        readingLanguage = readingLanguage,
        image = resolvedImage,
        canGoPrevious = currentStepIndex > 0,
        isLastStep = currentStepIndex == routine.steps.lastIndex,
        onPause = state::requestPause,
        onPrevious = state::previous,
        onSkip = state::skip,
        onDone = state::done,
        pauseOpen = state.dialog == AppDialog.Pause,
        progressMessage = when {
            run.saveFailed -> stringResource(R.string.progress_save_failed) + " " +
                stringResource(R.string.marks_unverified)
            recovered != null -> stringResource(R.string.progress_recovered)
            else -> null
        },
        progressFailed = run.saveFailed,
    )
}

internal enum class RunnerLayoutMode {
    STACKED,
    SIDE_BY_SIDE,
}

internal data class RunnerLayoutSpec(
    val mode: RunnerLayoutMode,
    val contentSpacing: Dp,
    val contentVerticalPadding: Dp,
    val maximumImageWidth: Dp,
    val maximumImageHeight: Dp,
    val fitImageToHeight: Boolean = false,
)

internal data class RunnerImagePresentation(
    val drawableResourceId: Int = 0,
    val painter: Painter? = null,
    val contentDescription: String?,
)

private val RunnerSideBySideMinimumWidth = 720.dp
private val RunnerSideBySideMaximumHeight = 600.dp
private val RunnerCompactHeight = 360.dp
private val RunnerCompactImageHeight = 180.dp
private val RunnerFittedMinimumWidth = 700.dp
private val RunnerFittedMinimumHeight = 96.dp

/** Uses the space left for the step after the fixed header and actions have been measured. */
internal fun runnerLayoutPolicy(
    availableSize: DpSize,
    hasImage: Boolean = true,
    density: Density = Density(1f),
): RunnerLayoutSpec {
    val compactHeight = availableSize.height < RunnerCompactHeight
    // Just below the usual split width, a weighted picture can wrap a short instruction
    // and still run below the viewport. Reserve a 3:2 box and let the text use the rest.
    if (hasImage && compactHeight && availableSize.height >= RunnerFittedMinimumHeight &&
        availableSize.width >= RunnerFittedMinimumWidth && availableSize.width < RunnerSideBySideMinimumWidth
    ) {
        val padding = 4.dp
        // Compose rounds each inset separately. One surplus pixel can make TalkBack
        // scroll back to the title instead of advancing from the image to Previous.
        val innerHeight = with(density) {
            (availableSize.height.roundToPx() - 2 * padding.roundToPx()).toDp()
        }
        val height = minOf(RunnerCompactImageHeight, innerHeight)
        return RunnerLayoutSpec(
            mode = RunnerLayoutMode.SIDE_BY_SIDE,
            contentSpacing = 12.dp,
            contentVerticalPadding = padding,
            maximumImageWidth = height * 1.5f,
            maximumImageHeight = height,
            fitImageToHeight = true,
        )
    }
    val sideBySide = hasImage && availableSize.width >= RunnerSideBySideMinimumWidth &&
        availableSize.height <= RunnerSideBySideMaximumHeight
    return RunnerLayoutSpec(
        mode = if (sideBySide) RunnerLayoutMode.SIDE_BY_SIDE else RunnerLayoutMode.STACKED,
        contentSpacing = if (compactHeight) 12.dp else 24.dp,
        contentVerticalPadding = if (compactHeight) 12.dp else 28.dp,
        maximumImageWidth = if (sideBySide) 400.dp else 520.dp,
        maximumImageHeight = when {
            compactHeight -> RunnerCompactImageHeight
            sideBySide -> 360.dp
            else -> 390.dp
        },
    )
}

@Composable
internal fun RunnerScreenContent(
    routineName: String,
    stepPositionText: String,
    stepStatusText: String?,
    instruction: String,
    supportingInstruction: String?,
    image: RunnerImagePresentation?,
    canGoPrevious: Boolean,
    onPause: () -> Unit,
    onPrevious: () -> Unit,
    onSkip: () -> Unit,
    onDone: () -> Unit,
    readingLanguage: RoutineReadingLanguage = RoutineReadingLanguage.TalkBackDefault,
    pauseOpen: Boolean = false,
    isLastStep: Boolean = false,
    spokenStepPosition: String = stepPositionText,
    progressMessage: String? = null,
    progressFailed: Boolean = false,
    stepId: String = stepPositionText,
    exampleLanguage: String? = null,
) {
    Scaffold(
        bottomBar = {
            RunnerActions(
                canGoPrevious = canGoPrevious,
                isLastStep = isLastStep,
                onPrevious = onPrevious,
                onSkip = onSkip,
                onDone = onDone,
                modifier = Modifier.semantics { traversalIndex = 2f },
            )
        },
        modifier = Modifier
            .statusBarsPadding()
            .semantics { isTraversalGroup = true },
    ) { padding ->
        RunnerFrame(routineName, exampleLanguage, onPause, Modifier.fillMaxSize().padding(padding)) { expandedHeader ->
            RunnerBody(
                stepId = stepId,
                stepPositionText = stepPositionText,
                spokenStepPosition = spokenStepPosition,
                stepStatusText = stepStatusText,
                instruction = instruction,
                supportingInstruction = supportingInstruction,
                readingLanguage = readingLanguage,
                image = image,
                modifier = Modifier.fillMaxSize().semantics { traversalIndex = 1f },
                expandedHeader = expandedHeader,
                pauseOpen = pauseOpen,
                progressMessage = progressMessage,
                progressFailed = progressFailed,
            )
        }
    }
}

@Composable
private fun RunnerFrame(
    name: String,
    exampleLanguage: String?,
    onHome: () -> Unit,
    modifier: Modifier,
    body: @Composable ((@Composable () -> Unit)?) -> Unit,
) {
    BoxWithConstraints(modifier) {
        val home = stringResource(R.string.runner_home_action)
        val measure = rememberTextMeasurer()
        val titleStyle = MaterialTheme.typography.titleLarge
        val actionStyle = MaterialTheme.typography.labelLarge
        val titleText = languageTaggedText(name, exampleLanguage)
        val titleSize = measure.measure(titleText, titleStyle, softWrap = false)
        val labelSize = measure.measure(home, actionStyle, softWrap = false)
        val inset = 16.dp
        val buttonPadding = 12.dp
        val stacked = with(LocalDensity.current) {
            val buttonWidth = maxOf(64.dp.roundToPx(), labelSize.size.width + 2 * buttonPadding.roundToPx())
            titleSize.lineCount > 1 || titleSize.size.width + 12.dp.roundToPx() + buttonWidth +
                2 * inset.roundToPx() > constraints.maxWidth
        }
        val title: @Composable () -> Unit = {
            Text(titleText, style = titleStyle, modifier = Modifier.semantics { heading() })
        }
        val exit: @Composable () -> Unit = {
            TextButton(
                onClick = onHome,
                modifier = Modifier.sizeIn(minWidth = 64.dp, minHeight = 48.dp),
                contentPadding = PaddingValues(horizontal = buttonPadding, vertical = 8.dp),
            ) {
                Text(home, style = actionStyle, softWrap = false)
            }
        }
        if (stacked) {
            // A long fixed header can consume the whole step area in landscape.
            body {
                title()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { exit() }
            }
        } else {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth().sizeIn(minHeight = 64.dp)
                        .padding(horizontal = inset).semantics { traversalIndex = 0f },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    title()
                    exit()
                }
                body(null)
            }
        }
    }
}

@Composable
internal fun RunnerBody(
    stepPositionText: String,
    stepStatusText: String?,
    instruction: String,
    supportingInstruction: String?,
    image: RunnerImagePresentation?,
    modifier: Modifier = Modifier,
    readingLanguage: RoutineReadingLanguage = RoutineReadingLanguage.TalkBackDefault,
    expandedHeader: (@Composable () -> Unit)? = null,
    pauseOpen: Boolean = false,
    spokenStepPosition: String = stepPositionText,
    progressMessage: String? = null,
    progressFailed: Boolean = false,
    stepId: String = stepPositionText,
) {
    BoxWithConstraints(
        modifier = modifier,
        contentAlignment = Alignment.TopCenter,
    ) {
        val layoutSpec = runnerLayoutPolicy(
            DpSize(maxWidth, maxHeight),
            hasImage = image != null,
            density = LocalDensity.current,
        )
        val compact = maxHeight < RunnerCompactHeight
        val stepSpacing = when {
            layoutSpec.fitImageToHeight -> 4.dp
            compact && expandedHeader != null -> 6.dp
            else -> layoutSpec.contentSpacing
        }
        val layoutMode = layoutSpec.mode
        // Change just the scroll position. Keep the action buttons and reader targets in place.
        val scroll = key(stepId) { rememberScrollState() }
        val start = remember { InstructionStart() }
        val view = LocalView.current
        LaunchedEffect(scroll, pauseOpen) {
            if (pauseOpen || (!compact && expandedHeader == null)) return@LaunchedEffect
            val initial = scroll.value
            ReaderReturn(view).use { request ->
                // A scrolling title can hide the instruction. A visible passage already has
                // the reader's place, including when the Home confirmation is dismissed.
                withFrameNanos { }
                if (scroll.value != initial || scroll.isScrollInProgress || !request.stillCurrent()) return@use
                start.reveal(scroll.viewportSize, preservePlace = initial > 0)
            }
        }
        val instructionStyle = if (compact) {
            MaterialTheme.typography.headlineLarge.copy(
                fontSize = 30.sp,
                lineHeight = 38.sp,
            )
        } else {
            MaterialTheme.typography.headlineLarge.copy(
                fontSize = 34.sp,
                lineHeight = 43.sp,
            )
        }
        Column(
            modifier = Modifier
                .widthIn(max = if (layoutMode == RunnerLayoutMode.SIDE_BY_SIDE) 1040.dp else 680.dp)
                .fillMaxWidth()
                .verticalScroll(scroll)
                .padding(horizontal = 24.dp, vertical = layoutSpec.contentVerticalPadding)
                .testTag(
                    when (layoutMode) {
                        RunnerLayoutMode.STACKED -> "runner-layout-stacked"
                        RunnerLayoutMode.SIDE_BY_SIDE -> "runner-layout-side-by-side"
                    },
                ),
        ) {
            if (expandedHeader != null) {
                expandedHeader()
                Spacer(Modifier.height(stepSpacing))
            }
            if (progressMessage != null) {
                Text(
                    text = progressMessage, style = MaterialTheme.typography.bodyMedium,
                    color = if (progressFailed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                )
                Spacer(Modifier.height(stepSpacing))
            }
            when (layoutMode) {
                RunnerLayoutMode.STACKED -> {
                    RunnerTextContent(
                        stepPositionText = stepPositionText,
                        spokenStepPosition = spokenStepPosition,
                        stepStatusText = stepStatusText,
                        instruction = instruction,
                        supportingInstruction = supportingInstruction,
                        readingLanguage = readingLanguage,
                        instructionStyle = instructionStyle,
                        compact = compact,
                        start = start,
                        spacing = stepSpacing,
                    )
                    image?.let {
                        Spacer(Modifier.height(layoutSpec.contentSpacing))
                        RunnerStepImage(
                            image = it,
                            readingLanguage = readingLanguage,
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .sizeIn(
                                    maxWidth = layoutSpec.maximumImageWidth,
                                    maxHeight = layoutSpec.maximumImageHeight,
                                )
                                .fillMaxWidth(),
                        )
                    }
                }
                RunnerLayoutMode.SIDE_BY_SIDE -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(layoutSpec.contentSpacing),
                        verticalAlignment = Alignment.Top,
                    ) {
                        RunnerTextContent(
                            stepPositionText = stepPositionText,
                            spokenStepPosition = spokenStepPosition,
                            stepStatusText = stepStatusText,
                            instruction = instruction,
                            supportingInstruction = supportingInstruction,
                            readingLanguage = readingLanguage,
                            instructionStyle = instructionStyle,
                            compact = compact,
                            start = start,
                            spacing = stepSpacing,
                            modifier = Modifier
                                .weight(1.25f)
                                .semantics { isTraversalGroup = true }
                                .testTag("runner-text-column"),
                        )
                        RunnerStepImage(
                            image = requireNotNull(image),
                            readingLanguage = readingLanguage,
                            modifier = if (layoutSpec.fitImageToHeight) {
                                Modifier.size(layoutSpec.maximumImageWidth, layoutSpec.maximumImageHeight)
                            } else {
                                Modifier.weight(0.85f).sizeIn(
                                    maxWidth = layoutSpec.maximumImageWidth,
                                    maxHeight = layoutSpec.maximumImageHeight,
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}

/** Layout measurements belong to the same instruction even if its image loads later. */
private class InstructionStart {
    val requester = BringIntoViewRequester()
    var firstLine = 0
    var coordinates: LayoutCoordinates? = null

    suspend fun reveal(viewport: Int, preservePlace: Boolean) {
        val text = coordinates?.takeIf { it.isAttached } ?: return
        val visible = text.boundsInRoot().height
        if (preservePlace && visible > 0f) return
        // Keep the number and mark above the instruction. Show the entire instruction
        // when it fits, and give the first line priority in an unusually short window.
        val available = viewport - text.positionInParent().y.toInt()
        val height = if (text.size.height <= available) text.size.height else minOf(firstLine, viewport)
        if (visible < height) requester.bringIntoView(Rect(0f, 0f, 1f, height.toFloat()))
    }
}

@Composable
private fun RunnerTextContent(
    stepPositionText: String,
    spokenStepPosition: String,
    stepStatusText: String?,
    instruction: String,
    supportingInstruction: String?,
    readingLanguage: RoutineReadingLanguage,
    instructionStyle: androidx.compose.ui.text.TextStyle,
    compact: Boolean,
    start: InstructionStart,
    spacing: Dp,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(spacing),
    ) {
        // In a short viewport keep the mark beside the position when it fits.
        FlowRow(
            maxItemsInEachRow = if (compact) 2 else 1,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(spacing),
        ) {
            Text(
                text = stepPositionText,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.semantics {
                    heading()
                    if (spokenStepPosition != stepPositionText) contentDescription = spokenStepPosition
                },
            )
            stepStatusText?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(
            text = readingText(instruction, readingLanguage),
            modifier = Modifier.bringIntoViewRequester(start.requester)
                .onGloballyPositioned { start.coordinates = it },
            style = instructionStyle,
            fontWeight = FontWeight.SemiBold,
            onTextLayout = { start.firstLine = it.getLineBottom(0).toInt() },
        )
        supportingInstruction?.let {
            Text(text = readingText(it, readingLanguage), style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun RunnerStepImage(
    image: RunnerImagePresentation,
    readingLanguage: RoutineReadingLanguage,
    modifier: Modifier = Modifier,
) {
    // Image's plain contentDescription cannot carry a locale. Give the same image
    // one annotated label when a language was chosen, keeping the default path intact.
    val description = image.contentDescription
    val tagged = description != null && readingLanguage.languageTag != null
    Image(
        painter = image.painter ?: painterResource(image.drawableResourceId),
        contentDescription = if (tagged) null else description,
        modifier = modifier.testTag("runner-step-image").then(
            if (tagged) Modifier.semantics {
                role = Role.Image
                text = readingText(description, readingLanguage)
            } else Modifier,
        ),
        contentScale = ContentScale.Fit,
    )
}

@Preview(name = "Compact phone", widthDp = 360, heightDp = 720, showBackground = true)
@Preview(name = "Short landscape", widthDp = 900, heightDp = 430, showBackground = true)
@Preview(name = "Generic tablet", widthDp = 800, heightDp = 1280, showBackground = true)
@Preview(name = "Generic tablet landscape", widthDp = 1280, heightDp = 800, showBackground = true)
@Preview(
    name = "Phone at font scale 2.0",
    widthDp = 412,
    heightDp = 915,
    fontScale = 2f,
    showBackground = true,
)
@Preview(
    name = "Short landscape at font scale 2.0",
    widthDp = 832,
    heightDp = 384,
    fontScale = 2f,
    showBackground = true,
)
@Composable
private fun RunnerScreenPreview() {
    VisualRoutinesTheme {
        RunnerScreenContent(
            routineName = "Change bed linen",
            stepPositionText = "Step 2 of 9",
            stepStatusText = null,
            instruction = "Take the duvet out of the duvet cover without losing the corners.",
            supportingInstruction = "Put the old cover with the other laundry.",
            image = RunnerImagePresentation(
                drawableResourceId = R.drawable.bed_linen_remove_duvet_cover,
                contentDescription = "Two hands separate a white duvet from a gray duvet cover on a bed.",
            ),
            canGoPrevious = true,
            onPause = {},
            onPrevious = {},
            onSkip = {},
            onDone = {},
        )
    }
}

@Preview(name = "Unresolved image fallback", widthDp = 384, heightDp = 832, showBackground = true)
@Composable
private fun RunnerMissingImagePreview() {
    VisualRoutinesTheme {
        RunnerScreenContent(
            routineName = "Change bed linen",
            stepPositionText = "Step 4 of 9",
            stepStatusText = null,
            instruction = "Keep following this complete instruction even when the optional image is unavailable.",
            supportingInstruction = "No placeholder or empty image area should appear.",
            image = null,
            canGoPrevious = true,
            onPause = {},
            onPrevious = {},
            onSkip = {},
            onDone = {},
        )
    }
}

@Composable
private fun RunnerActions(
    canGoPrevious: Boolean,
    isLastStep: Boolean,
    onPrevious: () -> Unit,
    onSkip: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val skipStepAction = stringResource(R.string.skip_step_action)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedButton(
                onClick = onPrevious,
                enabled = canGoPrevious,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                modifier = Modifier
                    .weight(1f)
                    .sizeIn(minHeight = 52.dp),
            ) {
                Text(stringResource(R.string.previous_action))
            }
            OutlinedButton(
                onClick = onSkip,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                modifier = Modifier
                    .weight(1f)
                    .sizeIn(minHeight = 52.dp)
                    .semantics { contentDescription = skipStepAction },
            ) {
                Text(stringResource(R.string.skip_action), Modifier.semantics { hideFromAccessibility() })
            }
        }
        Button(
            onClick = onDone,
            modifier = Modifier
                .fillMaxWidth()
                .sizeIn(minHeight = 60.dp),
        ) {
            Icon(Icons.Default.Check, contentDescription = null)
            Text(
                text = stringResource(if (isLastStep) R.string.done_action else R.string.done_next_action),
                modifier = Modifier.padding(start = 8.dp).width(IntrinsicSize.Max),
                style = MaterialTheme.typography.titleMedium.copy(lineBreak = LineBreak.Heading),
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
internal fun CompleteScreen(state: VisualRoutinesState, routine: Routine) {
    val requestHome = state::backFromFinish
    BackHandler(onBack = requestHome)
    val finish = state.recordingFinish
    val combined = finish == RecordingFinish.Off ||
        (finish is RecordingFinish.Attempt && finish.result == RecordingResult.Recorded)
    ScreenSurface(applyTopContentPadding = false, applyBottomContentPadding = false) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(vertical = 28.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = languageTaggedText(routine.name, state.completedExampleLanguage),
                style = MaterialTheme.typography.titleLarge.copy(lineBreak = LineBreak.Heading),
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().semantics { heading() },
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.complete_status),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().semantics { if (combined) hideFromAccessibility() },
            )
            if (finish != null) key(finish) {
                Spacer(Modifier.height(8.dp))
                RecordingStatus(finish, state.progressBusy)
            }
            if (state.showFinishWarning) {
                Spacer(Modifier.height(16.dp))
                Text(
                    text = discardRunGuidance(R.string.finish_removal_unconfirmed),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            Spacer(Modifier.height(32.dp))
            if (finish == RecordingFinish.Saving) return@Column
            if (finish != null && finish.needsAttention()) {
                val result = (finish as? RecordingFinish.Attempt)?.result
                val action = when {
                    finish is RecordingFinish.Unavailable -> R.string.retry_read_routines_action
                    result == RecordingResult.Uncertain -> R.string.check_recording
                    else -> R.string.retry_recording
                }
                Button(
                    onClick = { state.resolveRecording(finish) },
                    enabled = !state.progressBusy,
                    modifier = Modifier.fillMaxWidth().sizeIn(minHeight = 56.dp),
                ) {
                    FinishActionLabel(stringResource(action))
                }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = requestHome,
                    enabled = !state.progressBusy,
                    modifier = Modifier.fillMaxWidth().sizeIn(minHeight = 52.dp),
                ) {
                    FinishActionLabel(stringResource(if (result == RecordingResult.Pending)
                        R.string.leave_pending else R.string.go_to_home))
                }
                return@Column
            }
            Button(
                onClick = requestHome,
                modifier = Modifier
                    .fillMaxWidth()
                    .sizeIn(minHeight = 56.dp),
            ) {
                FinishActionLabel(stringResource(R.string.return_to_routine_list_action))
            }
            // A recovered saved run must be resumed or explicitly discarded before another start.
            if (routine.id !in state.progress.runs && !state.progress.unavailable(routine.id)) {
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { state.runAgain(routine.id) },
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.primary,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .sizeIn(minHeight = 52.dp),
                ) {
                    FinishActionLabel(stringResource(R.string.repeat_this_routine_action))
                }
            }
        }
    }
}

@Composable
private fun RecordingStatus(finish: RecordingFinish, busy: Boolean) {
    var slow by remember(busy) { mutableStateOf(false) }
    LaunchedEffect(busy) {
        // A settings recheck can still end without permission to record.
        if (busy && finish !is RecordingFinish.Unavailable) {
            delay(500)
            slow = true
        }
    }
    val message = when (val displayed = if (slow) RecordingFinish.Saving else finish) {
        RecordingFinish.Off -> R.string.recording_off
        RecordingFinish.Unsaved -> R.string.recording_unsaved
        RecordingFinish.Declined -> R.string.recording_declined
        is RecordingFinish.Unavailable -> R.string.recording_unavailable
        RecordingFinish.Saving -> if (slow) R.string.recording_in_progress else return
        is RecordingFinish.Attempt -> when (displayed.result) {
            RecordingResult.Recorded -> R.string.recording_success
            RecordingResult.Pending -> R.string.recording_pending
            RecordingResult.NotSaved -> R.string.recording_failed
            RecordingResult.Uncertain -> R.string.recording_uncertain
            RecordingResult.Expired -> R.string.recording_expired
        }
    }
    val risk = message == R.string.recording_uncertain && finish is RecordingFinish.Attempt && finish.atRisk
    // Keep the two visible lines. For a known outcome the live region speaks
    // both sentences together, so its update cannot cut off the first one.
    val status = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }
    val spoken = when (message) {
        R.string.recording_off -> stringResource(R.string.recording_off_spoken)
        R.string.recording_success -> stringResource(R.string.recording_success)
        else -> null
    }
    Text(
        text = stringResource(message) + if (risk) "\n\n" + stringResource(R.string.recording_unverified_loss) else "",
        style = MaterialTheme.typography.bodyLarge,
        textAlign = TextAlign.Center,
        modifier = if (spoken == null) status else status.spokenText("${stringResource(R.string.complete_status)}. $spoken"),
    )
}

@Composable
private fun FinishActionLabel(label: String) {
    Text(
        text = label,
        modifier = Modifier.fillMaxWidth(),
        style = MaterialTheme.typography.labelLarge.copy(lineBreak = LineBreak.Heading),
        textAlign = TextAlign.Center,
    )
}
