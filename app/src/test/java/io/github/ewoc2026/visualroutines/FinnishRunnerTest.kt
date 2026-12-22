package io.github.ewoc2026.visualroutines

import android.view.View
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.util.UUID
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Checks the Finnish step controls against actual progress, including revisits and the last step. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "fi-w360dp-h720dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FinnishRunnerTest {
    @get:Rule val compose = createComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<VisualRoutinesApplication>()
    private val id = UUID.randomUUID().toString()
    private val advance = "Tehty → seuraava askel"
    private val instructions = listOf("Ota takki.", "Ota avain.", "Sulje ovi.", "Kävele pysäkille.")
    private lateinit var host: View

    private fun freshState() = testState(app, app.routineRepository)

    private fun launch(scale: Float, name: String = "Bussi", texts: List<String> = instructions) =
        launchSteps(scale, name, texts.map { RoutineStepContent(it) })

    private fun launchSteps(scale: Float, name: String, steps: List<RoutineStepContent>): VisualRoutinesState {
        app.seedLegacyRoutine(id, name, steps)
        val state = freshState().apply { startRoutine(id) }
        RuntimeEnvironment.setFontScale(scale)
        compose.setContent {
            host = LocalView.current
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                VisualRoutinesApp(state)
            }
        }
        return state
    }

    private fun button(label: String): SemanticsNodeInteraction {
        val action = compose.onNodeWithText(label).assertIsDisplayed().assertHasClickAction()
            .assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(label, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val text = layouts.single()
        assertTrue("$label, lines: ${text.lineCount}", text.lineCount <= if (label == advance) 2 else 1)
        assertTrue(text.multiParagraph.height <= text.size.height + 1f)
        repeat(text.lineCount) { i ->
            assertFalse(text.isLineEllipsized(i))
            assertTrue("$label, line $i", text.getLineLeft(i) >= -1f && text.getLineRight(i) <= text.size.width + 1f)
        }
        return action
    }

    private fun fullyVisible(label: String) {
        val node = compose.onNodeWithText(label).assertIsDisplayed().fetchSemanticsNode()
        assertTrue("$label is clipped: ${node.boundsInRoot} / ${node.size}", node.boundsInRoot.height >= node.size.height - 1f)
    }

    private fun path(scale: Float, shortName: Boolean = false) {
        val name = if (shortName) "Bussi" else "Bussille 100 % – matka kirjastoon ja takaisin pitkän koulupäivän jälkeen"
        val state = launch(scale, name = name)
        val steps = state.routine(id).steps
        val file = JsonRoutineStore.appPrivateFile(app.filesDir)
        val original = file.readBytes()
        val ordinals = listOf("Ensimmäinen", "Toinen", "Kolmas", "Neljäs")
        fun step(number: Int) {
            compose.onNodeWithText("Askel $number / 4").assertIsDisplayed()
                .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
                .assertContentDescriptionEquals("${ordinals[number - 1]} askel neljästä")
            fullyVisible(instructions[number - 1])
            assertEquals(steps[number - 1].id, state.activeSession?.currentStepId)
            assertEquals(state.activeSession, freshState().activeSession)
        }

        step(1)
        button("Edellinen").assertIsNotEnabled()
        compose.onNodeWithText("Tehty").assertDoesNotExist()
        button(advance).performClick()
        step(2)
        button("Ohita").assertContentDescriptionEquals("Ohita tämä askel").performClick()
        step(3)
        button("Edellinen").assertIsEnabled().performClick()
        step(2)
        fullyVisible("Merkitty ohitetuksi")
        assertEquals(StepStatus.SKIPPED, state.activeSession?.statuses?.get(steps[1].id))
        button(advance).performClick()
        step(3)
        button("Edellinen").performClick()
        step(2)
        compose.onNodeWithText("Merkitty ohitetuksi").assertDoesNotExist()
        fullyVisible("Merkitty tehdyksi")
        val corrected = mapOf(steps[0].id to StepStatus.DONE, steps[1].id to StepStatus.DONE)
        assertEquals(corrected, state.activeSession?.statuses)
        button(advance).performClick()
        step(3)
        assertEquals(corrected, state.activeSession?.statuses)
        button(advance).performClick()
        step(4)
        compose.onNodeWithText(advance).assertDoesNotExist()
        button("Tehty").performClick()
        compose.waitForIdle()
        assertEquals(AppScreen.Complete(id), state.screen)
        assertNull(freshState().activeSession)
        assertArrayEquals(original, file.readBytes())
    }

    @Test fun phonePortrait() = path(1f)
    @Test @Config(qualifiers = "fi-w832dp-h384dp-mdpi") fun phoneLandscape() = path(1f)
    @Test @Config(qualifiers = "fi-w800dp-h1280dp-mdpi") fun tabletPortrait() = path(1f)
    @Test @Config(qualifiers = "fi-w1280dp-h800dp-mdpi") fun tabletLandscape() = path(1f)
    @Test fun phoneLarge() = path(2f)
    @Test @Config(qualifiers = "fi-w832dp-h384dp-mdpi") fun phoneLandscapeLarge() = path(2f)
    @Test @Config(qualifiers = "fi-w832dp-h320dp-land-mdpi") fun shortNameLandscapeLarge() = path(2f, true)
    @Test @Config(qualifiers = "fi-w800dp-h1280dp-mdpi") fun tabletLarge() = path(2f)
    @Test @Config(qualifiers = "fi-w1280dp-h800dp-mdpi") fun tabletLandscapeLarge() = path(2f)
    @Test @Config(qualifiers = "fi-w320dp-h640dp-mdpi") fun narrowPhoneLarge() = path(2f)

    private fun longSteps(scale: Float, name: String = "Testi") {
        val words = " Siirrä ensimmäinen pino takaisin hyllylle.".repeat(28)
        // Two separate steps can have identical text, and all three should fill the tablet.
        val texts = listOf("A.$words", "B.$words", "B.$words")
        val state = launch(scale, name, texts)
        val panel = compose.onNodeWithTag("runner-layout-stacked", useUnmergedTree = true)
        fun offset() = panel.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()
        fun beginning(number: Int, mark: String? = null) {
            compose.mainClock.advanceTimeBy(1_500)
            fullyVisible("Askel $number / 3")
            mark?.let(::fullyVisible)
            assertFirstLineVisible(texts[number - 1])
        }
        fun readFurther() {
            val before = offset()
            panel.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 600f) }
            compose.mainClock.advanceTimeBy(1_500)
            assertTrue("The instruction must extend beyond the viewport", offset() > before + 100f)
        }

        beginning(1)
        readFurther()
        button(advance).performClick()
        beginning(2)
        readFurther()
        val reading = offset()
        compose.runOnIdle { state.requestPause() }
        compose.onNodeWithText("Jatka rutiinia").performScrollTo().performClick()
        compose.mainClock.advanceTimeBy(1_500)
        assertEquals("Continuing the same instruction", reading, offset(), 1f)
        button("Ohita").performClick()
        beginning(3)
        readFurther()
        button("Edellinen").performClick()
        beginning(2, "Merkitty ohitetuksi")
        readFurther()
        button("Edellinen").performClick()
        beginning(1, "Merkitty tehdyksi")
    }

    @Test @Config(qualifiers = "fi-w360dp-h800dp-mdpi")
    fun longStepsOnPhone() = longSteps(1f)

    @Test @Config(qualifiers = "fi-w800dp-h1280dp-mdpi")
    fun longStepsOnTablet() = longSteps(1f)

    @Test @Config(qualifiers = "fi-w832dp-h384dp-land-mdpi")
    fun longStepsInLandscapeWithLargeText() = longSteps(2f)

    @Test @Config(qualifiers = "fi-w1280dp-h800dp-land-mdpi")
    fun longStepsWithScrollingHeader() = longSteps(2f, "Järjestä kirjahylly ja palauta kirjat oikeille paikoilleen")

    @Test fun newerReaderNavigationTakesPriorityOverRevealingTheStep() = moveBeforeReveal(reader = true)

    @Test fun newerScrollTakesPriorityOverRevealingTheStep() = moveBeforeReveal(reader = false)

    private fun moveBeforeReveal(reader: Boolean) {
        if (reader) shadowOf(app.getSystemService(AccessibilityManager::class.java)).apply {
            setEnabled(true)
            setTouchExplorationEnabled(true)
        }
        val name = "Valmistaudu kirjastomatkaan pitkän koulupäivän jälkeen. ".repeat(6).trim()
        launch(2f, name)
        fullyVisible(instructions.first())
        val title = compose.onNodeWithText(name)
        val panel = compose.onNodeWithTag("runner-layout-stacked", useUnmergedTree = true)
        fun offset() = panel.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()
        assertTrue(offset() > 0f)
        compose.mainClock.autoAdvance = false
        try {
            compose.onNodeWithText(advance).performClick()
            compose.mainClock.advanceTimeUntil(1_000) {
                compose.onAllNodesWithText("Askel 2 / 4").fetchSemanticsNodes().isNotEmpty()
            }
            val titleId = title.assertIsDisplayed().fetchSemanticsNode().id
            if (reader) {
                compose.runOnIdle {
                    val provider = requireNotNull(host.accessibilityNodeProvider)
                    assertTrue(provider.performAction(titleId, AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null))
                    assertTrue(host.hasReaderFocus(titleId))
                }
            } else {
                panel.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 60f) }
            }
            compose.mainClock.advanceTimeBy(1_500)
            assertEquals(if (reader) 0f else 60f, offset(), 1f)
            if (reader) compose.runOnIdle { assertTrue(host.hasReaderFocus(titleId)) }
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test @Config(qualifiers = "fi-w832dp-h384dp-land-mdpi")
    fun aShortInstructionWithAnImageAlsoStartsAtTheTop() {
        val step = RoutineStepContent(
            "Ota avain.", note = "Ota myös varaston avain naulakosta.",
            image = RoutineStepImage(RoutineImageSource.BUNDLED, "everyday-keys", RoutineImageSemanticRole.INFORMATIVE),
        )
        launchSteps(2f, "Bussi", listOf(step, step))
        val panel = compose.onNodeWithTag("runner-layout-side-by-side", useUnmergedTree = true)
        fun offset() = panel.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()
        compose.onNodeWithText(requireNotNull(step.note)).performScrollTo()
        assertTrue(offset() > 0f)
        button("Ohita").performClick()
        fullyVisible("Askel 2 / 2")
        fullyVisible(step.instruction)
        assertEquals(0f, offset(), 1f)
    }

    @Test @Config(qualifiers = "fi-w800dp-h480dp-land-xxhdpi")
    fun aFittedPictureDoesNotAddASinglePixelOfScroll() {
        // On the SM-X210 a one-pixel scroll after the image sent TalkBack back to the title.
        val density = Density(430f / 160f, 2f)
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides density) {
                RunnerBody(
                    stepPositionText = "Askel 8 / 9",
                    stepStatusText = null,
                    instruction = "Ota avain.",
                    supportingInstruction = null,
                    image = RunnerImagePresentation(painter = ColorPainter(Color.Gray), contentDescription = "Avain"),
                    modifier = with(density) { Modifier.size(1920.toDp(), 422.toDp()) },
                )
            }
        }
        val panel = compose.onNodeWithTag("runner-layout-side-by-side", useUnmergedTree = true).fetchSemanticsNode()
        assertEquals(0f, panel.config[SemanticsProperties.VerticalScrollAxisRange].maxValue(), 0f)
        val picture = compose.onNodeWithTag("runner-step-image", useUnmergedTree = true).fetchSemanticsNode()
        assertEquals(400, picture.size.height)
    }

    @Test @Config(qualifiers = "fi-w713dp-h430dp-land-xhdpi")
    fun aShortWindowShowsTheCompletePictureBesideTheWholeInstruction() =
        illustratedInstruction(fits = true)

    @Test @Config(qualifiers = "fi-w713dp-h333dp-land-xhdpi")
    fun aShorterWindowKeepsTheWholePictureAndAllowsScrollingTheInstruction() =
        illustratedInstruction(fits = false)

    private fun illustratedInstruction(fits: Boolean) {
        val step = RoutineStepContent(
            "Pujota peitto puhtaaseen pussilakanaan.",
            image = RoutineStepImage(
                RoutineImageSource.BUNDLED, "bed-linen-insert-duvet-cover", RoutineImageSemanticRole.INFORMATIVE,
            ),
        )
        launchSteps(2f, "Bussi", listOf(step, step))
        val instruction = compose.onNodeWithText(step.instruction).assertIsDisplayed().fetchSemanticsNode()
        val picture = compose.onNodeWithTag("runner-step-image", useUnmergedTree = true)
            .assertIsDisplayed().fetchSemanticsNode()
        assertTrue(instruction.boundsInRoot.right < picture.boundsInRoot.left)
        assertFirstLineVisible(step.instruction)
        assertEquals(picture.size.height.toFloat(), picture.boundsInRoot.height, 1f)
        assertEquals(picture.size.width.toFloat(), picture.boundsInRoot.width, 1f)
        val column = compose.onNodeWithTag("runner-text-column", useUnmergedTree = true).fetchSemanticsNode()
        assertTrue(column.config[SemanticsProperties.IsTraversalGroup])
        if (!fits) {
            assertTrue(instruction.boundsInRoot.height < instruction.size.height)
            compose.onNodeWithText(step.instruction).performScrollTo()
        }
        fullyVisible(step.instruction)
        button("Ohita").performClick()
        button("Edellinen").performClick()
        fullyVisible("Merkitty ohitetuksi")
        assertFirstLineVisible(step.instruction)
        button(advance).performClick()
        fullyVisible("Askel 2 / 2")
    }

    @Test @Config(qualifiers = "fi-w713dp-h333dp-land-xhdpi")
    fun aNarrowPairKeepsTheNoteReachableAndTextOnlyStepsUseTheFullWidth() {
        val note = "Muista myös varaston avain."
        val step = RoutineStepContent(
            "Ota avain eteisen naulakon vieressä olevasta pienestä puukorista.", note = note,
            image = RoutineStepImage(RoutineImageSource.BUNDLED, "everyday-keys", RoutineImageSemanticRole.INFORMATIVE),
        )
        launchSteps(2f, "Bussi", listOf(step, RoutineStepContent("Sulje ovi.")))
        compose.onNodeWithTag("runner-layout-side-by-side").assertIsDisplayed()
        assertFirstLineVisible(step.instruction)
        compose.onNodeWithText(note).performScrollTo()
        fullyVisible(note)
        button(advance).performClick()
        compose.onNodeWithTag("runner-layout-stacked").assertIsDisplayed()
        compose.onNodeWithTag("runner-step-image", useUnmergedTree = true).assertDoesNotExist()
        fullyVisible("Sulje ovi.")
    }

    @Test @Config(qualifiers = "fi-w832dp-h320dp-land-mdpi")
    fun markedStepKeepsTheBeginningOfALongInstructionVisible() {
        val text = "Ota avain eteisen naulakon vieressä olevasta pienestä puukorista."
        launch(2f, texts = listOf(text, "Sulje ovi."))
        button("Ohita").performClick()
        button("Edellinen").performClick()
        fullyVisible("Askel 1 / 2")
        fullyVisible("Merkitty ohitetuksi")
        assertFirstLineVisible(text)
    }

    private fun assertFirstLineVisible(text: String) {
        val instruction = compose.onNodeWithText(text).assertIsDisplayed()
        val layouts = mutableListOf<TextLayoutResult>()
        instruction.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val node = instruction.fetchSemanticsNode()
        assertTrue(layouts.single().lineCount > 1)
        assertEquals(node.positionInRoot.y, node.boundsInRoot.top, 1f)
        assertTrue(node.boundsInRoot.height >= layouts.single().getLineBottom(0) - 1f)
    }

    @Test fun onlyStepFinishesWithoutPromisingAnotherStep() {
        val state = launch(2f, texts = instructions.take(1))
        compose.onNodeWithText("Askel 1 / 1").assertIsDisplayed()
        compose.onNodeWithText(advance).assertDoesNotExist()
        button("Edellinen").assertIsNotEnabled()
        button("Tehty").performClick()
        compose.waitForIdle()
        assertEquals(AppScreen.Complete(id), state.screen)
        assertNull(freshState().activeSession)
    }
}
