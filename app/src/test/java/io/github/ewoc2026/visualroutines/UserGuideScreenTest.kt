package io.github.ewoc2026.visualroutines

import android.accessibilityservice.AccessibilityServiceInfo
import android.text.Spanned
import android.text.style.ClickableSpan
import android.text.style.StyleSpan
import android.view.View
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowViewRootImpl

/** Check navigation, layout and semantics independently of spoken TalkBack output. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w360dp-h720dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class UserGuideScreenTest {
    @get:Rule val compose = createComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<VisualRoutinesApplication>()
    private val restoration = StateRestorationTester(compose)
    private lateinit var dispatcher: OnBackPressedDispatcher
    private lateinit var host: View
    private lateinit var input: InputModeManager
    private val visibilityParagraph = 1
    private val recordingParagraph = 2
    private val recording = "Link. Turn on recording. Opens the guide topic Turn on recording for a routine."
    private val examples = "Linkki ohjeeseen Piilota tai näytä esimerkkirutiinit"
    private val heading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)
    private val titles = listOf(
        R.string.guide_steps, R.string.guide_resume, R.string.guide_troubleshooting,
        R.string.guide_personal, R.string.guide_history, R.string.guide_preferences,
        R.string.guide_privacy,
    )
    private fun guide() = compose.onNodeWithTag("user-guide")
    private fun entry() = compose.onNodeWithTag("settings-guide")
    private fun resume() = compose.onNodeWithTag("guide-continue")
    private fun section(index: Int, open: Boolean) = button(app.getString(titles[index]), open, section = true)
    private fun topic(group: Int, index: Int, open: Boolean) =
        button(app.resources.getStringArray(group)[index], open)

    private fun openTitle(title: String) = app.getString(
        R.string.guide_topic_with_cue, if (title.endsWith('?')) title else "$title."
    )

    private fun button(title: String, open: Boolean, section: Boolean = false): SemanticsNodeInteraction {
        val label = if (open && !section) openTitle(title) else title
        return compose.onNode(heading and hasText(label))
            .assertIsDisplayed().assertHasClickAction().assertHeightIsAtLeast(48.dp)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription,
                app.getString(if (open) R.string.tip_expanded else R.string.tip_collapsed)))
    }

    private fun launch(scale: Float, editing: Boolean = false): VisualRoutinesState {
        val state = testState(app, app.routineRepository).apply {
            updateAllowRoutineEditing(editing)
            openSettings()
        }
        RuntimeEnvironment.setFontScale(scale)
        restoration.setContent {
            host = LocalView.current
            input = LocalInputModeManager.current
            dispatcher = requireNotNull(LocalOnBackPressedDispatcherOwner.current).onBackPressedDispatcher
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                VisualRoutinesApp(state)
            }
        }
        val title = app.getString(R.string.user_guide_title)
        entry().performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp).assertTextEquals(title)
        val rows = listOf("appearance", "guide", "privacy", "error-log", "feedback")
            .map { compose.onNodeWithTag("settings-$it").getUnclippedBoundsInRoot() }
        assertTrue(rows.zipWithNext().all { (first, second) -> first.bottom <= second.top })
        entry().performClick()
        assertEquals(AppScreen.UserGuide, state.screen)
        guide().assert(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, title))
        compose.onNodeWithText(title).assertIsDisplayed().assert(heading)
        return state
    }

    private fun visibleTextFits(previewId: Int? = null) {
        val text = SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult)
        compose.onAllNodes(text, useUnmergedTree = true).fetchSemanticsNodes().forEach { node ->
            val results = mutableListOf<TextLayoutResult>()
            node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results)
            for (result in results) {
                val label = result.layoutInput.text.text
                assertTrue(label, result.multiParagraph.height <= result.size.height + 1f)
                if (node.id == previewId) assertTrue(label, result.lineCount <= 3)
                repeat(result.lineCount) { line ->
                    if (node.id != previewId || line != 2) assertFalse(label, result.isLineEllipsized(line))
                    assertTrue(label, result.getLineLeft(line) >= -1f)
                    assertTrue(label, result.getLineRight(line) <= result.size.width + 1f)
                }
            }
        }
    }

    private fun layout(scale: Float) {
        launch(scale)
        resume().assertDoesNotExist()
        // Opening from the end keeps all earlier indices stable, including off-screen sections.
        for (index in titles.indices.reversed()) {
            guide().performScrollToIndex(index)
            val button = section(index, false)
            val viewport = guide().getUnclippedBoundsInRoot()
            val row = button.getUnclippedBoundsInRoot()
            assertEquals(viewport.left, row.left)
            assertEquals(viewport.right, row.right)
            visibleTextFits()
            button.performClick()
            section(index, true)
            if (index == titles.lastIndex) {
                // No intervening scroll. The last button used to show only a sliver of text.
                val first = app.resources.getStringArray(R.array.guide_privacy_topics).first()
                val topic = compose.onNodeWithText(first).assertIsDisplayed().getUnclippedBoundsInRoot()
                assertEquals(viewport.left + 12.dp, topic.left)
                assertEquals(viewport.right, topic.right)
                assertTrue(topic.bottom <= viewport.bottom)
            }
        }
        val last = app.resources.getStringArray(R.array.guide_privacy_topics).last()
        guide().performScrollToNode(hasText(last))
        button(last, false).performClick()
        button(last, true)
        val firstParagraph = app.resources.getStringArray(R.array.guide_privacy_4).first()
        compose.onNodeWithText(firstParagraph).assertIsDisplayed()
        visibleTextFits()

        // Only the saved topic preview can end with an ellipsis. Keep the full accessible name.
        guide().performScrollToKey("history-7")
        topic(R.array.guide_history_topics, 6, false).performClick()
        guide().performScrollToKey("history-7-p8")
        val quote = compose.onNodeWithText(app.resources.getStringArray(R.array.guide_history_7)[8])
        val before = quote.assertIsDisplayed().getUnclippedBoundsInRoot()
        compose.runOnIdle { dispatcher.onBackPressed() }
        entry().assertIsDisplayed().performClick()
        val title = app.resources.getStringArray(R.array.guide_history_topics)[6]
        val action = resume().assertIsDisplayed().assertHeightIsAtLeast(48.dp)
            .assertTextEquals(app.getString(R.string.guide_continue_reading), title)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        val bounds = action.getUnclippedBoundsInRoot()
        val viewport = guide().getUnclippedBoundsInRoot()
        assertTrue(bounds.top >= viewport.top && bounds.bottom <= viewport.bottom)
        val preview = compose.onNodeWithText(title, useUnmergedTree = true).fetchSemanticsNode()
        visibleTextFits(previewId = if (scale == 2f) preview.id else null)
        quote.assertDoesNotExist()
        action.performClick()
        assertEquals(before, quote.assertIsDisplayed().getUnclippedBoundsInRoot())
        guide().performScrollToKey("history-7")
        topic(R.array.guide_history_topics, 6, true)
        guide().performScrollToKey("privacy")
        section(6, false)
    }

    @Test @Config(qualifiers = "w360dp-h720dp-mdpi") fun phone() = layout(1f)
    @Test @Config(qualifiers = "w832dp-h384dp-land-mdpi") fun widePhone() = layout(1f)
    @Test @Config(qualifiers = "w800dp-h1280dp-mdpi") fun tablet() = layout(1f)
    @Test @Config(qualifiers = "w1280dp-h800dp-land-mdpi") fun wideTablet() = layout(1f)
    @Test @Config(qualifiers = "w360dp-h720dp-mdpi") fun largePhone() = layout(2f)
    @Test @Config(qualifiers = "w832dp-h384dp-land-mdpi") fun largeWidePhone() = layout(2f)
    @Test @Config(qualifiers = "w800dp-h1280dp-mdpi") fun largeTablet() = layout(2f)
    @Test @Config(qualifiers = "w1280dp-h800dp-land-mdpi") fun largeWideTablet() = layout(2f)
    @Test @Config(qualifiers = "fi-w360dp-h720dp-mdpi") fun finnishPhone() = layout(1f)
    @Test @Config(qualifiers = "fi-w832dp-h384dp-land-mdpi") fun finnishWidePhone() = layout(1f)
    @Test @Config(qualifiers = "fi-w800dp-h1280dp-mdpi") fun finnishTablet() = layout(1f)
    @Test @Config(qualifiers = "fi-w1280dp-h800dp-land-mdpi") fun finnishWideTablet() = layout(1f)
    @Test @Config(qualifiers = "fi-w360dp-h720dp-mdpi") fun largeFinnishPhone() = layout(2f)
    @Test @Config(qualifiers = "fi-w832dp-h384dp-land-mdpi") fun largeFinnishWidePhone() = layout(2f)
    @Test @Config(qualifiers = "fi-w800dp-h1280dp-mdpi") fun largeFinnishTablet() = layout(2f)
    @Test @Config(qualifiers = "fi-w1280dp-h800dp-land-mdpi") fun largeFinnishWideTablet() = layout(2f)

    @Test fun browsingHeadingsDoesNotCreateOrReplaceTheBookmark() {
        launch(1f)
        fun reopen() {
            compose.onNodeWithContentDescription(app.getString(R.string.back_action)).performClick()
            entry().assertIsDisplayed().performClick()
        }
        section(0, false).performClick()
        reopen()
        resume().assertDoesNotExist()
        section(1, false).performClick()
        guide().performScrollToKey("resume-p3")
        val paragraph = compose.onNodeWithText(app.resources.getStringArray(R.array.guide_resume_intro)[3])
        val before = paragraph.assertIsDisplayed().getUnclippedBoundsInRoot()
        resume().assertDoesNotExist()
        restoration.emulateSavedInstanceStateRestore()
        resume().assertDoesNotExist()
        assertEquals(before, paragraph.assertIsDisplayed().getUnclippedBoundsInRoot())
        reopen()
        resume().assertTextEquals("Continue reading", app.getString(R.string.guide_resume))
        section(0, false).performClick()
        reopen()
        section(0, false)
        section(1, false)
        resume().performClick()
        assertEquals(before, paragraph.assertIsDisplayed().getUnclippedBoundsInRoot())
    }

    @Test fun freshAppStateReturnsToTheSameParagraphAtTwiceTheTextSize() {
        var state = testState(app, app.routineRepository).apply { openUserGuide() }
        var scale = 1f
        restoration.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                VisualRoutinesApp(state)
            }
        }
        section(0, false).performClick()
        topic(R.array.guide_steps_topics, 0, false).performClick()
        guide().performScrollToKey("steps-1-p3")
        val paragraph = compose.onNodeWithText(app.resources.getStringArray(R.array.guide_steps_1)[3])
        paragraph.assertIsDisplayed()
        compose.onNodeWithContentDescription(app.getString(R.string.back_action)).performClick()
        entry().assertIsDisplayed()
        state = testState(app, app.routineRepository).apply { openUserGuide() }
        scale = 2f
        restoration.emulateSavedInstanceStateRestore()
        section(0, false)
        paragraph.assertDoesNotExist()
        resume().assertTextEquals("Continue reading", "Try an example routine").performClick()
        val viewport = guide().getUnclippedBoundsInRoot()
        assertEquals(viewport.top + 12.dp, paragraph.assertIsDisplayed().getUnclippedBoundsInRoot().top)
        guide().performScrollToKey("steps-1-p$recordingParagraph")
        compose.onNodeWithContentDescription(recording).performClick()
        val target = topic(R.array.guide_history_topics, 0, true).getUnclippedBoundsInRoot()
        assertEquals(viewport.top + 12.dp, target.top)
    }

    @Test fun returningToTheFinalParagraphKeepsItEvenWhenTheListCannotScrollItToTheTop() {
        val store = GuideBookmarkStore(app)
        val body = app.resources.getStringArray(R.array.guide_privacy_4)
        val key = "privacy-4-p${body.lastIndex}"
        store.save(key)
        launch(1f)
        resume().performClick()
        compose.onNodeWithText(body.last()).assertIsDisplayed()
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithText(body.last()).assertIsDisplayed()
        compose.runOnIdle { dispatcher.onBackPressed() }
        assertEquals(key, store.resolve(requireNotNull(store.read()))?.key)
    }

    private fun enableReader() {
        shadowOf(app.getSystemService(AccessibilityManager::class.java)).apply {
            // Compose computes traversal order only when a service is present.
            setEnabledAccessibilityServiceList(listOf(AccessibilityServiceInfo()))
            setEnabled(true)
            setTouchExplorationEnabled(true)
        }
    }

    private fun checkReaderAction(closed: String, open: String) {
        enableReader()
        launch(2f)
        fun activate(node: SemanticsNodeInteraction, expected: String) {
            val id = node.fetchSemanticsNode().id
            compose.runOnIdle {
                val provider = requireNotNull(host.accessibilityNodeProvider)
                val info = requireNotNull(provider.createAccessibilityNodeInfo(id))
                assertTrue(info.isHeading && info.isClickable && info.isVisibleToUser)
                assertEquals(expected, info.stateDescription.toString())
                assertTrue(provider.performAction(id, AccessibilityNodeInfo.ACTION_CLICK, null))
            }
        }
        activate(section(0, false), closed)
        activate(section(0, true), open)
        activate(section(0, false), closed)
        activate(topic(R.array.guide_steps_topics, 0, false), closed)
        activate(topic(R.array.guide_steps_topics, 0, true), open)
        topic(R.array.guide_steps_topics, 0, false)
    }

    @Test fun readerAction() = checkReaderAction("Collapsed", "Expanded")
    @Test @Config(qualifiers = "fi-w360dp-h720dp-mdpi")
    fun finnishReaderAction() = checkReaderAction("Supistettu", "Laajennettu")

    private fun checkTopicReading(title: String, expanded: String, cue: String) {
        enableReader()
        launch(2f)
        section(0, false).performClick()
        val id = topic(R.array.guide_steps_topics, 0, false).fetchSemanticsNode().id
        val provider = compose.runOnIdle { requireNotNull(host.accessibilityNodeProvider) }
        fun action(target: Int, action: Int) = compose.runOnIdle {
            assertTrue(provider.performAction(target, action, null))
        }
        fun checkHeading(label: String, state: String) {
            val headingNode = compose.onNode(heading and hasText(label)).assertTextEquals(label)
            assertEquals(id, headingNode.fetchSemanticsNode().id)
            val labelId = compose.onNodeWithText(label, useUnmergedTree = true).fetchSemanticsNode().id
            compose.runOnIdle {
                val info = requireNotNull(provider.createAccessibilityNodeInfo(id))
                assertTrue(info.isAccessibilityFocused && info.isHeading && info.isClickable)
                assertEquals(state, info.stateDescription.toString())
                assertEquals(label, requireNotNull(provider.createAccessibilityNodeInfo(labelId)).text.toString())
            }
        }

        action(id, AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS)
        action(id, AccessibilityNodeInfo.ACTION_CLICK)
        compose.runOnIdle { host.viewTreeObserver.dispatchOnPreDraw() }
        checkHeading(title, "$expanded. $cue")
        val text = app.resources.getStringArray(R.array.guide_steps_1).first()
        val first = compose.onNodeWithText(text, substring = true).assertIsDisplayed().fetchSemanticsNode().id
        compose.runOnIdle {
            val info = requireNotNull(provider.createAccessibilityNodeInfo(id))
            val next = "android.view.accessibility.extra.EXTRA_DATA_TEST_TRAVERSALBEFORE_VAL"
            assertEquals(first, info.extras.getInt(next, -1))
        }
        action(first, AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS)
        compose.runOnIdle { host.viewTreeObserver.dispatchOnPreDraw() }
        compose.runOnIdle {
            assertTrue(requireNotNull(provider.createAccessibilityNodeInfo(first)).isAccessibilityFocused)
        }
        action(id, AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS)
        checkHeading("$title. $cue", expanded)
        action(id, AccessibilityNodeInfo.ACTION_CLICK)
        checkHeading(title, app.getString(R.string.tip_collapsed))
        action(id, AccessibilityNodeInfo.ACTION_CLICK)
        checkHeading(title, "$expanded. $cue")
        restoration.emulateSavedInstanceStateRestore()
        topic(R.array.guide_steps_topics, 0, true)
    }

    @Test fun topicCueFollowsTheTitleOnReturn() =
        checkTopicReading("Try an example routine", "Expanded", "The instructions follow this heading.")

    @Test @Config(qualifiers = "fi-w360dp-h720dp-mdpi")
    fun finnishTopicCueFollowsTheTitleOnReturn() =
        checkTopicReading("Kokeile esimerkkirutiinia", "Laajennettu", "Ohje alkaa heti otsikon jälkeen.")

    @Test fun allTopicsAndTheResumeIntroductionAreReachableInOrder() {
        launch(2f, editing = true)
        val topics = listOf(
            R.array.guide_steps_topics, R.array.guide_resume_topics, R.array.guide_troubleshooting_topics,
            R.array.guide_personal_topics, R.array.guide_history_topics, R.array.guide_preferences_topics,
            R.array.guide_privacy_topics,
        )
        val sections = app.resources.guideRows(emptyList()).map { it.key }
        val outline = app.resources.guideRows(sections)
        var row = 0
        for ((index, group) in topics.withIndex()) {
            guide().performScrollToIndex(row++)
            section(index, false).performClick()
            if (group == R.array.guide_resume_topics) {
                for (paragraph in app.resources.getStringArray(R.array.guide_resume_intro)) {
                    guide().performScrollToIndex(row++)
                    val cued = app.getString(R.string.guide_paragraph_with_link, paragraph)
                    compose.onNode(hasText(paragraph) or hasText(cued)).assertIsDisplayed()
                    visibleTextFits()
                }
            }
            for (topic in app.resources.getStringArray(group)) {
                guide().performScrollToIndex(row)
                val target = outline[row++].key
                button(topic, false).performClick()
                val opened = button(topic, true)
                val paragraph = app.resources.guideRows(sections + target)[row] as GuideRow.Paragraph
                val body = paragraph.text.toString()
                compose.onAllNodes(hasText(body) or hasText(app.getString(R.string.guide_paragraph_with_link, body)))
                    .onFirst().assertIsDisplayed()
                visibleTextFits()
                opened.performClick()
                button(topic, false)
            }
        }
        assertEquals(outline.size, row)
    }

    @Test @Config(qualifiers = "fi-w360dp-h720dp-mdpi")
    fun finnishOutline() = allTopicsAndTheResumeIntroductionAreReachableInOrder()

    @Test @Config(qualifiers = "fi-w600dp-h960dp-mdpi")
    fun shorterWindowKeepsTheOpenFinalSectionInViewUntilTheReaderScrollsAway() {
        val state = testState(app, app.routineRepository).apply { openUserGuide() }
        var height = 960.dp
        RuntimeEnvironment.setFontScale(2f)
        restoration.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                Box(Modifier.height(height)) { UserGuideScreen(state) }
            }
        }
        val last = titles.lastIndex
        guide().performScrollToIndex(last)
        section(last, false).performClick()
        val topic = compose.onNodeWithText(app.resources.getStringArray(R.array.guide_privacy_topics).first())
        topic.assertIsDisplayed()
        height = 480.dp
        restoration.emulateSavedInstanceStateRestore()
        section(last, true)
        topic.assertIsDisplayed()
        guide().performScrollToIndex(0)
        restoration.emulateSavedInstanceStateRestore()
        section(0, false)
    }

    @Test fun openSectionsSurviveRecreationAndCloseIndependentlyUntilLeaving() {
        val state = launch(2f)
        val settings = state.homeSettings
        section(0, false).performTouchInput { click(Offset(5f, centerY)) }
        val firstTopic = compose.onNodeWithText(app.resources.getStringArray(R.array.guide_steps_topics).first())
        firstTopic.assertIsDisplayed()
        guide().performScrollToIndex(5)
        section(1, false).performTouchInput { click(Offset(width - 5f, centerY)) }
        val before = section(1, true).fetchSemanticsNode().boundsInRoot
        restoration.emulateSavedInstanceStateRestore()
        assertEquals(before, section(1, true).fetchSemanticsNode().boundsInRoot)
        guide().performScrollToIndex(0)
        section(0, true).performClick()
        firstTopic.assertDoesNotExist()
        guide().performScrollToIndex(1)
        section(1, true)
        compose.runOnIdle { dispatcher.onBackPressed() }
        entry().assertIsDisplayed().performClick()
        section(0, false)
        guide().performScrollToIndex(1)
        section(1, false)
        compose.onNodeWithContentDescription(app.getString(R.string.back_action)).performClick()
        entry().assertIsDisplayed()
        assertEquals(AppScreen.Settings, state.screen)
        assertEquals(settings, state.homeSettings)
    }

    @Test @Config(qualifiers = "fi-w832dp-h384dp-land-mdpi")
    fun finnishReturnWithEditingOff() {
        assertEquals("Käyttöohje", app.getString(R.string.user_guide_title))
        openSectionsSurviveRecreationAndCloseIndependentlyUntilLeaving()
    }

    private fun followExampleLink(paragraph: Int, description: String, group: Int, index: Int, body: Int) {
        launch(2f)
        section(0, false).performClick()
        topic(R.array.guide_steps_topics, 0, false).performTouchInput { click(Offset(5f, centerY)) }
        val link = app.resources.getStringArray(R.array.guide_steps_1)[paragraph]
        repeat(2) {
            guide().performScrollToIndex(2 + paragraph)
            visibleTextFits()
            compose.onNodeWithText(app.getString(R.string.guide_paragraph_with_link, link)).assertIsDisplayed()
            compose.onNodeWithContentDescription(description).assertIsDisplayed().performClick()
            val target = topic(group, index, true).getUnclippedBoundsInRoot()
            val viewport = guide().getUnclippedBoundsInRoot()
            assertTrue(target.top >= viewport.top && target.bottom <= viewport.bottom)
            compose.onNodeWithText(app.resources.getStringArray(body).first()).assertIsDisplayed()
            visibleTextFits()
            restoration.emulateSavedInstanceStateRestore()
            topic(group, index, true)
            guide().performScrollToIndex(0)
            section(0, true)
            topic(R.array.guide_steps_topics, 0, true)
        }
        section(0, true).performClick()
        section(0, false).performClick()
        topic(R.array.guide_steps_topics, 0, true).performClick()
        topic(R.array.guide_steps_topics, 0, false)
        guide().performScrollToNode(heading and hasText(openTitle(app.resources.getStringArray(group)[index])))
        topic(group, index, true)
    }

    private fun ensureWindowFocus() {
        // Model the foreground window after Robolectric's font-scale change.
        compose.runOnIdle {
            if (!host.hasWindowFocus()) {
                Shadow.extract<ShadowViewRootImpl>(host.rootView.parent).callWindowFocusChanged(true)
            }
        }
    }

    @Test @Config(qualifiers = "fi-w832dp-h384dp-land-mdpi")
    fun bothBackActionsReturnReaderFocusToTheGuideButton() {
        enableReader()
        launch(2f)
        ensureWindowFocus()
        repeat(2) { turn ->
            if (turn == 0) compose.runOnIdle { dispatcher.onBackPressed() }
            else compose.onNodeWithContentDescription(app.getString(R.string.back_action)).performClick()
            val id = entry().assertIsDisplayed().fetchSemanticsNode().id
            val other = compose.onNodeWithTag("settings-appearance").fetchSemanticsNode().id
            compose.runOnIdle {
                assertTrue(host.hasReaderFocus(id))
                assertFalse(host.hasReaderFocus(other))
            }
            if (turn == 0) entry().performClick()
        }
    }

    @Test fun returningFromGuideRespectsANewerMoveToAppearance() {
        enableReader()
        launch(1f)
        ensureWindowFocus()
        val appearance = compose.onNodeWithTag("settings-appearance")
        compose.mainClock.autoAdvance = false
        try {
            compose.runOnIdle { dispatcher.onBackPressed() }
            compose.mainClock.advanceTimeUntil(1_000) { entry().isDisplayed() && appearance.isDisplayed() }
            val guideId = entry().fetchSemanticsNode().id
            val other = appearance.fetchSemanticsNode().id
            compose.runOnIdle {
                assertFalse(host.hasReaderFocus(guideId))
                val provider = requireNotNull(host.accessibilityNodeProvider)
                assertTrue(provider.performAction(other, AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null))
                assertTrue(host.hasReaderFocus(other))
            }
            compose.mainClock.advanceTimeBy(600)
            compose.runOnIdle {
                assertTrue(host.hasReaderFocus(other))
                assertFalse(host.hasReaderFocus(guideId))
            }
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test fun replacingGuideSeparatorsPreservesOneContinuousEmphasis() {
        val visual = buildAnnotatedString {
            append("A · B. ")
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("One · two") }
        }
        val reading = visual.guideReading()
        assertEquals("A · B. One · two", visual.text)
        assertEquals("A, B. One, two", reading.text)
        val emphasis = reading.spanStyles.single()
        assertEquals(FontWeight.Bold, emphasis.item.fontWeight)
        assertEquals("One, two", reading.text.substring(emphasis.start, emphasis.end))
        val cued = app.resources.guideParagraphWithLink(visual)
        assertEquals("A, B. One, two The next item is a link.", cued.text)
        assertEquals(reading.spanStyles, cued.spanStyles)
    }

    @Test fun resumeReturnsReaderFocusToTheParagraphEvenWithoutScrolling() {
        enableReader()
        launch(1f)
        ensureWindowFocus()
        section(0, false).performClick()
        topic(R.array.guide_steps_topics, 0, false).performClick()
        val paragraph = compose.onNodeWithText(app.resources.getStringArray(R.array.guide_steps_1).first())
        val before = paragraph.assertIsDisplayed().fetchSemanticsNode().id
        compose.runOnIdle {
            val provider = requireNotNull(host.accessibilityNodeProvider)
            assertTrue(provider.performAction(before, AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null))
            dispatcher.onBackPressed()
        }
        entry().assertIsDisplayed().performClick()
        val action = resume().assertTextEquals("Continue reading", "Try an example routine").fetchSemanticsNode().id
        compose.runOnIdle {
            val provider = requireNotNull(host.accessibilityNodeProvider)
            val info = requireNotNull(provider.createAccessibilityNodeInfo(action))
            assertTrue(info.isVisibleToUser && info.isClickable && !info.isHeading)
            assertTrue(provider.performAction(action, AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null))
            assertTrue(provider.performAction(action, AccessibilityNodeInfo.ACTION_CLICK, null))
        }
        val after = paragraph.assertIsDisplayed().fetchSemanticsNode().id
        compose.runOnIdle { assertTrue(host.hasReaderFocus(after)) }
    }

    @Test @Config(qualifiers = "fi-w360dp-h720dp-mdpi")
    fun shortenedPreviewKeepsTheCompleteTitleForTheReader() {
        enableReader()
        GuideBookmarkStore(app).save("history-7-p8")
        launch(2f)
        val title = app.resources.getStringArray(R.array.guide_history_topics)[6]
        resume().assertTextEquals("Jatka lukemista", title)
        val preview = compose.onNodeWithText(title, useUnmergedTree = true).fetchSemanticsNode()
        compose.runOnIdle {
            val results = mutableListOf<TextLayoutResult>()
            preview.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results)
            val layout = results.single()
            assertEquals(3, layout.lineCount)
            assertTrue(layout.isLineEllipsized(2))
            val info = requireNotNull(host.accessibilityNodeProvider?.createAccessibilityNodeInfo(preview.id))
            assertEquals(title, info.text.toString())
        }
    }

    @Test fun resumeFocusesTheParagraphBeforeItsLinkAndTheLinkAloneWhenItIsTheWholeRow() {
        enableReader()
        val store = GuideBookmarkStore(app)
        store.save("steps-1-p$recordingParagraph")
        launch(2f)
        ensureWindowFocus()
        resume().performClick()
        val text = app.resources.getStringArray(R.array.guide_steps_1)[recordingParagraph]
        val paragraph = compose.onNodeWithText(app.getString(R.string.guide_paragraph_with_link, text))
            .assertIsDisplayed().fetchSemanticsNode().id
        compose.runOnIdle {
            assertTrue(host.hasReaderFocus(paragraph))
            dispatcher.onBackPressed()
        }
        entry().assertIsDisplayed()
        store.save("history-7-p16")
        entry().performClick()
        resume().performClick()
        val label = app.resources.getStringArray(R.array.guide_history_7)[16]
        val link = compose.onNodeWithContentDescription(app.getString(R.string.guide_link, label))
            .assertIsDisplayed().assertHasClickAction().fetchSemanticsNode().id
        compose.runOnIdle { assertTrue(host.hasReaderFocus(link)) }
    }

    private fun activateReaderLink(description: String, group: Int, index: Int) {
        ensureWindowFocus()
        val source = compose.onNodeWithContentDescription(description).assertIsDisplayed().fetchSemanticsNode().id
        compose.runOnIdle {
            assertTrue(host.hasWindowFocus())
            val provider = requireNotNull(host.accessibilityNodeProvider)
            val info = requireNotNull(provider.createAccessibilityNodeInfo(source))
            assertTrue(info.isVisibleToUser && info.isClickable)
            assertEquals(description, info.contentDescription.toString())
            assertTrue(provider.performAction(source, AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null))
            assertTrue(provider.performAction(source, AccessibilityNodeInfo.ACTION_CLICK, null))
        }
        val target = topic(group, index, true).fetchSemanticsNode().id
        compose.runOnIdle {
            val provider = requireNotNull(host.accessibilityNodeProvider)
            val info = requireNotNull(provider.createAccessibilityNodeInfo(target))
            assertTrue("Expected reader focus on $target", info.isAccessibilityFocused)
        }
    }

    private fun assertReaderParagraph(body: CharSequence, spoken: String): Int {
        val source = compose.onNodeWithText(spoken).assertIsDisplayed().fetchSemanticsNode()
        val reading = source.config[SemanticsProperties.Text].single()
        assertFalse(reading.hasLinkAnnotations(0, reading.length))
        fun styles(text: CharSequence): Set<Triple<Int, Int, Int>> {
            if (text !is Spanned) return emptySet()
            return text.getSpans(0, text.length, StyleSpan::class.java).map {
                Triple(it.style, text.getSpanStart(it), text.getSpanEnd(it))
            }.toSet()
        }
        val expected = styles(body)
        assertTrue(expected.isNotEmpty())
        compose.runOnIdle {
            val info = requireNotNull(host.accessibilityNodeProvider?.createAccessibilityNodeInfo(source.id))
            assertTrue(info.isVisibleToUser && !info.isClickable)
            val text = requireNotNull(info.text)
            assertEquals(spoken, text.toString())
            assertEquals(expected, styles(text))
            if (text is Spanned) assertTrue(text.getSpans(0, text.length, ClickableSpan::class.java).isEmpty())
        }
        return source.id
    }

    private fun readExample(paragraph: Int, cue: String, description: String, group: Int, index: Int) {
        enableReader()
        launch(2f)
        section(0, false).performClick()
        topic(R.array.guide_steps_topics, 0, false).performClick()
        guide().performScrollToIndex(2 + paragraph)
        val body = app.resources.getTextArray(R.array.guide_steps_1)[paragraph]
        val source = assertReaderParagraph(body, "$body $cue")
        val action = compose.onNodeWithContentDescription(description).fetchSemanticsNode().id
        compose.runOnIdle {
            val provider = requireNotNull(host.accessibilityNodeProvider)
            val info = requireNotNull(provider.createAccessibilityNodeInfo(source))
            // Compose exposes the next virtual ID for tests on unsealed Android nodes.
            val next = "android.view.accessibility.extra.EXTRA_DATA_TEST_TRAVERSALBEFORE_VAL"
            assertEquals(action, info.extras.getInt(next, -1))
        }
        activateReaderLink(description, group, index)
    }

    @Test fun readerGetsTheWholeParagraphBeforeTheRecordingLink() =
        readExample(recordingParagraph, "The next item is a link.", recording, R.array.guide_history_topics, 0)

    @Test @Config(qualifiers = "fi-w360dp-h720dp-mdpi")
    fun finnishRecordingLinkPrecedesTheFirstRun() =
        readExample(recordingParagraph, "Seuraavana on linkki.", "Linkki ohjeeseen Ota suoritusten tallennus käyttöön",
            R.array.guide_history_topics, 0)

    @Test @Config(qualifiers = "fi-w360dp-h720dp-mdpi")
    fun readerGetsTheFinnishCueBeforeTheWrappedLink() =
        readExample(visibilityParagraph, "Seuraavana on linkki.", examples, R.array.guide_preferences_topics, 0)

    @Test @Config(qualifiers = "w800dp-h1280dp-mdpi")
    fun tabletKeepsTheParagraphAndItsLinkInOrder() =
        readExample(visibilityParagraph, "The next item is a link.", "Link to the guide topic Hide or show example routines",
            R.array.guide_preferences_topics, 0)

    private fun followWrongStepLink(question: String, destination: String) {
        enableReader()
        launch(2f)
        guide().performScrollToIndex(2)
        section(2, false).performClick()
        topic(R.array.guide_troubleshooting_topics, 1, false).performClick()
        // The warning must precede the general advice to retry saving.
        val paragraphs = app.resources.getStringArray(R.array.guide_troubleshooting_2)
        assertEquals(question, paragraphs.first())
        compose.onNodeWithText(question).assertIsDisplayed()
        val description = app.getString(R.string.guide_link, destination)
        guide().performScrollToNode(hasContentDescription(description))
        val warning = app.getString(R.string.guide_paragraph_with_link, paragraphs[1])
        assertReaderParagraph(app.resources.getTextArray(R.array.guide_troubleshooting_2)[1], warning)
        visibleTextFits()
        val group = R.array.guide_personal_topics
        activateReaderLink(description, group, app.resources.getStringArray(group).indexOf(destination))
    }

    @Test fun saveErrorWarnsAboutWrongStepBeforeRetry() =
        followWrongStepLink("Did you delete the wrong step?", "Delete a step you no longer need")

    @Test @Config(qualifiers = "fi-w360dp-h720dp-mdpi")
    fun finnishSaveErrorWarnsAboutWrongStepBeforeRetry() =
        followWrongStepLink("Poistitko väärän askeleen?", "Poista tarpeeton askel")

    private fun openHistoryTopic(source: Int): Array<String> {
        enableReader()
        launch(2f)
        guide().performScrollToIndex(4)
        section(4, false).performClick()
        val group = R.array.guide_history_topics
        val titles = app.resources.getStringArray(group)
        guide().performScrollToNode(heading and hasText(titles[source]))
        topic(group, source, false).performClick()
        return titles
    }

    private fun followNameCorrectionLinks(changeNames: String, allowEditing: String) {
        openHistoryTopic(10)
        val correction = app.resources.guideLinkDescription("troubleshooting-6", changeNames)
        guide().performScrollToNode(hasContentDescription(correction))
        activateReaderLink(correction, R.array.guide_troubleshooting_topics, 5)
        val editing = app.resources.guideLinkDescription("personal-1", allowEditing)
        guide().performScrollToNode(hasContentDescription(editing))
        activateReaderLink(editing, R.array.guide_personal_topics, 0)
    }

    @Test fun nameCorrectionFromPendingDeletion() =
        followNameCorrectionLinks("give the routines different names", "allow editing")

    @Test @Config(qualifiers = "fi-w360dp-h720dp-mdpi")
    fun finnishNameCorrectionFromPendingDeletion() =
        followNameCorrectionLinks("korjaa nimet", "salli muokkaus")

    private fun followCompletionStatesLink(label: String) {
        val titles = openHistoryTopic(8)
        val description = app.getString(R.string.guide_link_to_topic, label, titles[6])
        guide().performScrollToNode(hasContentDescription(description))
        activateReaderLink(description, R.array.guide_history_topics, 6)
    }

    @Test fun completionStatesFromRetentionExample() =
        followCompletionStatesLink("Completions waiting to be recorded.")

    @Test @Config(qualifiers = "fi-w360dp-h720dp-mdpi")
    fun finnishCompletionStatesFromRetentionExample() =
        followCompletionStatesLink("Kirjaamista odottavia suorituksia.")

    private fun followPendingDeletionLink(source: Int) {
        val titles = openHistoryTopic(source)
        val title = app.resources.getQuantityString(R.plurals.pending_delete_entry, 2)
        val description = app.getString(R.string.guide_link, title)
        guide().performScrollToNode(hasContentDescription(description))
        activateReaderLink(description, R.array.guide_history_topics, titles.indexOf(title))
    }

    @Test fun pendingDeletionFromCompletionStates() = followPendingDeletionLink(6)
    @Test fun pendingDeletionFromHistoryDeletion() = followPendingDeletionLink(11)

    @Test @Config(qualifiers = "fi-w360dp-h720dp-mdpi")
    fun finnishPendingDeletionFromCompletionStates() = followPendingDeletionLink(6)

    @Test @Config(qualifiers = "fi-w360dp-h720dp-mdpi")
    fun finnishPendingDeletionFromHistoryDeletion() = followPendingDeletionLink(11)

    private fun readStandaloneLink(prefix: String, destination: Int, source: Int = 0) {
        val title = openHistoryTopic(source)[destination]
        val description = "$prefix $title"
        guide().performScrollToNode(hasContentDescription(description))
        compose.onNodeWithText(title, substring = true).assertDoesNotExist()
        activateReaderLink(description, R.array.guide_history_topics, destination)
    }

    @Test fun standaloneQuestionIsOneAction() = readStandaloneLink("Link to the guide topic", 7)
    @Test fun changeRetentionFromRecordingSetup() = readStandaloneLink("Link to the guide topic", 8)
    @Test fun turnOffRecordingFromRecordingSetup() = readStandaloneLink("Link to the guide topic", 9)
    @Test fun changeRetentionBeforeTurningOffRecording() =
        readStandaloneLink("Link to the guide topic", destination = 8, source = 9)
    @Test fun combinedCalendarFromRoutineCalendar() =
        readStandaloneLink("Link to the guide topic", destination = 4, source = 2)

    @Test @Config(qualifiers = "fi-w360dp-h720dp-mdpi")
    fun standaloneFinnishQuestionIsOneAction() = readStandaloneLink("Linkki ohjeeseen", 7)

    @Test @Config(qualifiers = "fi-w360dp-h720dp-mdpi")
    fun finnishChangeRetentionFromRecordingSetup() = readStandaloneLink("Linkki ohjeeseen", 8)

    @Test @Config(qualifiers = "fi-w360dp-h720dp-mdpi")
    fun finnishTurnOffRecordingFromRecordingSetup() = readStandaloneLink("Linkki ohjeeseen", 9)

    @Test @Config(qualifiers = "fi-w360dp-h720dp-mdpi")
    fun finnishChangeRetentionBeforeTurningOffRecording() =
        readStandaloneLink("Linkki ohjeeseen", destination = 8, source = 9)

    @Test @Config(qualifiers = "fi-w360dp-h720dp-mdpi")
    fun finnishCombinedCalendarFromRoutineCalendar() =
        readStandaloneLink("Linkki ohjeeseen", destination = 4, source = 2)

    @Test @Config(qualifiers = "w800dp-h1280dp-mdpi")
    fun tappingTheVisibleLinkStillWorks() {
        launch(1f)
        section(0, false).performClick()
        topic(R.array.guide_steps_topics, 0, false).performClick()
        compose.onNodeWithContentDescription(recording).performTouchInput { click() }
        topic(R.array.guide_history_topics, 0, true)
    }

    private fun followExampleLinkByKeyboard(tabs: Int, targetTopics: Int) {
        launch(1f)
        section(0, false).performClick()
        topic(R.array.guide_steps_topics, 0, false).performClick()
        compose.runOnIdle { assertTrue(input.requestInputMode(InputMode.Keyboard)) }
        topic(R.array.guide_steps_topics, 0, true).performSemanticsAction(SemanticsActions.RequestFocus)
            .assertIsFocused()
        repeat(tabs) { guide().performKeyInput { pressKey(Key.Tab) } }
        guide().performKeyInput { pressKey(Key.Enter) }
        topic(targetTopics, 0, true)
    }

    @Test fun firstTabAfterTheHeadingOpensExampleVisibilityOnEnter() =
        followExampleLinkByKeyboard(1, R.array.guide_preferences_topics)

    @Test fun secondTabAfterTheHeadingOpensRecordingSetupOnEnter() =
        followExampleLinkByKeyboard(2, R.array.guide_history_topics)

    @Test fun linkOpensAnotherSectionAndKeepsTheSourceOpen() =
        followExampleLink(recordingParagraph, recording, R.array.guide_history_topics, 0, R.array.guide_history_1)

    @Test @Config(qualifiers = "fi-w360dp-h720dp-mdpi")
    fun finnishLinkToVisibilitySettings() =
        followExampleLink(visibilityParagraph, examples, R.array.guide_preferences_topics, 0, R.array.guide_preferences_1)

    @Test fun linkToAnEarlierTopicInTheSameSection() {
        launch(1f)
        guide().performScrollToIndex(3)
        section(3, false).performClick()
        guide().performScrollToIndex(6)
        topic(R.array.guide_personal_topics, 2, false).performClick()
        compose.onNodeWithContentDescription("Link to the guide topic Create your own routine from scratch")
            .performClick()
        topic(R.array.guide_personal_topics, 1, true).performClick()
        topic(R.array.guide_personal_topics, 2, true)
    }
}
