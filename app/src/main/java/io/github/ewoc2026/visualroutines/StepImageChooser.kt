package io.github.ewoc2026.visualroutines

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.ewoc2026.visualroutines.ui.theme.errorNotice
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

/** The action depends on the draft now, including a removed but restorable image. */
internal enum class ImageChoiceError(@param:StringRes val adding: Int, @param:StringRes val replacing: Int) {
    Unreadable(R.string.image_import_unreadable_error, R.string.image_replace_unreadable_error),
    Unsupported(R.string.image_import_unsupported_error, R.string.image_replace_unsupported_error),
    TooLarge(R.string.image_import_size_error, R.string.image_replace_size_error),
    Storage(R.string.image_import_storage_error, R.string.image_replace_storage_error),
    Picker(R.string.image_picker_unavailable, R.string.image_replace_picker_unavailable),
}

/** One picker for new and existing step images. Only a successful choice mutates the step. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BundledImageChooserScreen(
    stepNumber: Int,
    currentImage: EditorStepImage?,
    onCancel: () -> Unit,
    onSelect: (BundledImageAsset) -> Unit,
    onSelectLocal: () -> Unit,
    importing: Boolean,
    importError: ImageChoiceError?,
    attempt: Int,
    canImport: Boolean,
) {
    val backActionText = stringResource(R.string.back_action)
    val chooserTitle = stringResource(R.string.choose_image_title, stepNumber)
    val list = rememberLazyListState()
    val view = LocalView.current
    val window = LocalWindowInfo.current
    val failure = importError?.let { stringResource(if (currentImage == null) it.adding else it.replacing) }
    val focusFailure = failure != null && view.touchExplorationEnabled()
    var progress by remember(importing) { mutableStateOf(false) }
    LaunchedEffect(importing, importError, attempt) {
        if (!importing && importError == null) return@LaunchedEffect
        ReaderReturn(view).use { request ->
            if (importing) {
                delay(500)
                progress = true
            }
            // Start at the failure even when its recovery paragraph needs a second screen.
            withFrameNanos { }
            if (!request.stillCurrent()) return@use
            list.scrollToItem(0)
            // Request once per attempt, outside the lazy row. Browsing back must not steal focus.
            if (failure != null && focusFailure) {
                snapshotFlow { window.isWindowFocused }.first { it }
                withFrameNanos { }
                if (request.stillCurrent()) view.focusImageFailure(failure)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                modifier = Modifier.semantics {
                    isTraversalGroup = true
                    traversalIndex = 0f
                },
                title = {
                    Text(
                        text = chooserTitle,
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.semantics { heading() },
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onCancel,
                        enabled = !importing,
                        modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).semantics {
                            contentDescription = backActionText
                            traversalIndex = 1f
                        },
                    ) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null) }
                },
            )
        },
        modifier = Modifier.statusBarsPadding().semantics { isTraversalGroup = true },
    ) { padding ->
        ScreenSurface(
            modifier = Modifier.padding(padding).semantics {
                traversalIndex = 1f
                paneTitle = chooserTitle
            },
            applySystemBarsPadding = false,
            applyTopContentPadding = false,
            applyBottomContentPadding = false,
        ) {
            LazyColumn(
                state = list,
                modifier = Modifier.fillMaxSize().testTag("step-image-choices"),
                contentPadding = PaddingValues(vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item(key = "device") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (failure != null) {
                            // A second synchronous picker failure also needs a fresh live region.
                            key(attempt) { ImageChoiceFailure(failure, focusFailure) }
                        } else if (progress) {
                            Text(
                                stringResource(R.string.image_import_progress),
                                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            )
                        } else {
                            Text(stringResource(R.string.choose_image_explanation), style = MaterialTheme.typography.bodyLarge)
                        }
                        OutlinedButton(
                            onClick = onSelectLocal,
                            enabled = canImport && !importing,
                            modifier = Modifier.fillMaxWidth().sizeIn(minHeight = 52.dp),
                        ) { Text(stringResource(R.string.select_local_image_action)) }
                        Text(stringResource(R.string.local_image_selection_help), style = MaterialTheme.typography.bodyMedium)
                        OutlinedButton(
                            onClick = onCancel,
                            enabled = !importing,
                            modifier = Modifier.fillMaxWidth().sizeIn(minHeight = 52.dp),
                        ) { Text(stringResource(R.string.cancel_image_choice_action)) }
                    }
                }
                if (!importing) {
                    item(key = "heading") {
                        Text(
                            stringResource(R.string.bundled_images_heading),
                            modifier = Modifier.semantics { heading() },
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                    items(BundledImageLibrary.all, key = { it.assetId }) { asset ->
                        BundledImageChoice(
                            asset = asset,
                            selected = currentImage?.source == RoutineImageSource.BUNDLED && currentImage.assetId == asset.assetId,
                            onSelect = { onSelect(asset) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ImageChoiceFailure(message: String, focusRequested: Boolean) {
    val colors = MaterialTheme.colorScheme.errorNotice
    Surface(
        modifier = Modifier.fillMaxWidth().clearAndSetSemantics {
            text = AnnotatedString(message)
            // Accessibility focus reads the entire notice. A live region could speak it twice.
            if (!focusRequested) liveRegion = LiveRegionMode.Assertive
        },
        shape = MaterialTheme.shapes.small,
        color = colors.fill,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(2.dp, colors.accent),
    ) {
        // Keep the entire first sentence, including the parenthesized cause, together.
        val end = message.indexOf(". ").takeIf { it >= 0 }?.plus(1) ?: message.length
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Warning, contentDescription = null, tint = colors.accent)
                Text(message.take(end), fontWeight = FontWeight.Bold)
            }
            if (end < message.length) Text(message.drop(end).trimStart())
        }
    }
}

@Composable
private fun BundledImageChoice(
    asset: BundledImageAsset,
    selected: Boolean,
    onSelect: () -> Unit,
) {
    val assetName = stringResource(asset.nameResourceId)
    val assetDescription = stringResource(asset.defaultDescriptionResourceId)
    OutlinedCard(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(
                selected = selected,
                onClick = onSelect,
                role = Role.RadioButton,
            )
            .clearAndSetSemantics {
                contentDescription = "$assetName. $assetDescription"
                this.selected = selected
                role = Role.RadioButton
                onClick {
                    onSelect()
                    true
                }
            },
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Image(
                painter = painterResource(asset.drawableResourceId),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .widthIn(max = 360.dp)
                    .fillMaxWidth()
                    .aspectRatio(4f / 3f),
            )
            Text(
                text = assetName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = assetDescription,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (selected) {
                Text(
                    text = stringResource(R.string.current_image),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}
