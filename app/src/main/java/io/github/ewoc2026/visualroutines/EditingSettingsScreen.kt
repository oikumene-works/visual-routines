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
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp

/** Ordinary editing permission, without PIN protection or automatic relocking. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EditingSettingsScreen(state: VisualRoutinesState) {
    BackHandler(onBack = state::backToSettings)
    val title = stringResource(R.string.editing_settings_title)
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
                    .testTag("editing-settings-page").semantics {
                        isTraversalGroup = true
                        paneTitle = title
                    },
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                SettingsToggle(
                    label = stringResource(R.string.allow_routine_editing),
                    checked = state.homeSettings.allowRoutineEditing,
                    onCheckedChange = state::updateAllowRoutineEditing,
                )
                if (state.homeSettings.allowRoutineEditing) {
                    Text(stringResource(R.string.editing_duration))
                    Text(stringResource(R.string.editing_location))
                }
                Text(stringResource(R.string.editing_summary))
                val expanded = state.isTipExpanded(AppTip.Editing)
                val expansionState = stringResource(if (expanded) R.string.tip_expanded else R.string.tip_collapsed)
                OutlinedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        TextButton(
                            onClick = { state.updateTipExpanded(AppTip.Editing, !expanded) },
                            modifier = Modifier.fillMaxWidth().sizeIn(minHeight = 48.dp)
                                .testTag("editing-tip-heading").semantics {
                                    heading()
                                    stateDescription = expansionState
                                },
                        ) {
                            Text(stringResource(R.string.editing_tip_title), modifier = Modifier.weight(1f))
                            Icon(
                                if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                contentDescription = null,
                            )
                        }
                        if (expanded) Text(stringResource(R.string.editing_tip_body))
                    }
                }
            }
        }
    }
}
