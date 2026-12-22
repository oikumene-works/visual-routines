package io.github.ewoc2026.visualroutines

import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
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
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Checks real finishes, including a skipped last step, and every way out of the result. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "fi-w360dp-h720dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RoutineFinishTest {
    @get:Rule val compose = createComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<VisualRoutinesApplication>()
    private val id = UUID.randomUUID().toString()
    private var dispatcher: OnBackPressedDispatcher? = null

    private fun freshState() = testState(app, app.routineRepository)

    private fun checkText(label: String) {
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(label, useUnmergedTree = true)
            .performScrollTo().assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val text = layouts.single()
        assertTrue(text.multiParagraph.height <= text.size.height + 1f)
        repeat(text.lineCount) { i ->
            assertFalse(text.isLineEllipsized(i))
            assertTrue("$label, line $i", text.getLineLeft(i) >= -1f && text.getLineRight(i) <= text.size.width + 1f)
        }
    }

    private fun checkFinish(scale: Float, english: Boolean = false, back: Boolean = false) {
        val name = "Bussille 100 % – matka kirjastoon ja takaisin pitkän koulupäivän jälkeen"
        val status = if (english) "Routine finished" else "Rutiini päättyi"
        val home = if (english) "Return to routine list" else "Palaa etusivulle"
        val again = if (english) "Repeat this routine" else "Tee tämä rutiini uudelleen"
        val done = if (english) "Done" else "Tehty"
        val skip = if (english) "Skip" else "Ohita"
        val instructions = listOf("Ota takki.", "Ota avain.", "Sulje ovi.")
        app.seedLegacyRoutine(id, name, instructions.map { RoutineStepContent(it) })
        val catalog = JsonRoutineStore.appPrivateFile(app.filesDir)
        val original = catalog.readBytes()
        val state = freshState().apply {
            startRoutine(id)
            done()
            skip()
        }
        val routine = state.routine(id)
        val marks = requireNotNull(freshState().activeSession).statuses
        assertEquals(setOf(StepStatus.DONE, StepStatus.SKIPPED), marks.values.toSet())
        RuntimeEnvironment.setFontScale(scale)
        compose.setContent {
            dispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                VisualRoutinesApp(state)
            }
        }

        compose.onNodeWithText(done).performClick()
        val title = compose.onNodeWithText(name)
            .assertIsDisplayed().assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        val bounds = listOf(title, compose.onNodeWithText(status), compose.onNodeWithText(home),
            compose.onNodeWithText(again)).map { it.getUnclippedBoundsInRoot() }
        assertTrue(bounds.zipWithNext().all { (first, next) -> first.bottom <= next.top })
        assertEquals(AppScreen.Complete(id), state.screen)
        assertNull(state.activeSession)
        assertNull(freshState().activeSession)
        listOf(name, status, home, again).forEach { checkText(it) }
        for (label in listOf(home, again)) {
            compose.onNodeWithText(label).performScrollTo().assertIsDisplayed()
                .assertHasClickAction().assertHeightIsAtLeast(48.dp)
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        }

        compose.onNodeWithText(again).performClick()
        compose.onNodeWithText(instructions.first()).assertIsDisplayed()
        assertEquals(AppScreen.Runner, state.screen)
        val restarted = requireNotNull(state.activeSession)
        assertEquals(id, restarted.routineId)
        assertEquals(routine.steps.first().id, restarted.currentStepId)
        assertTrue(restarted.statuses.isEmpty())
        assertEquals(restarted, freshState().activeSession)

        repeat(instructions.size) { compose.onNodeWithText(skip).performClick() }
        compose.onNodeWithText(name).assertIsDisplayed()
        compose.onNodeWithText(status).performScrollTo().assertIsDisplayed()
        if (back) {
            compose.runOnIdle { requireNotNull(dispatcher).onBackPressed() }
        } else {
            compose.onNodeWithText(home).performScrollTo().performClick()
        }
        compose.onNodeWithText(status).assertDoesNotExist()
        assertEquals(AppScreen.Home, state.screen)
        assertNull(state.activeSession)
        assertNull(freshState().activeSession)
        assertArrayEquals(original, catalog.readBytes())
    }

    @Test fun phonePortrait() = checkFinish(1f)
    @Test @Config(qualifiers = "fi-w832dp-h384dp-land-mdpi") fun phoneLandscape() = checkFinish(1f, back = true)
    @Test @Config(qualifiers = "fi-w800dp-h1280dp-mdpi") fun tabletPortrait() = checkFinish(1f)
    @Test @Config(qualifiers = "fi-w1280dp-h800dp-land-mdpi") fun tabletLandscape() = checkFinish(1f)
    @Test fun phoneLarge() = checkFinish(2f, back = true)
    @Test @Config(qualifiers = "fi-w832dp-h320dp-land-mdpi") fun shortLandscapeLarge() = checkFinish(2f)
    @Test @Config(qualifiers = "fi-w800dp-h1280dp-mdpi") fun tabletLarge() = checkFinish(2f)
    @Test @Config(qualifiers = "fi-w1280dp-h800dp-land-mdpi") fun tabletLandscapeLarge() = checkFinish(2f)
    @Test @Config(qualifiers = "fi-w320dp-h640dp-mdpi") fun narrowPhoneLarge() = checkFinish(2f)
    @Test @Config(qualifiers = "en-w360dp-h720dp-mdpi") fun english() = checkFinish(2f, english = true)
}
