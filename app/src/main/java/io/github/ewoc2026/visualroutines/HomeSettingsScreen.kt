package io.github.ewoc2026.visualroutines

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** Editing-only visibility choices; hiding examples preserves their data and saved progress. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeSettingsScreen(state: VisualRoutinesState) {
    BackHandler(onBack = state::backToSettings)
    val title = stringResource(R.string.home_settings_title)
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
                    .testTag("home-settings-page").semantics {
                        isTraversalGroup = true
                        paneTitle = title
                    },
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(stringResource(R.string.home_settings_intro))
                SettingsToggle(
                    label = stringResource(R.string.show_example_routines),
                    checked = state.homeSettings.showExampleRoutines,
                    onCheckedChange = state::updateShowExampleRoutines,
                )
            }
        }
    }
}
