package io.github.ewoc2026.visualroutines

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp

/** Routine-save diagnostics and their separate, permission-guarded opt-in choice. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ErrorLogSettingsScreen(state: VisualRoutinesState) {
    BackHandler(onBack = state::backToSettings)
    val title = stringResource(R.string.error_log_title)
    val backActionText = stringResource(R.string.back_action)
    val enabled = state.homeSettings.technicalErrorLoggingEnabled
    val editingAllowed = state.homeSettings.allowRoutineEditing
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
                    .testTag("error-log-settings-page").semantics {
                        isTraversalGroup = true
                        paneTitle = title
                    },
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    stringResource(if (enabled) R.string.error_log_on else R.string.error_log_off),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.testTag("error-log-state"),
                )
                if (!editingAllowed) {
                    Text(stringResource(if (enabled) R.string.error_log_disable_cue else R.string.error_log_enable_cue))
                    ErrorLogEditingHelp(enabled)
                }
                Text(stringResource(R.string.error_log_intro))
                Text(stringResource(R.string.error_log_example))
                Text(stringResource(R.string.error_log_privacy))
                Text(stringResource(R.string.error_log_disabling))
                Text(stringResource(R.string.error_log_missing_details))
                if (editingAllowed) {
                    SettingsToggle(
                        label = stringResource(R.string.error_log_enable),
                        checked = enabled,
                        onCheckedChange = state::updateTechnicalErrorLogging,
                    )
                }
            }
        }
    }
}

@Composable
private fun ErrorLogEditingHelp(loggingEnabled: Boolean) {
    // Reading help is local UI state, not the persisted editing-tip preference.
    var expanded by rememberSaveable { mutableStateOf(false) }
    val expansionState = stringResource(if (expanded) R.string.tip_expanded else R.string.tip_collapsed)
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            TextButton(
                onClick = { expanded = !expanded },
                modifier = Modifier.fillMaxWidth().sizeIn(minHeight = 48.dp)
                    .testTag("error-log-help").semantics {
                        heading()
                        stateDescription = expansionState
                    },
            ) {
                Text(stringResource(R.string.error_log_help_title), modifier = Modifier.weight(1f))
                Icon(
                    if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                )
            }
            if (expanded) {
                Text(stringResource(R.string.error_log_help_return))
                Text(stringResource(R.string.error_log_help_title_route))
                Text(stringResource(R.string.error_log_help_allow))
                Text(stringResource(if (loggingEnabled) R.string.error_log_help_disable else R.string.error_log_help_enable))
            }
        }
    }
}
