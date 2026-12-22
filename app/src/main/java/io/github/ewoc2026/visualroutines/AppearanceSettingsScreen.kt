package io.github.ewoc2026.visualroutines

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.flow.first

/** Theme and language remain available when routine editing is off. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AppearanceSettingsScreen(state: VisualRoutinesState) {
    BackHandler(onBack = state::backToSettings)
    val title = stringResource(R.string.appearance_title)
    val backActionText = stringResource(R.string.back_action)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, modifier = Modifier.semantics { heading() }) },
                navigationIcon = {
                    IconButton(
                        onClick = state::backToSettings,
                        modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .semantics { contentDescription = backActionText },
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    }
                },
            )
        },
        modifier = Modifier.statusBarsPadding(),
    ) { padding ->
        ScreenSurface(Modifier.padding(padding), applySystemBarsPadding = false) {
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                    .testTag("appearance-settings-page").semantics {
                        isTraversalGroup = true
                        paneTitle = title
                    },
            ) {
                AppearanceSettings(state)
                AppLanguageRow()
            }
        }
    }
}

@Composable
private fun AppLanguageRow() {
    val context = LocalContext.current
    val requester = remember { BringIntoViewRequester() }
    var reveal by rememberSaveable { mutableStateOf(false) }
    val view = LocalView.current
    val window = LocalWindowInfo.current
    // Keep the touch-only reveal tied to the focused layout after activity recreation.
    // With a reader, remember the starting position before the window resumes.
    if (reveal && (window.isWindowFocused || view.touchExplorationEnabled())) {
        LaunchedEffect(requester, view) {
            ReaderReturn(view).use { request ->
                // The activity can resume before the translated page has its final window insets.
                snapshotFlow { window.isWindowFocused }.first { it }
                withFrameNanos { }
                if (!request.stillCurrent()) return@use
                requester.bringIntoView()
                if (view.touchExplorationEnabled()) {
                    withFrameNanos { }
                    if (request.stillCurrent()) view.focusSettingsRow(SettingsFocusTarget.Language)
                }
            }
            reveal = false
        }
    }
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        var picking by rememberSaveable { mutableStateOf(false) }
        var choice by remember { mutableStateOf(AppLanguageChoice.current()) }
        AppLanguageButton(choice.mode, requester) { picking = true }
        if (picking) {
            AppLanguageDialog(choice, onDismiss = { picking = false }) { selected ->
                picking = false
                // Choosing the device's current language explicitly may not recreate the activity.
                if (selected != choice) {
                    reveal = true
                    choice = selected
                    selected.select(context)
                }
            }
        }
        return
    }

    var failures by rememberSaveable { mutableIntStateOf(0) }
    // A settings visit can recreate the activity or return to the same instance.
    var visitingSettings by rememberSaveable { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (visitingSettings) {
            visitingSettings = false
            reveal = true
        }
    }
    AppLanguageButton(appLanguageMode(), requester) {
        visitingSettings = openAppLanguageSettings(context)
        failures = if (visitingSettings) 0 else failures + 1
    }
    if (failures > 0) {
        RoutineFeedback(stringResource(R.string.app_language_unavailable), attempt = failures)
    }
}

@Composable
private fun AppLanguageButton(
    mode: AppLanguageMode,
    requester: BringIntoViewRequester,
    onClick: () -> Unit,
) {
    TextButton(
        onClick = onClick,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.padding(top = 8.dp).fillMaxWidth().sizeIn(minHeight = 48.dp)
            .bringIntoViewRequester(requester).testTag("app-language")
            .settingsFocusTarget(SettingsFocusTarget.Language),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.app_language_title), style = MaterialTheme.typography.bodyLarge)
            Text(stringResource(mode.description), style = MaterialTheme.typography.bodyMedium)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppLanguageDialog(
    choice: AppLanguageChoice,
    onDismiss: () -> Unit,
    onSelect: (AppLanguageChoice) -> Unit,
) {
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
            // Keep every option and the way back reachable on short screens at large text sizes.
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp)) {
                Text(
                    stringResource(R.string.app_language_title),
                    modifier = Modifier.semantics { heading() },
                    style = MaterialTheme.typography.headlineSmall,
                )
                Column(Modifier.selectableGroup().padding(vertical = 8.dp)) {
                    AppLanguageChoice.entries.forEach { option ->
                        AppearanceOption(
                            label = stringResource(option.label),
                            labelLanguage = option.tag,
                            selected = choice == option,
                            onClick = { onSelect(option) },
                            tag = "app-language-${option.name}",
                        )
                    }
                }
                TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth().sizeIn(minHeight = 48.dp)) {
                    Text(stringResource(R.string.back_action))
                }
            }
        }
    }
}
