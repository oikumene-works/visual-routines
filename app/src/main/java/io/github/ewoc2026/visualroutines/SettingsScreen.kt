package io.github.ewoc2026.visualroutines

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsScreen(
    state: VisualRoutinesState,
    scrollState: ScrollState = rememberScrollState(),
    returnTarget: SettingsFocusTarget? = null,
    onOpenEditingSettings: () -> Unit = state::openEditingSettings,
    onOpenHomeSettings: () -> Unit = state::openHomeSettings,
    onOpenAppearanceSettings: () -> Unit = state::openAppearanceSettings,
    onOpenUserGuide: () -> Unit = state::openUserGuide,
    onOpenPrivacyPolicy: () -> Unit = state::openPrivacyPolicy,
    onOpenErrorLogSettings: () -> Unit = state::openErrorLogSettings,
    onOpenFeedback: () -> Unit = state::openFeedback,
) {
    BackHandler(onBack = state::backHome)
    val backActionText = stringResource(R.string.back_action)
    val returnFocus = remember { FocusRequester() }
    val returnRow = remember { BringIntoViewRequester() }
    fun Modifier.onReturnFrom(page: SettingsFocusTarget): Modifier =
        if (page == returnTarget) focusRequester(returnFocus).bringIntoViewRequester(returnRow)
            .settingsFocusTarget(page) else this

    val editingAllowed = state.homeSettings.allowRoutineEditing
    // This unfinished sequence belongs only to the visible main page, never saved state.
    var titleActivations by remember { mutableIntStateOf(0) }
    var titleBounds by remember { mutableStateOf(Rect.Zero) }
    var rootOrigin by remember { mutableStateOf(Offset.Zero) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) titleActivations = 0
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(scrollState) {
        snapshotFlow { scrollState.value to scrollState.isScrollInProgress }.drop(1).collect {
            titleActivations = 0
        }
    }
    val view = LocalView.current
    val window = LocalWindowInfo.current
    LaunchedEffect(returnTarget) {
        if (returnTarget == null || (returnTarget == SettingsFocusTarget.Home && !editingAllowed)) {
            return@LaunchedEffect
        }
        // A different window size or translation can put the row outside the restored scroll
        // position. Touch users need it revealed even when input focus stays on the window.
        ReaderReturn(view).use { request ->
            withFrameNanos { }
            if (!request.stillCurrent()) return@use
            returnFocus.requestFocus()
            returnRow.bringIntoView()
            if (view.touchExplorationEnabled()) {
                snapshotFlow { window.isWindowFocused }.first { it }
                withFrameNanos { }
                if (request.stillCurrent()) view.focusSettingsRow(returnTarget)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Box(
                        modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag("settings-title").onReturnFrom(SettingsFocusTarget.Title)
                            .onGloballyPositioned { titleBounds = it.boundsInRoot() }
                            .clickable {
                                titleActivations++
                                if (titleActivations == 3) {
                                    titleActivations = 0
                                    onOpenEditingSettings()
                                }
                            }.semantics { heading() },
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Text(stringResource(R.string.settings_title))
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = state::backHome,
                        modifier = Modifier
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .semantics { contentDescription = backActionText },
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    }
                },
            )
        },
        modifier = Modifier.statusBarsPadding()
            .onGloballyPositioned { rootOrigin = it.positionInRoot() }
            .pointerInput(Unit) {
                // Observe outside presses without consuming child clicks or scrolling.
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    if (!titleBounds.contains(down.position + rootOrigin)) titleActivations = 0
                }
            },
    ) { padding ->
        ScreenSurface(
            modifier = Modifier.padding(padding),
            applySystemBarsPadding = false,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("settings-content")
                    .verticalScroll(scrollState),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (state.showEditingAccessGuidance) {
                    OutlinedCard(Modifier.fillMaxWidth().testTag("editing-access-guidance")) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(stringResource(R.string.editing_access_guidance))
                            Text(stringResource(R.string.editing_access_purpose))
                            TextButton(
                                onClick = {
                                    titleActivations = 0
                                    state.dismissEditingAccessGuidance(showNextTime = true)
                                },
                                modifier = Modifier.fillMaxWidth().sizeIn(minHeight = 48.dp)
                                    .testTag("editing-access-repeat"),
                            ) { Text(stringResource(R.string.editing_access_repeat)) }
                            TextButton(
                                onClick = {
                                    titleActivations = 0
                                    state.dismissEditingAccessGuidance(showNextTime = false)
                                },
                                modifier = Modifier.fillMaxWidth().sizeIn(minHeight = 48.dp)
                                    .testTag("editing-access-suppress"),
                            ) { Text(stringResource(R.string.editing_access_suppress)) }
                        }
                    }
                }
                if (editingAllowed) {
                    SettingsSummaryRow(
                        title = stringResource(R.string.home_settings_title),
                        onClick = onOpenHomeSettings,
                        modifier = Modifier.testTag("settings-home").onReturnFrom(SettingsFocusTarget.Home),
                    ) {
                        Text(stringResource(R.string.home_settings_summary))
                    }
                }
                SettingsSummaryRow(
                    title = stringResource(R.string.appearance_title),
                    onClick = onOpenAppearanceSettings,
                    modifier = Modifier.testTag("settings-appearance").onReturnFrom(SettingsFocusTarget.Appearance),
                ) {
                    val mode = stringResource(when (state.homeSettings.appearanceMode) {
                        AppearanceMode.System -> R.string.appearance_system
                        AppearanceMode.Light -> R.string.appearance_light
                        AppearanceMode.Dark -> R.string.appearance_dark
                    })
                    Text(stringResource(R.string.appearance_summary, mode))
                    val language = stringResource(appLanguageMode().summary)
                    Text(language, Modifier.pauseAtSeparators(language))
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                TextButton(
                    onClick = onOpenUserGuide,
                    modifier = Modifier.fillMaxWidth().sizeIn(minHeight = 48.dp)
                        .testTag("settings-guide").onReturnFrom(SettingsFocusTarget.UserGuide),
                ) {
                    Text(stringResource(R.string.user_guide_title), modifier = Modifier.weight(1f))
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                TextButton(
                    onClick = onOpenPrivacyPolicy,
                    modifier = Modifier.fillMaxWidth().sizeIn(minHeight = 48.dp)
                        .testTag("settings-privacy").onReturnFrom(SettingsFocusTarget.Privacy),
                ) {
                    Text(stringResource(R.string.privacy_policy_title), modifier = Modifier.weight(1f))
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                SettingsSummaryRow(
                    title = stringResource(R.string.error_log_title),
                    onClick = onOpenErrorLogSettings,
                    modifier = Modifier.testTag("settings-error-log").onReturnFrom(SettingsFocusTarget.ErrorLog),
                ) {
                    val enabled = state.homeSettings.technicalErrorLoggingEnabled
                    Text(stringResource(if (enabled) R.string.error_log_on else R.string.error_log_off))
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                TextButton(
                    onClick = onOpenFeedback,
                    modifier = Modifier.fillMaxWidth().sizeIn(minHeight = 48.dp)
                        .testTag("settings-feedback").onReturnFrom(SettingsFocusTarget.Feedback),
                ) {
                    Text(stringResource(R.string.feedback_title), modifier = Modifier.weight(1f))
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                }
            }
        }
    }
}

@Composable
private fun SettingsSummaryRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    summary: @Composable () -> Unit,
) {
    TextButton(
        onClick = onClick,
        // Pill ends can clip the first and last lines as a translated summary grows taller.
        shape = MaterialTheme.shapes.small,
        modifier = modifier.fillMaxWidth().sizeIn(minHeight = 48.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            ProvideTextStyle(MaterialTheme.typography.bodyMedium, content = summary)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
    }
}
