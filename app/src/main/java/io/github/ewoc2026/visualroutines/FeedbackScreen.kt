package io.github.ewoc2026.visualroutines

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** Public email and clipboard actions, with no routine data or automatic sending. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FeedbackScreen(state: VisualRoutinesState) {
    BackHandler(onBack = state::backToSettings)
    val context = LocalContext.current
    val title = stringResource(R.string.feedback_title)
    val backActionText = stringResource(R.string.back_action)
    val addressLabel = stringResource(R.string.feedback_address_label)
    var status by rememberSaveable { mutableStateOf<Int?>(null) }
    var statusSequence by rememberSaveable { mutableIntStateOf(0) }
    val statusRequester = remember { BringIntoViewRequester() }
    LaunchedEffect(status, statusSequence) {
        if (status != null) {
            withFrameNanos { }
            statusRequester.bringIntoView()
        }
    }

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
                    .testTag("feedback-page").semantics {
                        isTraversalGroup = true
                        paneTitle = title
                    },
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(stringResource(R.string.feedback_intro))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (item in listOf(R.string.feedback_feature_request, R.string.feedback_bug_report, R.string.feedback_other)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("•", modifier = Modifier.clearAndSetSemantics {})
                            Text(stringResource(item), modifier = Modifier.weight(1f))
                        }
                    }
                }
                Text(stringResource(R.string.feedback_address, FEEDBACK_EMAIL), style = MaterialTheme.typography.bodyLarge)
                Text(stringResource(R.string.feedback_privacy_reminder))
                Text(stringResource(R.string.feedback_reply_notice))
                HorizontalDivider(modifier = Modifier.fillMaxWidth(0.60f))
                Button(
                    onClick = {
                        status = if (openFeedbackEmail(context)) null else R.string.feedback_no_email_app
                        statusSequence++
                    },
                    modifier = Modifier.fillMaxWidth().sizeIn(minHeight = 48.dp),
                ) { Text(stringResource(R.string.open_email_action)) }
                if (status == R.string.feedback_no_email_app) {
                    FeedbackStatus(R.string.feedback_no_email_app, statusSequence, statusRequester)
                }
                Text(stringResource(R.string.feedback_copy_guidance))
                OutlinedButton(
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText(addressLabel, FEEDBACK_EMAIL))
                        status = R.string.feedback_address_copied
                        statusSequence++
                    },
                    modifier = Modifier.fillMaxWidth().sizeIn(minHeight = 48.dp),
                ) { Text(stringResource(R.string.copy_email_action)) }
                if (status == R.string.feedback_address_copied) {
                    FeedbackStatus(R.string.feedback_address_copied, statusSequence, statusRequester)
                }
            }
        }
    }
}

@Composable
private fun FeedbackStatus(message: Int, sequence: Int, requester: BringIntoViewRequester) {
    // A new node also exposes a repeated identical result to accessibility services.
    key(sequence) {
        Text(
            stringResource(message),
            modifier = Modifier.bringIntoViewRequester(requester)
                .semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}
