package io.github.ewoc2026.visualroutines

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import io.github.ewoc2026.visualroutines.ui.theme.VisualRoutinesTheme
import io.github.ewoc2026.visualroutines.ui.theme.ThemePalette
import io.github.ewoc2026.visualroutines.ui.theme.ThemeSystemBars

@Composable
internal fun VisualRoutinesApp(
    state: VisualRoutinesState,
    palette: ThemePalette? = null,
) {
    var restorableEditorScreen by rememberSaveable(stateSaver = editorScreenSaver) {
        mutableStateOf<RestorableEditorScreen?>(null)
    }
    val application = LocalContext.current.applicationContext as? VisualRoutinesApplication
    // Wait for protected run identities before reconstructing a saved editor.
    if (!state.progressReady) return
    val liveScreen = state.screen
    // A cold start can also restore a draft of an unrelated routine. Keep its saved fields
    // and images. A conflicting identity must first go through name correction.
    val restoring = liveScreen == AppScreen.Home || liveScreen is AppScreen.CorrectNames
    val visibleScreen = if (restoring) {
        when (val editor = restorableEditorScreen) {
            is RestorableEditorScreen.Edit -> if (state.canEdit(editor.routineId)) editor.toAppScreen() else liveScreen
            is RestorableEditorScreen.Create -> if (state.homeSettings.allowRoutineEditing &&
                !state.needsName(editor.routineId) && !state.progress.isProtected(editor.routineId)
            ) editor.toAppScreen() else liveScreen
            null -> liveScreen
        }
    } else {
        liveScreen
    }

    LaunchedEffect(liveScreen) {
        liveScreen.restorableEditorScreenOrNull()?.let { editorScreen ->
            restorableEditorScreen = editorScreen
        }
    }
    LaunchedEffect(Unit) {
        if (restoring && visibleScreen == liveScreen && restorableEditorScreen != null) {
            restorableEditorScreen = null
            return@LaunchedEffect
        }
        if (restoring && restorableEditorScreen == null) {
            application?.let {
                it.importedImages.recoverDraft(null)
                it.importedImages.collect(it.routineRepository.loadCatalog())
            }
        }
        if (restoring) {
            when (val editorScreen = restorableEditorScreen) {
                is RestorableEditorScreen.Create -> state.openCreateRoutine(
                    draft = editorScreen.draft,
                    returnDestination = editorScreen.returnDestination,
                    routineId = editorScreen.routineId,
                )
                is RestorableEditorScreen.Edit -> state.openEditRoutine(editorScreen.routineId)
                null -> Unit
            }
        }
    }

    val previous = previousPage(visibleScreen)
    val settings = state.homeSettings
    val resolvedPalette = palette ?: resolveThemePalette(
        settings.appearanceMode, settings.darkThemeStyle, isSystemInDarkTheme(),
    )
    VisualRoutinesTheme(resolvedPalette) {
        ThemeSystemBars()
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground,
        ) {
            when (val screen = visibleScreen) {
                is AppScreen.CorrectNames -> NameCorrectionScreen(state, screen.view, fromSettings = previous == AppScreen.Settings)
                AppScreen.ErrorLogIntroduction -> ErrorLogIntroductionScreen(state)
                AppScreen.Home, AppScreen.Settings, AppScreen.EditingSettings,
                is AppScreen.SharedHistory, is AppScreen.History,
                AppScreen.HomeSettings, AppScreen.AppearanceSettings, AppScreen.UserGuide,
                AppScreen.PrivacyPolicy, AppScreen.ErrorLogSettings, AppScreen.Feedback -> {
                    // Keep the list across Settings and history visits. Returning from a run must
                    // reveal its updated progress card in the saved routine order.
                    val homeScroll = rememberScrollState()
                    if (screen == AppScreen.Home) {
                        HomeScreen(state, homeScroll, previous)
                    } else if (screen is AppScreen.SharedHistory || screen is AppScreen.History) {
                        HistoryScreens(state, screen)
                    } else {
                        // Retain position and opening row only within these Settings subpage paths.
                        val settingsScroll = rememberScrollState()
                        // Recreate the target from an open subpage. On the list itself, restore
                        // only the user's latest scroll position without replaying an old return.
                        var returnTarget by remember {
                            mutableStateOf(when (screen) {
                                AppScreen.EditingSettings -> SettingsFocusTarget.Title
                                AppScreen.HomeSettings -> SettingsFocusTarget.Home
                                AppScreen.AppearanceSettings -> SettingsFocusTarget.Appearance
                                AppScreen.UserGuide -> SettingsFocusTarget.UserGuide
                                AppScreen.PrivacyPolicy -> SettingsFocusTarget.Privacy
                                AppScreen.ErrorLogSettings -> SettingsFocusTarget.ErrorLog
                                AppScreen.Feedback -> SettingsFocusTarget.Feedback
                                else -> null
                            })
                        }
                        when (screen) {
                            AppScreen.Settings -> SettingsScreen(
                                state = state,
                                scrollState = settingsScroll,
                                returnTarget = returnTarget,
                                onOpenEditingSettings = {
                                    returnTarget = SettingsFocusTarget.Title
                                    state.openEditingSettings()
                                },
                                onOpenHomeSettings = {
                                    returnTarget = SettingsFocusTarget.Home
                                    state.openHomeSettings()
                                },
                                onOpenAppearanceSettings = {
                                    returnTarget = SettingsFocusTarget.Appearance
                                    state.openAppearanceSettings()
                                },
                                onOpenUserGuide = {
                                    returnTarget = SettingsFocusTarget.UserGuide
                                    state.openUserGuide()
                                },
                                onOpenPrivacyPolicy = {
                                    returnTarget = SettingsFocusTarget.Privacy
                                    state.openPrivacyPolicy()
                                },
                                onOpenFeedback = {
                                    returnTarget = SettingsFocusTarget.Feedback
                                    state.openFeedback()
                                },
                                onOpenErrorLogSettings = {
                                    returnTarget = SettingsFocusTarget.ErrorLog
                                    state.openErrorLogSettings()
                                },
                            )
                            AppScreen.EditingSettings -> EditingSettingsScreen(state)
                            AppScreen.HomeSettings -> HomeSettingsScreen(state)
                            AppScreen.AppearanceSettings -> AppearanceSettingsScreen(state)
                            AppScreen.UserGuide -> UserGuideScreen(state)
                            AppScreen.PrivacyPolicy -> PrivacyPolicyScreen(state)
                            AppScreen.ErrorLogSettings -> ErrorLogSettingsScreen(state)
                            AppScreen.Feedback -> FeedbackScreen(state)
                        }
                    }
                }
                AppScreen.ManageRoutines, AppScreen.ChooseRoutine, is AppScreen.CreateRoutine -> {
                    // Retain management across the whole visit, and the two list positions only
                    // until the user leaves this chooser. A new visit picks the default group again.
                    val managementScroll = rememberScrollState()
                    if (screen == AppScreen.ManageRoutines) {
                        ManageRoutinesScreen(state, managementScroll, previous)
                    } else {
                        val chooser = rememberSaveableStateHolder()
                        if (screen is AppScreen.CreateRoutine) {
                            CreateRoutineScreen(
                                state = state,
                                draft = screen.draft,
                                copying = screen.returnDestination == CreateRoutineReturnDestination.CopyChooser,
                                onEditorExit = { restorableEditorScreen = null },
                            )
                        } else chooser.SaveableStateProvider("sources") { ChooseRoutineScreen(state) }
                    }
                }
                AppScreen.ReorderRoutines -> ReorderRoutinesScreen(state)
                is AppScreen.EditRoutine -> EditRoutineScreen(
                    state = state,
                    routineId = screen.routineId,
                    draft = screen.draft,
                    onEditorExit = { restorableEditorScreen = null },
                )
                AppScreen.ChooseTemporary -> TemporaryRoutineChooser(state, previous as? AppScreen.RoutineStart)
                is AppScreen.RoutineStart -> StartScreen(state, state.routine(screen.routineId), screen.temporary,
                    returningFromHistory = previous is AppScreen.History)
                is AppScreen.Pending -> PendingScreen(screen.view)
                AppScreen.Runner -> RunnerScreen(state)
                is AppScreen.Complete -> CompleteScreen(state, state.routine(screen.routineId))
            }
            AppDialog(state)
        }
    }
}

@Composable
private fun AppDialog(state: VisualRoutinesState) {
    when (val dialog = state.dialog) {
        null -> Unit
        is AppDialog.Record -> RoutineActionDialog(
            title = stringResource(R.string.record_question),
            text = stringResource(R.string.record_explanation),
            confirmText = stringResource(R.string.record_action),
            dismissText = stringResource(R.string.do_not_record),
            onConfirm = { state.answerRecording(dialog, true) },
            onDismiss = state::dismissDialog,
            secondaryAction = { state.answerRecording(dialog, false) },
            confirmFirst = true,
        )
        AppDialog.LeaveFinish -> RoutineActionDialog(
            title = stringResource(R.string.leave_finish_question),
            text = stringResource(R.string.completion_at_risk),
            confirmText = stringResource(R.string.go_to_home),
            dismissText = stringResource(R.string.stay_on_finish),
            onConfirm = state::completeToHome,
            onDismiss = state::dismissDialog,
        )
        AppDialog.Pause -> RoutineActionDialog(
            title = stringResource(R.string.pause_title),
            text = when {
                state.currentRun?.withoutSaving == true -> stringResource(R.string.pause_without_saving)
                state.currentRun?.saveFailed == true -> {
                    val saved = requireNotNull(state.currentRun?.saved).session
                    val step = state.routine(saved.routineId).stepIndex(saved.currentStepId) + 1
                    stringResource(R.string.pause_save_failed, step)
                }
                else -> stringResource(R.string.pause_supporting_text)
            },
            confirmText = stringResource(R.string.pause_action),
            dismissText = stringResource(R.string.keep_going_action),
            onConfirm = state::confirmPause,
            onDismiss = state::dismissDialog,
        )
        is AppDialog.Reset -> {
            val session = dialog.run.session
            KeepScreenAwake()
            RoutineActionDialog(
                routineName = state.routine(session.routineId).name,
                exampleLanguage = state.exampleLanguage(session),
                title = stringResource(R.string.discard_run_title),
                text = stringResource(if (dialog.run.withoutSaving) R.string.discard_unsaved_explanation
                    else R.string.discard_run_explanation),
                dismissText = stringResource(R.string.keep_progress_action),
                confirmText = stringResource(R.string.discard_run_action),
                onConfirm = { state.confirmReset(dialog) },
                onDismiss = state::dismissDialog,
                destructive = true,
            )
        }
        is AppDialog.StartFailed -> {
            KeepScreenAwake()
            key(dialog.attempt) {
                RoutineActionDialog(
                    routineName = state.routine(dialog.routineId).name,
                    title = stringResource(if (dialog.uncertain) R.string.progress_start_uncertain
                        else R.string.progress_save_failed),
                    text = if (dialog.uncertain) null else stringResource(
                        if (state.progress.mayRecord(dialog.routineId)) R.string.start_without_saving_history
                        else R.string.start_without_saving_explanation,
                    ),
                    dismissText = stringResource(if (dialog.uncertain) R.string.pause_action
                        else R.string.cancel_start),
                    confirmText = stringResource(R.string.retry_progress_save),
                    onConfirm = { state.retryStart(dialog) },
                    onDismiss = state::dismissDialog,
                    confirmFirst = true,
                    alternative = if (dialog.uncertain) null else ({ state.startWithoutSaving(dialog) }),
                )
            }
        }
        is AppDialog.DeleteRoutine -> {
            val routine = state.routine(dialog.routineId)
            val confirming = !dialog.unconfirmed && !dialog.unavailable
            KeepScreenAwake()
            RoutineActionDialog(
                routineName = routine.name,
                title = stringResource(
                    if (confirming) R.string.delete_routine_title else R.string.delete_routine_status,
                ),
                text = if (confirming) stringResource(R.string.delete_routine_supporting_text) else null,
                dismissText = stringResource(
                    if (confirming) R.string.keep_routine_action else R.string.close_deletion_action,
                ),
                confirmText = stringResource(when {
                    dialog.unavailable -> R.string.retry_read_routines_action
                    dialog.unconfirmed -> R.string.check_deletion_action
                    else -> R.string.delete_routine_confirm_action
                }),
                onConfirm = {
                    when {
                        dialog.unavailable -> state.retryDeletionPreview(dialog)
                        dialog.unconfirmed -> state.checkDeletion(dialog)
                        else -> state.confirmDeleteRoutine(dialog.routineId, dialog)
                    }
                },
                onDismiss = state::dismissDialog,
                destructive = confirming,
                enabled = !state.progressBusy,
            ) {
                if (confirming) dialog.history?.counts?.takeIf { it.any }?.let { DeletionCounts(it) }
                if (confirming && routine.steps.any { it.image != null }) {
                    Text(stringResource(R.string.delete_routine_images), style = MaterialTheme.typography.bodyLarge)
                }
                val error = when {
                    dialog.unavailable -> R.string.delete_routine_history_unavailable
                    dialog.unconfirmed -> R.string.delete_routine_unconfirmed
                    dialog.changed -> R.string.delete_routine_history_changed
                    dialog.failures > 0 -> R.string.delete_routine_failed
                    else -> null
                }
                if (error != null) key(dialog.failures, error) { DeletionError(error) }
            }
        }
    }
}

@Composable
private fun DeletionCounts(counts: HistoryCounts) {
    val saved = pluralStringResource(R.plurals.history_recorded_count, counts.recorded, counts.recorded)
    val pending = pluralStringResource(R.plurals.history_pending_count, counts.pending, counts.pending)
    val text = when {
        counts.recorded == 0 -> stringResource(R.string.delete_routine_history_single, pending)
        counts.pending == 0 -> stringResource(R.string.delete_routine_history_single, saved)
        else -> stringResource(R.string.history_delete_explanation, saved, pending)
    }
    Text(text, style = MaterialTheme.typography.bodyLarge)
}

@Composable
private fun DeletionError(message: Int) {
    val requester = remember { BringIntoViewRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        requester.bringIntoView()
    }
    Text(
        text = stringResource(message),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.fillMaxWidth().bringIntoViewRequester(requester)
            .semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RoutineActionDialog(
    title: String,
    text: String?,
    dismissText: String,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    secondaryAction: () -> Unit = onDismiss,
    routineName: String? = null,
    exampleLanguage: String? = null,
    destructive: Boolean = false,
    enabled: Boolean = true,
    confirmFirst: Boolean = false,
    alternative: (() -> Unit)? = null,
    additionalContent: @Composable () -> Unit = {},
) {
    // Let Material's dialog width limit use the available space on a landscape phone.
    BasicAlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.padding(horizontal = 16.dp),
    ) {
        Surface(
            shape = AlertDialogDefaults.shape,
            color = AlertDialogDefaults.containerColor,
            tonalElevation = AlertDialogDefaults.TonalElevation,
        ) {
            // Scroll the actions with the name and explanation so neither can crowd out
            // the other at large font sizes in landscape.
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                routineName?.let { Text(languageTaggedText(it, exampleLanguage), style = MaterialTheme.typography.titleMedium) }
                Text(
                    title,
                    modifier = Modifier.semantics { heading() },
                    style = MaterialTheme.typography.headlineSmall,
                )
                text?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
                additionalContent()
                val action = Modifier.fillMaxWidth().sizeIn(minHeight = 48.dp)
                if (confirmFirst) {
                    Button(onClick = onConfirm, modifier = action) { Text(confirmText, textAlign = TextAlign.Center) }
                    if (alternative != null) {
                        OutlinedButton(onClick = alternative, modifier = action) {
                            Text(stringResource(R.string.start_without_saving), textAlign = TextAlign.Center)
                        }
                    }
                    TextButton(onClick = secondaryAction, modifier = action) { Text(dismissText, textAlign = TextAlign.Center) }
                    return@Column
                }
                OutlinedButton(onClick = secondaryAction, modifier = action, enabled = enabled) {
                    Text(
                        dismissText,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                    )
                }
                TextButton(
                    onClick = onConfirm,
                    enabled = enabled,
                    modifier = action,
                    colors = if (destructive) {
                        ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    } else {
                        ButtonDefaults.textButtonColors()
                    },
                ) {
                    Text(
                        confirmText,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
internal fun KeepScreenAwake() {
    val view = LocalView.current
    DisposableEffect(view) {
        val previousKeepScreenOn = view.keepScreenOn
        view.keepScreenOn = true
        onDispose {
            view.keepScreenOn = previousKeepScreenOn
        }
    }
}

@Composable
internal fun ScreenSurface(
    modifier: Modifier = Modifier,
    applySystemBarsPadding: Boolean = true,
    applyTopContentPadding: Boolean = true,
    applyBottomContentPadding: Boolean = true,
    horizontalPadding: Dp = 24.dp,
    content: @Composable () -> Unit,
) {
    val systemBarsModifier = if (applySystemBarsPadding) {
        Modifier
            .statusBarsPadding()
            .navigationBarsPadding()
    } else {
        Modifier
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .then(systemBarsModifier),
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxWidth()
                .padding(
                    start = horizontalPadding,
                    top = if (applyTopContentPadding) 28.dp else 0.dp,
                    end = horizontalPadding,
                    bottom = if (applyBottomContentPadding) 28.dp else 0.dp,
                ),
        ) {
            content()
        }
    }
}
