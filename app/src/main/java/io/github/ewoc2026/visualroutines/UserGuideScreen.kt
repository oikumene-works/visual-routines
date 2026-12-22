package io.github.ewoc2026.visualroutines

import android.view.ViewTreeObserver
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.roundToIntRect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map

private enum class RowType { Continue, Expanded, Collapsed, Paragraph }

// At the end of the guide a tall tablet can show several earlier headings above the
// open section. Restoring the first of those in landscape hides the section being read.
private val guideScrollSaver = listSaver<LazyListState, Int>(
    save = { list ->
        val layout = list.layoutInfo
        val lastHeading = layout.visibleItemsInfo.lastOrNull { it.contentType == RowType.Expanded }
        if (!list.canScrollForward && lastHeading != null && lastHeading.offset >= 0 &&
            lastHeading.index < layout.totalItemsCount - 1
        ) {
            listOf(lastHeading.index, 0)
        } else {
            listOf(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset)
        }
    },
    restore = { LazyListState(it[0], it[1]) },
)

/** Keep the outline and scroll state for this visit. Returning to a saved place is optional. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun UserGuideScreen(state: VisualRoutinesState) {
    val title = stringResource(R.string.user_guide_title)
    val context = LocalContext.current
    val resources = LocalResources.current
    val store = remember(context) { GuideBookmarkStore(context) }
    // Freeze the action for the visit. Updating a bookmark must never insert a row
    // above the reader or move the saved list indices during recreation.
    val initial = rememberSaveable { store.read().orEmpty() }
    val bookmark = remember(initial, LocalConfiguration.current) {
        initial.takeIf { it.isNotEmpty() }?.let(store::resolve)
    }
    val list = rememberSaveable(saver = guideScrollSaver) { LazyListState() }
    var expanded by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val rows = remember(LocalConfiguration.current, expanded) { resources.guideRows(expanded) }
    var destination by remember { mutableStateOf<String?>(null) }
    val focus = remember { FocusRequester() }
    val view = LocalView.current

    fun leave() {
        view.focusedGuideParagraph()?.let(store::save)
        state.backToSettings()
    }
    BackHandler(onBack = ::leave)
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { view.focusedGuideParagraph()?.let(store::save) }

    LaunchedEffect(list, store) {
        // The first layout may restore a short final page with the saved paragraph
        // below earlier text. Only a subsequent change can replace the bookmark.
        snapshotFlow {
            list.layoutInfo.takeUnless { list.isScrollInProgress || it.totalItemsCount == 0 }
        }.filterNotNull().map { layout ->
            layout.visibleItemsInfo.firstOrNull {
                it.contentType == RowType.Paragraph && it.offset + it.size > 0
            }?.key as? String
        }.distinctUntilChanged().drop(1).filterNotNull().collect { key ->
            if (destination == null) store.save(key)
        }
    }

    fun follow(key: String) {
        val topic = key.substringBeforeLast("-p")
        expanded = (expanded + topic.substringBefore('-') + topic).distinct()
        destination = key
    }

    LaunchedEffect(destination) {
        val key = destination ?: return@LaunchedEffect
        val index = rows.indexOfFirst { it.key == key }
        if (index >= 0) ReaderReturn(view).use { request ->
            list.scrollToItem(if (bookmark == null) index else index + 1)
            // Near the end of the guide an earlier row can remain above the target.
            withFrameNanos { }
            if (request.stillCurrent() && list.layoutInfo.visibleItemsInfo.any { it.key == key }) {
                val heading = rows[index] is GuideRow.Heading
                store.save(if (heading) "$key-p0" else key)
                if (heading) focus.requestFocus()
                view.focusGuideRow(key)
            }
        }
        destination = null
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, modifier = Modifier.semantics { heading() }) },
                navigationIcon = {
                    IconButton(onClick = ::leave, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back_action))
                    }
                },
            )
        },
        modifier = Modifier.statusBarsPadding(),
    ) { padding ->
        ScreenSurface(
            modifier = Modifier.padding(padding),
            applySystemBarsPadding = false,
            applyTopContentPadding = false,
            applyBottomContentPadding = false,
            horizontalPadding = 16.dp,
        ) {
            LazyColumn(
                state = list,
                modifier = Modifier.fillMaxSize().testTag("user-guide").semantics {
                    isTraversalGroup = true
                    paneTitle = title
                },
                // Keep the preceding button out of the top gap when following a link.
                contentPadding = PaddingValues(top = 12.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (bookmark != null) {
                    item(key = "continue", contentType = RowType.Continue) {
                        ContinueReading(bookmark.title) { follow(bookmark.key) }
                    }
                }
                items(
                    rows,
                    key = { it.key },
                    contentType = {
                        when (it) {
                            is GuideRow.Heading -> if (it.expanded) RowType.Expanded else RowType.Collapsed
                            is GuideRow.Paragraph -> RowType.Paragraph
                        }
                    },
                ) { row ->
                    when (row) {
                        is GuideRow.Paragraph -> GuideParagraph(row, ::follow)
                        is GuideRow.Heading -> GuideHeading(
                            row,
                            if (row.key == destination) Modifier.focusRequester(focus) else Modifier,
                        ) {
                            if (row.expanded) {
                                expanded = expanded - row.key
                            } else {
                                expanded = expanded + row.key
                                if (!row.section) store.save("${row.key}-p0")
                                // Reveal the beginning of the instructions below a low heading.
                                val layout = list.layoutInfo
                                val item = layout.visibleItemsInfo.firstOrNull { it.key == row.key }
                                if (item != null && item.offset + item.size > layout.viewportEndOffset / 2) {
                                    list.requestScrollToItem(item.index)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ContinueReading(title: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("guide-continue"),
        shape = MaterialTheme.shapes.medium,
        contentPadding = PaddingValues(12.dp),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.guide_continue_reading), style = MaterialTheme.typography.titleMedium)
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge.copy(hyphens = Hyphens.Auto),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun GuideHeading(row: GuideRow.Heading, modifier: Modifier, toggle: () -> Unit) {
    val view = LocalView.current
    var openingNode by remember(view, row.key) { mutableStateOf<Int?>(null) }
    val opening = openingNode
    if (opening != null) {
        // Moving accessibility focus invalidates the Compose host, independently of
        // keyboard focus. Stop watching as soon as the reader leaves this heading.
        DisposableEffect(view, opening) {
            val observer = view.viewTreeObserver
            val listener = ViewTreeObserver.OnPreDrawListener {
                if (!view.hasReaderFocus(opening)) openingNode = null
                true
            }
            observer.addOnPreDrawListener(listener)
            onDispose {
                if (observer.isAlive) observer.removeOnPreDrawListener(listener)
            }
        }
    }

    // TalkBack reads the changed state on activation. On return or arrival by link
    // it reads the state and title, so the cue belongs after the title instead.
    val state = stringResource(if (row.expanded) R.string.tip_expanded else R.string.tip_collapsed)
    val withCue = if (row.expanded && !row.section) {
        val first = if (opening != null) state else row.title
        stringResource(R.string.guide_topic_with_cue, first.guideSentence())
    } else null
    val aligned = if (row.section) modifier else modifier.padding(start = 12.dp)
    val button = aligned.fillMaxWidth().heightIn(min = 48.dp).guideFocusTarget(row.key).semantics {
        heading()
        stateDescription = if (opening != null && withCue != null) withCue else state
    }
    val label: @Composable RowScope.() -> Unit = {
        val style = if (row.section) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge
        val title = Modifier.weight(1f)
        Text(
            row.title,
            modifier = if (opening == null && withCue != null) {
                title.clearAndSetSemantics { text = AnnotatedString(withCue) }
            } else title,
            style = style.copy(hyphens = Hyphens.Auto),
        )
        Icon(
            if (row.expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
            contentDescription = null,
        )
    }
    if (row.section) {
        OutlinedButton(
            onClick = toggle,
            modifier = button,
            shape = MaterialTheme.shapes.medium,
            contentPadding = PaddingValues(12.dp),
            content = label,
        )
    } else {
        FilledTonalButton(
            onClick = {
                openingNode = if (row.expanded) null else view.focusedGuideTopicId(row.key)
                toggle()
            },
            modifier = button,
            shape = MaterialTheme.shapes.medium,
            contentPadding = PaddingValues(12.dp),
            content = label,
        )
    }
}

@Composable
private fun GuideParagraph(row: GuideRow.Paragraph, follow: (String) -> Unit) {
    val text = row.text
    val target = Modifier.guideFocusTarget(row.key)
    val colors = MaterialTheme.colorScheme
    val links = TextLinkStyles(
        style = SpanStyle(color = colors.primary, textDecoration = TextDecoration.Underline),
        focusedStyle = SpanStyle(background = colors.primaryContainer, color = colors.onPrimaryContainer),
    )
    val modifier = when (text.guideInset()) {
        "quote" -> Modifier.padding(start = 12.dp)
            .background(colors.surfaceContainerHigh, MaterialTheme.shapes.small).padding(12.dp)
        "nested" -> Modifier.padding(start = 28.dp, end = 12.dp)
        else -> Modifier.padding(horizontal = 12.dp)
    }
    val formatted = text.guideText(links, follow)
    val style = MaterialTheme.typography.bodyLarge.copy(hyphens = Hyphens.Auto)
    val span = formatted.getLinkAnnotations(0, formatted.length).singleOrNull()
    val destination = (span?.item as? LinkAnnotation.Clickable)?.tag
    if (span == null || destination == null) {
        val reading = formatted.guideReading()
        val spoken = if (reading === formatted) target else target.semantics { this.text = reading }
        Text(formatted, modifier = spoken.then(modifier), style = style)
        return
    }

    val label = formatted.text.substring(span.start, span.end)
    val description = LocalResources.current.guideLinkDescription(destination, label)
    fun SemanticsPropertyReceiver.guideLink() {
        contentDescription = description
        onClick {
            follow(destination)
            true
        }
    }

    // Keep the native link for touch and keyboard use. Expose its action just once
    // to accessibility services, including when the link is the whole paragraph.
    if (label == formatted.text) {
        Text(formatted, modifier = modifier.then(target).clearAndSetSemantics { guideLink() }, style = style)
        return
    }

    val reading = LocalResources.current.guideParagraphWithLink(formatted)
    var bounds by remember(formatted.text) { mutableStateOf(IntRect.Zero) }
    Box(Modifier.semantics { isTraversalGroup = true }) {
        // Include the padding in the paragraph node so a wrapped link covering the
        // full width of the text cannot obscure the entire paragraph on Android.
        Text(
            formatted,
            modifier = target.clearAndSetSemantics { this.text = reading }.then(modifier),
            style = style,
            onTextLayout = {
                bounds = it.getPathForRange(span.start, span.end).getBounds().roundToIntRect()
            },
        )
        Spacer(
            Modifier.matchParentSize().then(modifier)
                .layout { measurable, constraints ->
                    val rect = bounds
                    val link = measurable.measure(Constraints.fixed(rect.width, rect.height))
                    layout(constraints.maxWidth, constraints.maxHeight) { link.place(rect.left, rect.top) }
                }
                .semantics {
                    traversalIndex = 1f
                    guideLink()
                },
        )
    }
}
