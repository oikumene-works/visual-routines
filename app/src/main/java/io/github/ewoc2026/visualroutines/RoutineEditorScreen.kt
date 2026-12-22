package io.github.ewoc2026.visualroutines

import android.app.Activity
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.graphics.Typeface
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import java.util.UUID
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.yield
import android.util.TypedValue
import android.view.View
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.appcompat.widget.AppCompatButton as AndroidButton
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.doOnNextLayout
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CreateRoutineScreen(
    state: VisualRoutinesState,
    draft: CreateRoutineDraft,
    copying: Boolean,
    onEditorExit: () -> Unit,
) {
    RoutineEditorScreen(
        state = state,
        draft = draft,
        existing = false,
        copying = copying,
        title = stringResource(R.string.create_routine_title),
        onEditorExit = onEditorExit,
        onCancel = state::cancelCreateRoutine,
        onSave = state::createRoutine,
    )
}

@Composable
internal fun EditRoutineScreen(
    state: VisualRoutinesState,
    routineId: String,
    draft: CreateRoutineDraft,
    onEditorExit: () -> Unit,
) {
    RoutineEditorScreen(
        state = state,
        draft = draft,
        existing = true,
        copying = false,
        title = stringResource(R.string.edit_routine_title),
        onEditorExit = onEditorExit,
        onCancel = state::cancelEditRoutine,
        onSave = { title, steps, language ->
            state.updateRoutine(routineId, title, steps, language)
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun RoutineEditorScreen(
    state: VisualRoutinesState,
    draft: CreateRoutineDraft,
    existing: Boolean,
    copying: Boolean,
    title: String,
    onEditorExit: () -> Unit,
    onCancel: () -> Unit,
    onSave: (String, List<RoutineStepContent>, RoutineReadingLanguage) -> Boolean,
) {
    val backActionText = stringResource(R.string.back_action)
    val stepsKey = draft.editorStateKey()
    var routineName by rememberSaveable(draft.title) { mutableStateOf(draft.title) }
    var readingLanguage by rememberSaveable(draft.readingLanguage) { mutableStateOf(draft.readingLanguage) }
    var editorSteps by rememberSaveable(
        stepsKey,
        stateSaver = editorStepsSaver,
    ) {
        mutableStateOf(draft.steps.map(RoutineStepContent::toEditorStep))
    }
    val context = LocalContext.current
    val application = context.applicationContext as? VisualRoutinesApplication
    val imageStore = application?.importedImages
    val imageDraftId = rememberSaveable(stepsKey) { UUID.randomUUID().toString() }
    var nameRejection by remember(imageDraftId) { mutableIntStateOf(0) }
    val nameError = if (nameRejection > 0) state.nameProblem?.let { nameProblemText(it) } else null
    var saveFailures by rememberSaveable(imageDraftId) { mutableIntStateOf(0) }
    var saveUnconfirmed by rememberSaveable(imageDraftId) { mutableStateOf(false) }
    var exitRisk by rememberSaveable(imageDraftId) { mutableStateOf<EditorExitRisk?>(null) }
    var imageStoreReady by remember { mutableStateOf(false) }
    var pendingImageUri by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingImageStepId by rememberSaveable { mutableStateOf<String?>(null) }
    var importError by rememberSaveable { mutableStateOf<ImageChoiceError?>(null) }
    var importAttempt by remember { mutableIntStateOf(0) }
    val importBusy = pendingImageUri != null
    var chooserStepId by rememberSaveable(stepsKey) { mutableStateOf<String?>(null) }
    var cancelledChooser by remember { mutableStateOf<String?>(null) }
    var pendingEditorFeedback by remember { mutableStateOf<EditorFeedback?>(null) }
    var displayedEditorFeedback by remember { mutableStateOf<EditorFeedback?>(null) }
    var editorFeedbackToken by remember { mutableIntStateOf(0) }
    val editorScrollState = rememberScrollState()
    val form = remember { EditorBounds() }
    val feedbackStyle = MaterialTheme.typography.bodyMedium
    val feedbackMeasure = rememberTextMeasurer()
    val stepSpacing = 16.dp
    val gap = with(LocalDensity.current) { stepSpacing.roundToPx() }
    val rows = editorSteps.map { step -> key(step.id) { remember { StepLayout() } } }
    val host = LocalView.current
    val scope = rememberCoroutineScope()
    val imeVisible = WindowInsets.isImeVisible
    val minimumFeedback = if (imeVisible) 0.dp else 24.dp
    val minimumFeedbackPx = with(LocalDensity.current) { minimumFeedback.roundToPx() }
    val keyboard = LocalSoftwareKeyboardController.current
    val canSave = !importBusy && routineName.isNotBlank() &&
        editorSteps.isNotEmpty() &&
        editorSteps.all(EditorStep::canSave)
    val resources = LocalResources.current

    fun movedAnnouncement(position: Int): String {
        val tag = resources.getString(R.string.interface_language_tag)
        val (current, total) = movedStepNumbers(tag, position, editorSteps.size)
        return resources.getString(R.string.step_moved_announcement, current, total)
    }

    fun finishEditor(recheckSave: Boolean) {
        imageStore?.finishDraft(imageDraftId)
        val catalog = state.catalogOnEditorExit(recheckSave)
        imageStore?.collect(catalog)
        onEditorExit()
    }

    fun leaveEditor() {
        finishEditor(recheckSave = saveUnconfirmed)
        onCancel()
    }

    fun requestExit() {
        if (importBusy || exitRisk != null) return
        val risk = draft.exitRisk(existing, routineName, readingLanguage, editorSteps, saveUnconfirmed)
        if (risk == null) leaveEditor() else exitRisk = risk
    }

    fun clearStepFeedback() {
        pendingEditorFeedback = null
        displayedEditorFeedback = null
    }

    fun saveEditor() {
        clearStepFeedback()
        val steps = editorSteps.map(EditorStep::toRoutineStepContent)
        if (onSave(routineName, steps, readingLanguage)) {
            finishEditor(recheckSave = false)
        } else if (state.nameProblem != null) {
            nameRejection++
            saveFailures = 0
        } else {
            // A failed retry cannot disprove an earlier unconfirmed write.
            if (state.userRoutineLoadError?.mayHaveCommitted == true) saveUnconfirmed = true
            saveFailures++
        }
    }

    fun closeChooser(cancelled: Boolean = true) {
        if (importBusy) return
        cancelledChooser = chooserStepId.takeIf { cancelled }
        chooserStepId = null
        pendingImageStepId = null
        importError = null
    }

    // Retry draft preparation on the next import if the device was short of space.
    LaunchedEffect(imageDraftId, pendingImageUri) {
        if (imageStore != null && !imageStoreReady) {
            val pins = editorSteps.mapNotNull { it.image ?: it.removedImage }
                .filter { it.source == RoutineImageSource.IMPORTED }.mapTo(mutableSetOf()) { it.assetId }
            try {
                withContext(Dispatchers.IO) { imageStore.beginDraft(imageDraftId, pins) }
                imageStoreReady = true
            } catch (_: ImageImportException) {
                if (pendingImageUri != null) {
                    importError = ImageChoiceError.Storage
                    pendingImageUri = null
                    pendingImageStepId = null
                }
            }
        }
    }
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = result.data?.data
        if (result.resultCode == Activity.RESULT_OK && uri != null && pendingImageStepId != null) {
            pendingImageUri = uri.toString()
        } else {
            pendingImageStepId = null
        }
    }

    BackHandler(enabled = importBusy) { /* Keep the draft mounted until import has a result. */ }
    BackHandler(enabled = !importBusy && exitRisk == null) {
        when {
            imeVisible -> keyboard?.hide()
            chooserStepId != null -> closeChooser()
            else -> requestExit()
        }
    }

    // Keep action results visible while scrolling. Once writing resumes,
    // give the space above a landscape keyboard back to the active line.
    LaunchedEffect(imeVisible) {
        if (imeVisible) clearStepFeedback()
    }

    LaunchedEffect(pendingEditorFeedback?.token) {
        pendingEditorFeedback?.let { feedback ->
            displayedEditorFeedback = null
            withFrameNanos { }
            displayedEditorFeedback = feedback
        }
    }

    fun publishEditorFeedback(message: String) {
        editorFeedbackToken += 1
        pendingEditorFeedback = EditorFeedback(message, editorFeedbackToken)
    }

    fun moveStep(from: Int, to: Int) {
        // A single clipped frame can make TalkBack abandon the button. Account for the
        // whole adjacent step (including any image) and the wrapped result before swapping.
        val message = movedAnnouncement(to + 1)
        val shift = (rows[to].height + gap) * (to - from)
        val destination = form.destination(rows[from].controls, editorScrollState, shift) { width ->
            feedbackMeasure.measure(message, feedbackStyle, constraints = Constraints(maxWidth = width))
                .size.height.coerceAtLeast(minimumFeedbackPx)
        }
        editorSteps = editorSteps.moved(from, to)
        publishEditorFeedback(message)
        if (destination == null) return
        val move = pendingEditorFeedback
        // Capture the reader now, then scroll with the reorder unless the user has moved on.
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            ReaderReturn(host).use { reader ->
                yield()
                if (pendingEditorFeedback === move && host.hasWindowFocus() && reader.stillCurrent()) {
                    editorScrollState.scrollTo(destination)
                }
            }
        }
    }

    fun selectImage(index: Int, image: EditorStepImage, name: String) {
        val previous = editorSteps[index].image
        if (previous?.source == image.source && previous.assetId == image.assetId) return
        editorSteps = editorSteps.updated(index) { it.copy(image = image, removedImage = null) }
        publishEditorFeedback(
            resources.getString(
                if (previous == null) R.string.step_image_selected_announcement
                else R.string.step_image_replaced_announcement,
                index + 1,
                name,
            ),
        )
    }

    LaunchedEffect(pendingImageUri, imageStoreReady) {
        val uri = pendingImageUri ?: return@LaunchedEffect
        if (!imageStoreReady || imageStore == null) return@LaunchedEffect
        try {
            val id = withContext(Dispatchers.IO) {
                imageStore.importImage(imageDraftId) { context.contentResolver.openInputStream(Uri.parse(uri)) }
            }
            val index = editorSteps.indexOfFirst { it.id == pendingImageStepId }
            if (index >= 0) {
                selectImage(
                    index,
                    EditorStepImage(RoutineImageSource.IMPORTED, id),
                    resources.getString(R.string.local_image_name),
                )
                chooserStepId = null
            }
            importError = null
        } catch (error: ImageImportException) {
            importError = when (error.failure) {
                ImageImportFailure.UNREADABLE -> ImageChoiceError.Unreadable
                ImageImportFailure.UNSUPPORTED -> ImageChoiceError.Unsupported
                ImageImportFailure.TOO_LARGE -> ImageChoiceError.TooLarge
                ImageImportFailure.STORAGE -> ImageChoiceError.Storage
            }
        }
        pendingImageUri = null
        pendingImageStepId = null
    }

    val chooserStepIndex = chooserStepId?.let { stepId ->
        editorSteps.indexOfFirst { it.id == stepId }.takeIf { it >= 0 }
    }
    if (chooserStepIndex != null) {
        val chooserStep = editorSteps[chooserStepIndex]
        BundledImageChooserScreen(
            stepNumber = chooserStepIndex + 1,
            currentImage = chooserStep.image,
            onCancel = { closeChooser() },
            importing = importBusy,
            importError = importError,
            attempt = importAttempt,
            canImport = imageStore != null,
            onSelectLocal = {
                importAttempt++
                pendingImageStepId = chooserStep.id
                importError = null
                try {
                    imagePicker.launch(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "image/*"
                        putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("image/jpeg", "image/png"))
                        putExtra(Intent.EXTRA_LOCAL_ONLY, true)
                    })
                } catch (_: android.content.ActivityNotFoundException) {
                    pendingImageStepId = null
                    importError = ImageChoiceError.Picker
                } catch (_: SecurityException) {
                    pendingImageStepId = null
                    importError = ImageChoiceError.Picker
                }
            },
            onSelect = { asset ->
                val currentIndex = editorSteps.indexOfFirst { it.id == chooserStep.id }
                if (currentIndex >= 0) {
                    selectImage(
                        currentIndex,
                        EditorStepImage(RoutineImageSource.BUNDLED, asset.assetId),
                        resources.getString(asset.nameResourceId),
                    )
                }
                closeChooser(cancelled = false)
            },
        )
        return
    }

    // Consume this return only for the form restored after cancellation.
    val returnToImage = remember { cancelledChooser }
    LaunchedEffect(returnToImage) { cancelledChooser = null }
    exitRisk?.let { risk ->
        RoutineActionDialog(
            routineName = if (existing) draft.title else routineName.trim().takeIf { it.isNotEmpty() },
            title = stringResource(R.string.editor_exit_title),
            text = stringResource(
                when (risk) {
                    EditorExitRisk.NewRoutine -> R.string.editor_exit_new
                    EditorExitRisk.OneInstruction -> R.string.editor_exit_instruction
                    EditorExitRisk.Changes -> R.string.editor_exit_changes
                    EditorExitRisk.UnconfirmedSave -> R.string.editor_exit_unconfirmed
                },
            ),
            dismissText = stringResource(R.string.keep_editing_action),
            confirmText = stringResource(R.string.leave_without_saving_action),
            onDismiss = { exitRisk = null },
            onConfirm = ::leaveEditor,
            destructive = true,
        )
    }

    val density = LocalDensity.current
    val lineHeight = with(density) { MaterialTheme.typography.bodyLarge.lineHeight.toDp() }
    val labelHeight = with(density) { MaterialTheme.typography.bodySmall.lineHeight.toDp() }
    val fieldDecoration = labelHeight + 32.dp
    Scaffold(
        topBar = {
            BoxWithConstraints {
                // In a short keyboard viewport, reserve a full label and one writing
                // line. The Back button still needs its full 48 dp touch target.
                val normal = TopAppBarDefaults.TopAppBarExpandedHeight
                val height = if (imeVisible) {
                    (maxHeight - fieldDecoration - lineHeight).coerceIn(48.dp, normal)
                } else normal
                TopAppBar(
                    expandedHeight = height,
                    modifier = Modifier.semantics {
                        isTraversalGroup = true
                        traversalIndex = 0f
                    },
                    title = {
                        Text(
                            text = title,
                            modifier = Modifier.semantics {
                                heading()
                                traversalIndex = 0f
                            },
                        )
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = ::requestExit,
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
                )
            }
        },
        modifier = Modifier
            .statusBarsPadding()
            .imePadding()
            .semantics { isTraversalGroup = true },
    ) { padding ->
        ScreenSurface(
            modifier = Modifier
                .padding(padding)
                .semantics { traversalIndex = 1f },
            applySystemBarsPadding = false,
            applyTopContentPadding = false,
            // Short landscape windows need this space for the line being edited.
            applyBottomContentPadding = !imeVisible,
        ) {
            Column(Modifier.fillMaxSize().onGloballyPositioned { form.coordinates = it }) {
                // Size the scrollable fields in the space left by the actual
                // status message, including wrapped translations at large fonts.
                ScrollViewport(Modifier.weight(1f)) {
                    val maxFieldLines = if (imeVisible) {
                        ((maxHeight - fieldDecoration) / lineHeight).toInt().coerceAtLeast(1)
                    } else Int.MAX_VALUE
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("routine-editor-scroll")
                            .verticalScroll(editorScrollState)
                            .padding(top = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(stepSpacing),
                    ) {
                        EditorTextField(
                            value = routineName,
                            onValueChange = {
                                clearStepFeedback()
                                nameRejection = 0
                                routineName = it
                            },
                            label = stringResource(R.string.routine_name_label),
                            isError = nameError != null,
                            errorText = nameError,
                            rejection = nameRejection,
                            editorScroll = editorScrollState,
                            maxLines = 1,
                            exitDialogOpen = exitRisk != null,
                            singleLine = true,
                        )
                        ReadingLanguageChoice(readingLanguage) { readingLanguage = it }
                        Text(
                            text = stringResource(R.string.steps_heading, editorSteps.size),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.semantics { heading() },
                        )
                        editorSteps.forEachIndexed { index, editorStep ->
                            key(editorStep.id) {
                                StepEditorRow(
                                    layout = rows[index],
                                    maxFieldLines = maxFieldLines,
                                    exitDialogOpen = exitRisk != null,
                                    stepNumber = index + 1,
                                    instruction = editorStep.instruction,
                                    note = editorStep.note,
                                    image = editorStep.image,
                                    returningToImage = returnToImage == editorStep.id,
                                    readingLanguage = readingLanguage,
                                    canRestoreImage = editorStep.removedImage != null,
                                    canMoveUp = index > 0,
                                    canMoveDown = index < editorSteps.lastIndex,
                                    canDelete = editorSteps.size > 1,
                                    onInstructionChange = { updated ->
                                        clearStepFeedback()
                                        editorSteps = editorSteps.updated(index) {
                                            it.copy(instruction = updated)
                                        }
                                    },
                                    onNoteChange = { updated ->
                                        clearStepFeedback()
                                        editorSteps = editorSteps.updated(index) {
                                            it.copy(note = updated)
                                        }
                                    },
                                    onAddNote = {
                                        editorSteps = editorSteps.updated(index) {
                                            it.copy(note = "")
                                        }
                                        publishEditorFeedback(
                                            resources.getString(
                                                R.string.step_note_added_announcement,
                                                index + 1,
                                            ),
                                        )
                                    },
                                    onRemoveNote = {
                                        editorSteps = editorSteps.updated(index) {
                                            it.copy(note = null)
                                        }
                                        publishEditorFeedback(
                                            resources.getString(
                                                R.string.step_note_removed_announcement,
                                                index + 1,
                                            ),
                                        )
                                    },
                                    onAddImage = {
                                        chooserStepId = editorStep.id
                                    },
                                    onReplaceImage = {
                                        chooserStepId = editorStep.id
                                    },
                                    onRemoveImage = {
                                        editorSteps = editorSteps.updated(index) {
                                            it.copy(image = null, removedImage = it.image)
                                        }
                                        publishEditorFeedback(
                                            resources.getString(
                                                R.string.step_image_removed_announcement,
                                                index + 1,
                                            ),
                                        )
                                    },
                                    onRestoreImage = {
                                        editorSteps = editorSteps.updated(index) {
                                            it.copy(image = it.removedImage, removedImage = null)
                                        }
                                        publishEditorFeedback(
                                            resources.getString(R.string.step_image_restored_announcement, index + 1),
                                        )
                                    },
                                    onImageRoleChange = { semanticRole ->
                                        editorSteps = editorSteps.updated(index) {
                                            val image = requireNotNull(it.image)
                                            it.copy(
                                                image = image.copy(
                                                    semanticRole = semanticRole,
                                                    descriptionOverride = image.descriptionOverride
                                                        ?.takeUnless { description ->
                                                            semanticRole == RoutineImageSemanticRole.REDUNDANT &&
                                                                description.isBlank()
                                                        },
                                                ),
                                            )
                                        }
                                        publishEditorFeedback(
                                            resources.getString(
                                                when (semanticRole) {
                                                    RoutineImageSemanticRole.INFORMATIVE ->
                                                        R.string.step_image_described_announcement
                                                    RoutineImageSemanticRole.REDUNDANT ->
                                                        R.string.step_image_not_described_announcement
                                                },
                                                index + 1,
                                            ),
                                        )
                                    },
                                    onAddDescriptionOverride = {
                                        editorSteps = editorSteps.updated(index) {
                                            it.copy(
                                                image = requireNotNull(it.image).copy(
                                                    descriptionOverride = "",
                                                ),
                                            )
                                        }
                                        clearStepFeedback()
                                    },
                                    onDescriptionOverrideChange = { description ->
                                        clearStepFeedback()
                                        editorSteps = editorSteps.updated(index) {
                                            it.copy(
                                                image = requireNotNull(it.image).copy(
                                                    descriptionOverride = description,
                                                ),
                                            )
                                        }
                                    },
                                    onRemoveDescriptionOverride = {
                                        editorSteps = editorSteps.updated(index) {
                                            it.copy(
                                                image = requireNotNull(it.image).copy(
                                                    descriptionOverride = null,
                                                ),
                                            )
                                        }
                                        publishEditorFeedback(
                                            resources.getString(
                                                R.string.step_image_description_removed_announcement,
                                                index + 1,
                                            ),
                                        )
                                    },
                                    onMoveUp = { moveStep(index, index - 1) },
                                    onMoveDown = { moveStep(index, index + 1) },
                                    onDelete = {
                                        editorSteps = editorSteps.toMutableList().also { it.removeAt(index) }
                                        publishEditorFeedback(
                                            resources.getQuantityString(
                                                R.plurals.step_deleted_announcement,
                                                editorSteps.size,
                                                index + 1,
                                                editorSteps.size,
                                            ),
                                        )
                                    },
                                )
                            }
                        }
                        // Keep the label on the button even when only its padding is visible.
                        val addStepLabel = stringResource(R.string.add_step_action)
                        val saveLabel = stringResource(R.string.save_action)
                        val exitLabel = stringResource(R.string.exit_editor_action)
                        val visualLabel = Modifier.semantics { hideFromAccessibility() }
                        OutlinedButton(
                            onClick = {
                                val addedStep = EditorStep(instruction = "")
                                editorSteps = editorSteps + addedStep
                                publishEditorFeedback(
                                    resources.getString(
                                        R.string.step_added_announcement,
                                        editorSteps.size,
                                    ),
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .sizeIn(minHeight = 52.dp)
                                .semantics { contentDescription = addStepLabel },
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null)
                            Text(
                                text = addStepLabel,
                                modifier = visualLabel.padding(start = 8.dp),
                            )
                        }
                        if (copying) CopyRecordingNotice()
                        Spacer(Modifier.height(8.dp))
                        RoutineFeedback(
                            text = stringResource(
                                if (saveUnconfirmed) R.string.routine_save_unconfirmed else R.string.routine_save_failed,
                            ),
                            attempt = saveFailures.takeIf { it > 0 },
                        ) {
                            Button(
                                onClick = ::saveEditor,
                                enabled = canSave,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .sizeIn(minHeight = 56.dp)
                                    .semantics { contentDescription = saveLabel },
                            ) {
                                Text(saveLabel, modifier = visualLabel)
                            }
                        }
                        OutlinedButton(
                            onClick = ::requestExit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .sizeIn(minHeight = 52.dp)
                                .semantics { contentDescription = exitLabel },
                        ) {
                            Text(exitLabel, modifier = visualLabel)
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .sizeIn(minHeight = minimumFeedback)
                        .clearAndSetSemantics {
                            liveRegion = LiveRegionMode.Assertive
                            displayedEditorFeedback?.let { feedback ->
                                contentDescription = feedback.message
                            }
                        },
                ) {
                    displayedEditorFeedback?.let { feedback ->
                        Text(
                            text = feedback.message,
                            style = feedbackStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReadingLanguageChoice(value: RoutineReadingLanguage, onSelect: (RoutineReadingLanguage) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val wasOpen = previousPage(expanded) == true
    val resources = LocalResources.current
    Box {
        OutlinedButton(
            onClick = { expanded = true },
            modifier = Modifier.fillMaxWidth().sizeIn(minHeight = 56.dp)
                .readerOnEntry(wasOpen && !expanded).testTag("routine-reading-language"),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.routine_reading_language_label), style = MaterialTheme.typography.bodyMedium)
                Text(stringResource(value.label), style = MaterialTheme.typography.bodyLarge)
            }
            Icon(Icons.Default.KeyboardArrowDown, contentDescription = null)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            resources.readingLanguageOptions().forEach { language ->
                val current = value == language
                val action = stringResource(
                    if (current) R.string.close_reading_language_menu_action else R.string.select_reading_language_action,
                )
                DropdownMenuItem(
                    text = { Text(resources.readingLanguageMenuText(language)) },
                    leadingIcon = { RadioButton(selected = current, onClick = null) },
                    onClick = {
                        if (!current) onSelect(language)
                        expanded = false
                    },
                    modifier = Modifier.semantics {
                        selected = current
                        onClick(label = action, action = null)
                    }.testTag("reading-language-${language.name}"),
                )
            }
        }
    }
}

@Composable
private fun StepEditorRow(
    layout: StepLayout,
    maxFieldLines: Int,
    exitDialogOpen: Boolean,
    stepNumber: Int,
    instruction: String,
    note: String?,
    image: EditorStepImage?,
    returningToImage: Boolean,
    readingLanguage: RoutineReadingLanguage,
    canRestoreImage: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    canDelete: Boolean,
    onInstructionChange: (String) -> Unit,
    onNoteChange: (String) -> Unit,
    onAddNote: () -> Unit,
    onRemoveNote: () -> Unit,
    onAddImage: () -> Unit,
    onReplaceImage: () -> Unit,
    onRemoveImage: () -> Unit,
    onRestoreImage: () -> Unit,
    onImageRoleChange: (RoutineImageSemanticRole) -> Unit,
    onAddDescriptionOverride: () -> Unit,
    onDescriptionOverrideChange: (String) -> Unit,
    onRemoveDescriptionOverride: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDelete: () -> Unit,
) {
    val returningToReplace = remember { returningToImage && image != null }
    val moveUpText = stringResource(R.string.move_step_up_accessibility_label, stepNumber)
    val moveDownText = stringResource(R.string.move_step_down_accessibility_label, stepNumber)
    val deleteText = stringResource(R.string.delete_step_accessibility_label, stepNumber)
    Column(
        modifier = Modifier.onSizeChanged { layout.height = it.height },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        EditorTextField(
            value = instruction,
            onValueChange = onInstructionChange,
            label = stringResource(R.string.step_instruction_label, stepNumber),
            maxLines = maxFieldLines,
            exitDialogOpen = exitDialogOpen,
        )
        note?.let {
            EditorTextField(
                value = it,
                onValueChange = onNoteChange,
                label = stringResource(R.string.step_note_label, stepNumber),
                accessibilityLabel = stringResource(R.string.step_note_accessibility_label, stepNumber),
                maxLines = maxFieldLines,
                exitDialogOpen = exitDialogOpen,
            )
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
            maxItemsInEachRow = 2,
        ) {
            FlowRow(
                modifier = Modifier.testTag("step-$stepNumber-content-actions"),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                // Reserve the next line for the image pair without replacing the focused native button.
                Box(if (canRestoreImage) Modifier.fillMaxWidth() else Modifier) {
                    TextButton(
                        onClick = if (note == null) onAddNote else onRemoveNote,
                        modifier = Modifier.sizeIn(minHeight = 48.dp),
                    ) {
                        EditorLabel(
                            label = stringResource(
                                if (note == null) R.string.add_note_action else R.string.remove_note_action,
                            ),
                            accessibilityLabel = stringResource(
                                if (note == null) R.string.add_note_accessibility_label
                                else R.string.remove_note_accessibility_label,
                                stepNumber,
                            ),
                        )
                    }
                }
                var revealRestore by remember { mutableStateOf(false) }
                val host = LocalView.current
                // This row is keyed by step ID. Even after a move the target belongs to this step.
                var imageAction by remember { mutableStateOf<AndroidButton?>(null) }
                // Add image is a native button. Its Android view owns the focus action.
                val returningToAdd = remember { returningToImage && image == null }
                LaunchedEffect(imageAction) {
                    val button = imageAction ?: return@LaunchedEffect
                    if (returningToAdd && button.touchExplorationEnabled()) {
                        withFrameNanos { }
                        restoreReaderFocus(button, host)
                    }
                }
                AccessibilityRestoringTextButton(
                    onCreated = { imageAction = it },
                    text = stringResource(
                        if (image == null) {
                            R.string.add_image_action
                        } else {
                            R.string.remove_image_action
                        },
                    ),
                    onClick = {
                        if (image == null) {
                            onAddImage()
                        } else {
                            revealRestore = true
                            onRemoveImage()
                        }
                    },
                    restoreAccessibilityFocusAfterClick = image != null,
                    modifier = Modifier
                        .sizeIn(minHeight = 48.dp)
                        .testTag("step-$stepNumber-image-action"),
                )
                if (canRestoreImage) {
                    // The new row may be below the fold. Only a fresh removal should scroll the form.
                    val requester = remember { BringIntoViewRequester() }
                    LaunchedEffect(Unit) {
                        if (revealRestore) {
                            revealRestore = false
                            ReaderReturn(host).use { request ->
                                withFrameNanos { }
                                if (request.stillCurrent()) requester.bringIntoView()
                            }
                        }
                    }
                    TextButton(
                        onClick = {
                            onRestoreImage()
                            // Restore disappears. Give TalkBack the surviving action after its label changes.
                            imageAction?.takeIf { it.touchExplorationEnabled() }
                                ?.restoreAccessibilityFocusAfterLayout(host)
                        },
                        modifier = Modifier.sizeIn(minHeight = 48.dp).bringIntoViewRequester(requester),
                    ) {
                        Text(stringResource(R.string.restore_image_action))
                    }
                }
            }
            Row(
                modifier = Modifier.testTag("step-$stepNumber-order-actions")
                    .onGloballyPositioned { layout.controls.coordinates = it },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val target = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                IconButton(
                    onClick = onMoveUp,
                    enabled = canMoveUp,
                    modifier = target.semantics { contentDescription = moveUpText },
                ) {
                    Icon(Icons.Default.KeyboardArrowUp, contentDescription = null)
                }
                IconButton(
                    onClick = onMoveDown,
                    enabled = canMoveDown,
                    modifier = target.semantics { contentDescription = moveDownText },
                ) {
                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = null)
                }
                IconButton(
                    onClick = onDelete,
                    enabled = canDelete,
                    modifier = target.semantics { contentDescription = deleteText },
                ) {
                    Icon(Icons.Default.Delete, contentDescription = null)
                }
            }
        }
        image?.let {
            StepImageEditor(
                maxFieldLines = maxFieldLines,
                exitDialogOpen = exitDialogOpen,
                stepNumber = stepNumber,
                image = it,
                returningToReplace = returningToReplace,
                readingLanguage = readingLanguage,
                onReplaceImage = onReplaceImage,
                onRoleChange = onImageRoleChange,
                onAddDescriptionOverride = onAddDescriptionOverride,
                onDescriptionOverrideChange = onDescriptionOverrideChange,
                onRemoveDescriptionOverride = onRemoveDescriptionOverride,
            )
        }
    }
}

@Composable
private fun AccessibilityRestoringTextButton(
    text: String,
    onClick: () -> Unit,
    restoreAccessibilityFocusAfterClick: Boolean,
    modifier: Modifier = Modifier,
    onCreated: (AndroidButton) -> Unit = {},
) {
    val host = LocalView.current
    val textColor = MaterialTheme.colorScheme.primary.toArgb()
    val textSize = MaterialTheme.typography.labelLarge.fontSize.value
    val rippleColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f).toArgb()
    // The platform light-theme highlight can disappear on black. Update this
    // drawable without replacing the native view that owns accessibility focus.
    val ripple = remember(rippleColor) {
        RippleDrawable(ColorStateList.valueOf(rippleColor), null, null)
    }

    AndroidView(
        factory = { context ->
            object : AndroidButton(context, null, android.R.attr.borderlessButtonStyle) {
                override fun onPopulateAccessibilityEvent(event: AccessibilityEvent) {
                    // Android also asks native children for text when the Compose host
                    // gains input focus. Those button names do not describe the field.
                    if (event.eventType == AccessibilityEvent.TYPE_VIEW_FOCUSED && !isFocused) return
                    super.onPopulateAccessibilityEvent(event)
                }
            }.apply {
                isAllCaps = false
                includeFontPadding = false
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                onCreated(this)
            }
        },
        modifier = modifier,
        update = { button ->
            button.background = ripple
            // Reapplying an unchanged native label can generate a second text-change
            // event when an unrelated field opens, changes or leaves composition.
            if (button.text.toString() != text) button.text = text
            button.setTextColor(textColor)
            button.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSize)
            button.setOnClickListener {
                val shouldRestore =
                    restoreAccessibilityFocusAfterClick && button.isAccessibilityFocused
                onClick()
                if (shouldRestore) button.restoreAccessibilityFocusAfterLayout(host)
            }
        },
    )
}

private fun AndroidButton.restoreAccessibilityFocusAfterLayout(host: View) {
    doOnNextLayout { button ->
        button.post { restoreReaderFocus(button, host) }
    }
}

private fun restoreReaderFocus(button: View, host: View) {
    if (button.isAttachedToWindow && button.isShown && button.touchExplorationEnabled() &&
        !button.isAccessibilityFocused && button.hasWindowFocus()) {
        // The source was this same button or has disappeared. Only fill an empty position.
        ReaderReturn(host).use { current ->
            if (!current.hasTarget) {
                button.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null)
            }
        }
    }
}

@Composable
private fun StepImageEditor(
    maxFieldLines: Int,
    exitDialogOpen: Boolean,
    stepNumber: Int,
    image: EditorStepImage,
    returningToReplace: Boolean,
    readingLanguage: RoutineReadingLanguage,
    onReplaceImage: () -> Unit,
    onRoleChange: (RoutineImageSemanticRole) -> Unit,
    onAddDescriptionOverride: () -> Unit,
    onDescriptionOverrideChange: (String) -> Unit,
    onRemoveDescriptionOverride: () -> Unit,
) {
    val asset = image
        .takeIf { it.source == RoutineImageSource.BUNDLED }
        ?.let { BundledImageLibrary.resolve(it.assetId) }
    val imagePainter = rememberStepImagePainter(image.source, image.assetId, 400)
    val local = image.source == RoutineImageSource.IMPORTED
    var writing by remember(image.assetId) { mutableStateOf(false) }
    val assetName = if (local) stringResource(R.string.local_image_name)
        else asset?.let { stringResource(it.nameResourceId) }

    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.selected_image_heading),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            if (imagePainter == null) {
                Text(
                    text = stringResource(R.string.selected_image_unavailable),
                    style = MaterialTheme.typography.bodyLarge,
                )
                Text(
                    text = stringResource(R.string.selected_image_unavailable_explanation),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Image(
                    painter = imagePainter,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .widthIn(max = 200.dp)
                        .fillMaxWidth()
                        .aspectRatio(4f / 3f),
                )
                Text(
                    text = requireNotNull(assetName),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                )
            }
            if (local && imagePainter != null) {
                Text(stringResource(R.string.local_image_preview_help), style = MaterialTheme.typography.bodyMedium)
            }
            OutlinedButton(
                onClick = onReplaceImage,
                modifier = Modifier
                    .readerOnEntry(returningToReplace)
                    .fillMaxWidth()
                    .sizeIn(minHeight = 48.dp),
            ) {
                Text(stringResource(R.string.replace_image_action))
            }
            HorizontalDivider()
            Text(
                text = stringResource(R.string.image_role_heading),
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            if (!local) Text(
                text = stringResource(R.string.image_role_explanation),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.image_description_visibility),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ImageRoleChoice(
                selected = image.semanticRole == RoutineImageSemanticRole.INFORMATIVE,
                title = stringResource(R.string.describe_image_option),
                explanation = stringResource(when {
                    imagePainter == null -> R.string.describe_missing_image_explanation
                    local -> R.string.describe_local_image_explanation
                    else -> R.string.describe_image_option_explanation
                }),
                onSelect = { onRoleChange(RoutineImageSemanticRole.INFORMATIVE) },
            )
            ImageRoleChoice(
                selected = image.semanticRole == RoutineImageSemanticRole.REDUNDANT,
                title = stringResource(R.string.do_not_describe_image_option),
                explanation = stringResource(when {
                    imagePainter == null -> R.string.skip_missing_image_explanation
                    local -> R.string.skip_local_image_explanation
                    else -> R.string.do_not_describe_image_option_explanation
                }),
                onSelect = { onRoleChange(RoutineImageSemanticRole.REDUNDANT) },
            )
            if (image.semanticRole == null) {
                Text(
                    text = stringResource(R.string.image_role_required),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            if (image.semanticRole == RoutineImageSemanticRole.INFORMATIVE) {
                HorizontalDivider()
                if (!local) Text(
                    text = stringResource(R.string.image_description_heading),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                if (!local) {
                    // The description action opens an input. Keep it in the same
                    // Compose focus tree as the field throughout the transition.
                    val write = image.descriptionOverride == null
                    val action = stringResource(
                        when {
                            write -> R.string.write_step_image_description_action
                            asset == null -> R.string.remove_step_image_description_action
                            else -> R.string.use_bundled_image_description_action
                        },
                    )
                    TextButton(
                        onClick = {
                            if (write) {
                                writing = true
                                onAddDescriptionOverride()
                            } else {
                                onRemoveDescriptionOverride()
                            }
                        },
                        modifier = Modifier
                            .sizeIn(minHeight = 48.dp)
                            .testTag("step-$stepNumber-description-action"),
                    ) { Text(action) }
                }
                if (image.descriptionOverride != null || local) {
                    val description = image.descriptionOverride.orEmpty()
                    var edited by rememberSaveable(image.assetId) { mutableStateOf(description.isNotEmpty()) }
                    val descriptionError = description.isBlank() && if (local) description.isNotEmpty() else edited
                    // Let the focused input deliver the invitation once. A live region would
                    // compete with the field and the keyboard, especially on first entry.
                    val invite = !local && !edited
                    Column {
                        EditorTextField(
                            value = description,
                            onValueChange = {
                                edited = true
                                onDescriptionOverrideChange(it)
                            },
                            label = stringResource(R.string.step_image_description_label, stepNumber),
                            accessibilityLabel = stringResource(
                                if (invite) R.string.step_image_description_added_announcement
                                else R.string.step_image_description_accessibility_label,
                                stepNumber,
                            ),
                            startWriting = writing && invite,
                            onWritingStarted = { writing = false },
                            placeholder = if (local) stringResource(R.string.local_image_description_help) else null,
                            isError = descriptionError,
                            maxLines = maxFieldLines,
                            exitDialogOpen = exitDialogOpen,
                        )
                        // Help is outside the focus rectangle so bringing the field
                        // above the IME cannot scroll to the help instead of the text.
                        if (!local && descriptionError) Text(
                            text = stringResource(R.string.image_description_required),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp),
                        )
                    }
                } else {
                    Text(
                        text = asset?.let {
                            it.descriptionFor(readingLanguage)
                        } ?: stringResource(R.string.image_description_unavailable),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
        }
    }
}

/**
 * Put the step number on the accessible label alone so the field still
 * exposes its editable text and selection.
 */
@Composable
private fun EditorLabel(label: String, accessibilityLabel: String) {
    val modifier = if (label == accessibilityLabel) Modifier else Modifier.clearAndSetSemantics {
        text = AnnotatedString(accessibilityLabel)
    }
    Text(label, modifier = modifier)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditorTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    maxLines: Int,
    exitDialogOpen: Boolean,
    accessibilityLabel: String = label,
    placeholder: String? = null,
    isError: Boolean = false,
    singleLine: Boolean = false,
    errorText: String? = null,
    rejection: Int = 0,
    editorScroll: ScrollState? = null,
    startWriting: Boolean = false,
    onWritingStarted: () -> Unit = {},
) {
    val requester = remember { BringIntoViewRequester() }
    val focusRequester = remember { FocusRequester() }
    // The surrounding step key uses its stable ID, so moving a step retains
    // its fields' selections. Removing a field also removes its saved focus.
    var editingValue by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(value))
    }
    if (editingValue.text != value) {
        editingValue = editingValue.copy(text = value, composition = null)
    }
    var focused by rememberSaveable { mutableStateOf(false) }
    val view = LocalView.current
    // Sample the window when Android saves it, including a Back dismissal that
    // has reached the window insets before Compose has recomposed for it.
    val restoreKeyboard = rememberSaveable(saver = Saver<Boolean, Boolean>(
        save = { ViewCompat.getRootWindowInsets(view)?.isVisible(WindowInsetsCompat.Type.ime()) == true },
        restore = { it },
    )) { false }
    val windowInfo = LocalWindowInfo.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val keyboard = LocalSoftwareKeyboardController.current
    // Capture before the initial unfocused notification. Only a restored field
    // requests focus; ordinary recomposition must not steal it from other controls.
    val restoreFocus = remember { focused }
    var restoring by remember { mutableStateOf(restoreFocus) }
    LaunchedEffect(Unit) {
        if (restoreFocus) {
            // Android can clear an early focus request while attaching the new
            // window. Wait until it can accept input before resuming the field.
            lifecycle.currentStateFlow.first { it == Lifecycle.State.RESUMED }
            snapshotFlow { windowInfo.isWindowFocused }.first { it }
            focusRequester.requestFocus()
            withFrameNanos { }
            withFrameNanos { }
            if (restoreKeyboard) keyboard?.show() else keyboard?.hide()
            restoring = false
        }
    }
    if (startWriting) {
        val ime = WindowInsets.ime
        val target = WindowInsets.imeAnimationTarget
        val density = LocalDensity.current
        LaunchedEffect(Unit) {
            ReaderReturn(view).use { request ->
                focusRequester.requestFocus()
                withFrameNanos { }
                if (!view.touchExplorationEnabled() || !request.stillCurrent()) return@use
                // A shrinking viewport can drop reader focus back on the heading.
                // Wait for this keyboard transition only. A floating or hardware
                // keyboard may never change the bottom inset.
                withTimeoutOrNull(900) {
                    snapshotFlow {
                        val bottom = ime.getBottom(density)
                        !focused || bottom > 0 && bottom == target.getBottom(density)
                    }.first { it }
                }
                if (focused && windowInfo.isWindowFocused && request.stillCurrent()) {
                    requester.bringIntoView()
                    withFrameNanos { }
                    if (focused && request.stillCurrent()) view.focusWritingField()
                }
            }
            onWritingStarted()
        }
    }
    LaunchedEffect(rejection) {
        if (rejection > 0 && errorText != null) {
            ReaderReturn(view).use { request ->
                val reading = view.touchExplorationEnabled()
                // The name is first. Reveal it and request input in the same frame so
                // TalkBack need not traverse intermediate controls or an unfocused error.
                if (reading) editorScroll?.scrollTo(0)
                if (!request.stillCurrent()) return@use
                focusRequester.requestFocus()
                withFrameNanos { }
                if (!request.stillCurrent()) return@use
                if (reading) view.focusRejectedName(errorText) else requester.bringIntoView()
            }
        }
    }
    // Scrolling to the exit button can move the focused field off screen.
    // Bring it back when editing resumes without requesting focus or the IME.
    LaunchedEffect(editingValue, maxLines, focused, exitDialogOpen) {
        if (focused && !exitDialogOpen) {
            // Measure the new line/keyboard constraints before requesting scroll.
            // Otherwise a growing field can leave its last line behind the IME.
            withFrameNanos { }
            requester.bringIntoView()
        }
    }
    val fieldModifier = Modifier
        .fillMaxWidth()
        .bringIntoViewRequester(requester)
        .focusRequester(focusRequester)
        .onFocusChanged {
            // Losing the window during recreation is not a user focus move.
            // Preserve the saved target through pause/teardown notifications.
            if (it.isFocused || (!restoring && windowInfo.isWindowFocused &&
                    lifecycle.currentState == Lifecycle.State.RESUMED)) {
                focused = it.isFocused
            }
        }
    val update: (TextFieldValue) -> Unit = {
        editingValue = it
        if (it.text != value) onValueChange(it.text)
    }
    if (placeholder == null) {
        OutlinedTextField(
            value = editingValue,
            onValueChange = update,
            label = { EditorLabel(label, accessibilityLabel) },
            maxLines = maxLines,
            singleLine = singleLine,
            isError = isError,
            supportingText = errorText?.let { message ->
                // The field's error already supplies this text to accessibility services.
                { Text(message, Modifier.semantics { hideFromAccessibility() }) }
            },
            modifier = if (errorText == null) fieldModifier else fieldModifier.semantics { error(errorText) },
        )
    } else {
        // Put the label inside the field's decoration. Applying text semantics
        // directly to the input turns its Android accessibility node into a TextView.
        val interaction = remember { MutableInteractionSource() }
        BasicTextField(
            value = editingValue,
            onValueChange = update,
            modifier = fieldModifier,
            interactionSource = interaction,
            maxLines = maxLines,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        ) { input ->
            Column {
                EditorLabel(label, accessibilityLabel)
                OutlinedTextFieldDefaults.DecorationBox(
                    value = editingValue.text,
                    innerTextField = input,
                    enabled = true,
                    singleLine = false,
                    visualTransformation = VisualTransformation.None,
                    interactionSource = interaction,
                    isError = isError,
                    placeholder = { Text(placeholder, color = MaterialTheme.colorScheme.onSurfaceVariant) },
                )
            }
        }
    }
}

@Composable
private fun ImageRoleChoice(
    selected: Boolean,
    title: String,
    explanation: String,
    onSelect: () -> Unit,
) {
    val accessibilityLabel = "$title. $explanation"
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(
                selected = selected,
                onClick = onSelect,
                role = Role.RadioButton,
            )
            .sizeIn(minHeight = 56.dp)
            .padding(vertical = 6.dp)
            .clearAndSetSemantics {
                contentDescription = accessibilityLabel
                this.selected = selected
                role = Role.RadioButton
                onClick {
                    onSelect()
                    true
                }
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(
            selected = selected,
            onClick = null,
        )
        Column(
            modifier = Modifier.padding(start = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = explanation,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private data class EditorFeedback(
    val message: String,
    val token: Int,
)

private class StepLayout {
    var height = 0
    val controls = EditorBounds()
}

/** Use the unclipped row, including when it lies beyond the current viewport. */
private class EditorBounds {
    var coordinates: LayoutCoordinates? = null

    fun destination(controls: EditorBounds, scroll: ScrollState, shift: Int, feedbackHeight: (Int) -> Int): Int? {
        val viewport = coordinates?.takeIf { it.isAttached } ?: return null
        val row = controls.coordinates?.takeIf { it.isAttached } ?: return null
        val top = (row.positionInRoot().y - viewport.positionInRoot().y).toInt() + shift
        val available = viewport.size.height - feedbackHeight(viewport.size.width)
        val overflow = top + row.size.height - available
        val delta = when {
            top < 0 -> top
            overflow > 0 -> overflow
            else -> return null
        }
        return scroll.value + delta
    }
}

private fun <T> List<T>.updated(index: Int, transform: (T) -> T): List<T> {
    return toMutableList().also { it[index] = transform(it[index]) }
}
