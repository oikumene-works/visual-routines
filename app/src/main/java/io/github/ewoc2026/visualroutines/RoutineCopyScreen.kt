package io.github.ewoc2026.visualroutines

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.text.Collator
import java.util.Locale

/** Source choices include paused routines. Sorting here must never change the saved Home order. */
@Composable
internal fun ChooseRoutineScreen(state: VisualRoutinesState) {
    BackHandler(onBack = state::backToManageRoutines)
    var personal by rememberSaveable { mutableStateOf(state.userRoutineIds.isNotEmpty()) }
    var source by rememberSaveable { mutableStateOf<String?>(null) }
    val returning = remember { ReturningRow(source) }
    val personalList = rememberLazyListState()
    val examplesList = rememberLazyListState()
    val language = stringResource(R.string.interface_language_tag)
    val sources = remember(personal, state.routines, language) {
        if (personal) {
            val order = Collator.getInstance(Locale.forLanguageTag(language)).apply { strength = Collator.SECONDARY }
            state.personalChoices.distinctBy { it.id }.sortedWith(compareBy(order) { it.name })
        } else state.exampleRoutines
    }

    val countText = if (language == RoutineReadingLanguage.Finnish.languageTag) {
        finnishCardinal(sources.size)
    } else sources.size.toString()
    val available = pluralStringResource(R.plurals.copy_available_routines, sources.size, countText)
    ScreenSurface(applyTopContentPadding = false, applyBottomContentPadding = false, horizontalPadding = 16.dp) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().semantics { isTraversalGroup = true }.padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = state::backToManageRoutines, modifier = Modifier.semantics { traversalIndex = 1f }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back_action))
                }
                Text(
                    stringResource(R.string.copy_chooser_title),
                    modifier = Modifier.weight(1f).semantics { heading() },
                    style = MaterialTheme.typography.titleLarge,
                )
            }
            SourceGroups(personal) { personal = it }
            ScrollViewport(Modifier.weight(1f)) {
                // Give TalkBack a distinct scroll container for each group. Keep both
                // list states outside the key so switching back restores the position.
                key(personal) {
                    LazyColumn(
                        state = if (personal) personalList else examplesList,
                        modifier = Modifier.fillMaxSize().testTag("copy-sources").semantics {
                            // A new group opens a new pane. Its rows include guidance and
                            // sometimes name correction, so their total is not a routine count.
                            paneTitle = available
                            collectionInfo = CollectionInfo(rowCount = -1, columnCount = 1)
                        },
                        contentPadding = PaddingValues(vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        item {
                            Text(stringResource(R.string.copy_chooser_guidance), style = MaterialTheme.typography.bodyLarge)
                        }
                        if (personal && state.userRoutineIds.isEmpty()) {
                            item { CopyInformation(R.string.copy_empty_title, R.string.copy_empty_body) }
                        }
                        if (personal && state.personalNames?.groups?.isNotEmpty() == true) {
                            item { Column { NameCorrectionLinks(state) } }
                        }
                        items(sources, key = { it.id }) { routine ->
                            val count = routine.steps.size
                            val label = pluralStringResource(R.plurals.copy_source_accessible, count, routine.name, count)
                            RoutineCard(routine, accessibilityLabel = label, returning = returning.matches(routine.id)) {
                                source = routine.id
                                state.openRoutineCopy(routine.id)
                            }
                        }
                    }
                }
            }
        }
    }
}

private val GroupHorizontalPadding = 8.dp

@Composable
private fun SourceGroups(personal: Boolean, selectPersonal: (Boolean) -> Unit) {
    val examples = stringResource(R.string.copy_example_group)
    val wrapped = stringResource(R.string.copy_example_group_wrapped)
    val gap = 8.dp
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Measure the selected weight so switching groups cannot move the list.
        val needsBreak = if (examples == wrapped) false else {
            val style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
            val width = rememberTextMeasurer().measure(examples, style, softWrap = false).size.width
            with(LocalDensity.current) {
                val tabWidth = (constraints.maxWidth - gap.roundToPx()) / 2
                width > tabWidth - 2 * GroupHorizontalPadding.roundToPx()
            }
        }
        Row(
            Modifier.fillMaxWidth().height(IntrinsicSize.Min).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(gap),
        ) {
            SourceGroup(stringResource(R.string.copy_personal_group), personal, Modifier.weight(1f)) {
                selectPersonal(true)
            }
            SourceGroup(
                examples, !personal, Modifier.weight(1f),
                displayLabel = if (needsBreak) wrapped else examples,
            ) { selectPersonal(false) }
        }
    }
}

/** Equal-height choices grow with wrapping labels. Border thickness also conveys selection. */
@Composable
private fun SourceGroup(
    label: String,
    selected: Boolean,
    modifier: Modifier,
    displayLabel: String = label,
    select: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    // Expose the intact word once, without the visual hyphen or line break.
    val wrapped = displayLabel != label
    val tabLabel = if (wrapped) Modifier.semantics { contentDescription = label } else Modifier
    val visualLabel = if (wrapped) Modifier.semantics { hideFromAccessibility() } else Modifier
    Surface(
        modifier = modifier.fillMaxHeight(),
        color = if (selected) colors.primaryContainer else colors.surface,
        shape = MaterialTheme.shapes.small,
        border = if (selected) BorderStroke(2.dp, colors.primary) else BorderStroke(1.dp, colors.outline),
    ) {
        Box(
            Modifier.selectable(selected, role = Role.Tab, onClick = select)
                .then(tabLabel)
                .heightIn(min = 48.dp).padding(horizontal = GroupHorizontalPadding, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                displayLabel,
                modifier = Modifier.fillMaxWidth().then(visualLabel),
                style = MaterialTheme.typography.labelLarge.copy(hyphens = Hyphens.Auto),
                textAlign = TextAlign.Center,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            )
        }
    }
}

@Composable
internal fun CopyRecordingNotice() {
    OutlinedCard(shape = MaterialTheme.shapes.small) {
        CopyInformation(R.string.copy_history_title, R.string.copy_history_body, Modifier.fillMaxWidth().padding(16.dp))
    }
}

@Composable
private fun CopyInformation(@StringRes title: Int, @StringRes body: Int, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(title), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
        val message = LocalResources.current.getText(body)
        Text(message.guideText(TextLinkStyles()) {}, style = MaterialTheme.typography.bodyLarge)
    }
}
