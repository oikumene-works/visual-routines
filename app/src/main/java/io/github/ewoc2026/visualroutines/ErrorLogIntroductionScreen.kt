package io.github.ewoc2026.visualroutines

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp

/** A first-launch choice; Android Back/closing the app leaves it pending and logging off. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ErrorLogIntroductionScreen(state: VisualRoutinesState) {
    val title = stringResource(R.string.error_log_title)
    Scaffold(
        topBar = { TopAppBar(title = { Text(title, modifier = Modifier.semantics { heading() }) }) },
        modifier = Modifier.statusBarsPadding(),
    ) { padding ->
        ScreenSurface(Modifier.padding(padding), applySystemBarsPadding = false) {
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                    .testTag("error-log-introduction").semantics {
                        isTraversalGroup = true
                        paneTitle = title
                    },
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(stringResource(R.string.error_log_intro))
                Text(stringResource(R.string.error_log_example))
                Text(stringResource(R.string.error_log_privacy))
                Text(stringResource(R.string.error_log_later_choice))
                Text(stringResource(R.string.error_log_missing_details))
                OutlinedButton(
                    onClick = { state.completeErrorLogIntroduction(true) },
                    modifier = Modifier.fillMaxWidth().sizeIn(minHeight = 48.dp)
                        .testTag("error-log-introduction-enable"),
                ) { Text(stringResource(R.string.error_log_enable)) }
                OutlinedButton(
                    onClick = { state.completeErrorLogIntroduction(false) },
                    modifier = Modifier.fillMaxWidth().sizeIn(minHeight = 48.dp)
                        .testTag("error-log-introduction-decline"),
                ) { Text(stringResource(R.string.error_log_decline)) }
            }
        }
    }
}
