package io.github.ewoc2026.visualroutines

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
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
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Instructions name the Home action without creating a second discard button. */
internal fun SemanticsNodeInteraction.assertDiscardGuidance(label: String) {
    val text = assertHasNoClickAction().fetchSemanticsNode().config[SemanticsProperties.Text].single()
    val emphasis = text.spanStyles.single()
    assertEquals(FontWeight.Bold, emphasis.item.fontWeight)
    assertEquals(label, text.text.substring(emphasis.start, emphasis.end))
}

/** Exercises the Home actions with real saved progress and a personal routine. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w360dp-h720dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeResumeDiscardTest {
    @get:Rule val compose = createComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<VisualRoutinesApplication>()
    private val id = UUID.randomUUID().toString()
    private val name = "Bussille 100 % – matka kirjastoon ja takaisin pitkän koulupäivän jälkeen"
    private val catalog get() = JsonRoutineStore.appPrivateFile(app.filesDir)

    private fun freshState() = testState(app, app.routineRepository)

    private fun launch(scale: Float = 1f, step: Int = 2): VisualRoutinesState {
        val steps = (1..12).map { RoutineStepContent("Instruction $it") }
        app.seedLegacyRoutine(id, name, steps)
        freshState().apply {
            startRoutine(id)
            done()
            skip()
            // The cursor can be behind the last mark. Counting marked steps gives the wrong answer.
            if (step < 3) repeat(3 - step) { previous() } else repeat(step - 3) { done() }
            confirmPause()
        }
        val state = freshState()
        RuntimeEnvironment.setFontScale(scale)
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                VisualRoutinesApp(state)
            }
        }
        return state
    }

    private fun action(label: String, dialog: Boolean = false): SemanticsNodeInteraction {
        val condition = if (dialog) hasAnyAncestor(isDialog()) else !hasAnyAncestor(isDialog())
        return compose.onNode(hasText(label) and condition).performScrollTo().assertIsDisplayed()
            .assertHasClickAction().assertHeightIsAtLeast(48.dp)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
    }

    private fun checkText(label: String, dialog: Boolean = true) {
        val layouts = mutableListOf<TextLayoutResult>()
        val condition = if (dialog) hasAnyAncestor(isDialog()) else !hasAnyAncestor(isDialog())
        compose.onNode(hasText(label) and condition, useUnmergedTree = true)
            .performScrollTo().assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val layout = layouts.single()
        assertTrue(layout.multiParagraph.height <= layout.size.height + 1f)
        repeat(layout.lineCount) { line ->
            assertFalse(layout.isLineEllipsized(line))
            assertTrue(layout.getLineLeft(line) >= -1f)
            assertTrue("$label, line $line", layout.getLineRight(line) <= layout.size.width + 1f)
        }
    }

    private fun checkLayout(scale: Float, finnish: Boolean) {
        val state = launch(scale)
        val before = requireNotNull(state.activeSession)
        val original = catalog.readBytes()
        val progress = if (finnish) {
            "Keskeneräinen suoritus, $name. Toinen askel kahdestatoista"
        } else "Paused routine, $name. Step 2 of 12"
        val visible = if (finnish) "$name – Askel 2 / 12" else "$name - Step 2 of 12"
        val resume = if (finnish) "Jatka askeleesta 2" else "Continue from step 2"
        val discard = if (finnish) "Poista keskeneräinen suoritus" else "Discard unfinished run"
        val question = if (finnish) "Poistetaanko keskeneräinen suoritus?" else "Discard this unfinished run?"
        val explanation = if (finnish) {
            "Tämän kerran askelmerkinnät poistuvat. Ensi kerralla aloitat askeleesta 1."
        } else {
            "This clears the step marks for this run. Next time you’ll start at step 1."
        }
        val keep = if (finnish) "Älä poista" else "Keep progress"

        compose.onNodeWithContentDescription(progress).performScrollTo().assertIsDisplayed()
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        checkText(visible, dialog = false)
        checkText(resume, dialog = false)
        checkText(discard, dialog = false)
        action(resume)
        action(discard).assertContentDescriptionEquals("$name. $discard").performClick()
        compose.onNode(isDialog()).assertIsDisplayed()
        val title = compose.onNodeWithText(question).assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        val nameBounds = compose.onNodeWithText(name).getUnclippedBoundsInRoot()
        assertTrue(nameBounds.bottom <= title.getUnclippedBoundsInRoot().top)
        listOf(name, question, explanation, keep, discard).forEach { checkText(it) }
        action(discard, dialog = true)
        action(keep, dialog = true).performClick()
        compose.onNode(isDialog()).assertDoesNotExist()
        assertEquals(AppScreen.Home, state.screen)
        assertEquals(before, state.activeSession)
        assertEquals(before, freshState().activeSession)
        assertEquals(setOf(StepStatus.DONE, StepStatus.SKIPPED), before.statuses.values.toSet())
        assertArrayEquals(original, catalog.readBytes())
        action(resume).performClick()
        compose.onNodeWithText("Instruction 2").assertIsDisplayed()
        assertEquals(AppScreen.Runner, state.screen)
        assertEquals(before, state.activeSession)
    }

    @Test fun phonePortrait() = checkLayout(1f, false)
    @Test @Config(qualifiers = "w832dp-h384dp-mdpi") fun phoneLandscape() = checkLayout(1f, false)
    @Test @Config(qualifiers = "w800dp-h1280dp-mdpi") fun tabletPortrait() = checkLayout(1f, false)
    @Test @Config(qualifiers = "w1280dp-h800dp-mdpi") fun tabletLandscape() = checkLayout(1f, false)
    @Test @Config(qualifiers = "fi-w360dp-h720dp-mdpi") fun phoneLarge() = checkLayout(2f, true)
    @Test @Config(qualifiers = "fi-w832dp-h384dp-mdpi") fun phoneLandscapeLarge() = checkLayout(2f, true)
    @Test @Config(qualifiers = "fi-w800dp-h1280dp-mdpi") fun tabletLarge() = checkLayout(2f, true)
    @Test @Config(qualifiers = "fi-w1280dp-h800dp-mdpi") fun tabletLandscapeLarge() = checkLayout(2f, true)
    @Test @Config(qualifiers = "fi-w320dp-h640dp-mdpi") fun narrowPhoneLarge() = checkLayout(2f, true)

    @Test @Config(qualifiers = "fi-w360dp-h720dp-mdpi")
    fun pausedExampleHasOneSpokenHeadingAndKeepsTheVisibleStepNumber() {
        freshState().apply {
            startRoutine("change-bed-linen")
            done()
            confirmPause()
        }
        val state = freshState()
        compose.setContent { VisualRoutinesApp(state) }

        val heading = "Keskeneräinen suoritus, Liinavaatteiden vaihto. Toinen askel yhdeksästä"
        val visible = "Liinavaatteiden vaihto – Askel 2 / 9"
        compose.onNodeWithText(heading).performScrollTo().assertIsDisplayed()
            .assertTextEquals(heading)
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        compose.onNodeWithText(visible).assertDoesNotExist()
        checkText(visible, dialog = false)
        action("Jatka askeleesta 2")
    }

    @Test @Config(qualifiers = "fi-w360dp-h720dp-mdpi")
    fun discardingRemovesOnlyTheRunAndTheNextRunStartsUnmarkedAtStepOne() {
        val state = launch(2f, step = 12)
        val saved = state.activeSession
        val original = catalog.readBytes()
        action("Jatka askeleesta 12")
        action("Poista keskeneräinen suoritus").performClick()
        assertEquals(saved, freshState().activeSession)
        action("Poista keskeneräinen suoritus", dialog = true).performClick()
        compose.onNode(isDialog()).assertDoesNotExist()
        assertEquals(AppScreen.Home, state.screen)
        compose.onNodeWithText("Jatka askeleesta 12").assertDoesNotExist()
        compose.onNodeWithText(name).performScrollTo().assertIsDisplayed()
        assertNull(state.activeSession)
        assertNull(freshState().activeSession)
        assertArrayEquals(original, catalog.readBytes())
        compose.runOnIdle { state.startRoutine(id) }
        compose.onNodeWithText("Instruction 1").assertIsDisplayed()
        val restarted = requireNotNull(freshState().activeSession)
        assertEquals(state.routine(id).steps.first().id, restarted.currentStepId)
        assertTrue(restarted.statuses.isEmpty())
    }

    @Test fun resumingTheFirstStepPreservesLaterMarks() {
        val state = launch(step = 1)
        val before = requireNotNull(state.activeSession)
        assertEquals(2, before.statuses.size)
        action("Continue from step 1").performClick()
        compose.onNodeWithText("Instruction 1").assertIsDisplayed()
        assertEquals(before, state.activeSession)
        assertEquals(before, freshState().activeSession)
    }

    private fun checkPausedRoutineHint(scale: Float) {
        val state = launch(scale)
        val saved = requireNotNull(state.activeSession)
        val discard = "Discard unfinished run"
        val hint = "Before you can edit or delete this routine, finish the current run or select " +
            "$discard on the Home screen."
        compose.onNodeWithContentDescription("Manage routines").performClick()
        checkText(hint, dialog = false)
        compose.onNodeWithText(hint).assertDiscardGuidance(discard)
        compose.onNodeWithContentDescription("Edit $name").assertDoesNotExist()
        compose.onNodeWithContentDescription("Delete $name").assertDoesNotExist()
        compose.onNodeWithContentDescription("Back").performClick()
        action(discard).performClick()
        compose.onNodeWithText("Discard this unfinished run?").assertIsDisplayed()
        action("Keep progress", dialog = true).performClick()
        assertEquals(saved, freshState().activeSession)
    }

    @Test fun editingHintPointsToTheActualHomeActionWithoutClearingProgress() = checkPausedRoutineHint(1f)
    @Test @Config(qualifiers = "w320dp-h640dp-mdpi") fun phonePortraitHintLarge() = checkPausedRoutineHint(2f)
    @Test @Config(qualifiers = "w640dp-h320dp-land-mdpi") fun phoneLandscapeHintLarge() = checkPausedRoutineHint(2f)
    @Test @Config(qualifiers = "w800dp-h1280dp-mdpi") fun tabletPortraitHintLarge() = checkPausedRoutineHint(2f)
    @Test @Config(qualifiers = "w1280dp-h800dp-land-mdpi") fun tabletLandscapeHint() = checkPausedRoutineHint(1f)
}
