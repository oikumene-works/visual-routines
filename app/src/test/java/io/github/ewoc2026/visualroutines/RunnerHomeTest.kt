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

/** Covers the runner exit, confirmation and Home resume with actual step IDs and marks. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w360dp-h720dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RunnerHomeTest {
    @get:Rule val compose = createComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<VisualRoutinesApplication>()
    private val id = UUID.randomUUID().toString()
    private var dispatcher: OnBackPressedDispatcher? = null

    private fun freshState() = testState(app, app.routineRepository)

    private fun checkPath(scale: Float, finnish: Boolean, long: Boolean = true) {
        val name = if (long) "Bussille 100 % – matka kirjastoon ja takaisin pitkän koulupäivän jälkeen ".repeat(2).trim()
            else "Bussi"
        app.seedLegacyRoutine(id, name, (1..4).map { RoutineStepContent("Instruction $it") })
        val state = freshState().apply {
            startRoutine(id)
            done()
            skip()
            previous()
        }
        val before = requireNotNull(state.activeSession)
        val catalog = JsonRoutineStore.appPrivateFile(app.filesDir)
        val original = catalog.readBytes()
        val home = if (finnish) "Etusivulle" else "Home"
        val title = if (finnish) "Haluatko palata etusivulle?" else "Return to Home?"
        val explanation = if (finnish) "Voit jatkaa myöhemmin tästä askeleesta."
            else "You can continue from this step later."
        val go = if (finnish) "Palaa etusivulle" else "Return to Home"
        val stay = if (finnish) "Jatka rutiinia" else "Continue routine"
        val resume = if (finnish) "Jatka askeleesta 2" else "Continue from step 2"
        RuntimeEnvironment.setFontScale(scale)
        compose.setContent {
            dispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                VisualRoutinesApp(state)
            }
        }

        compose.onNodeWithText("Instruction 2").assertIsDisplayed()
        val heading = compose.onNodeWithText(name)
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        val action = compose.onNodeWithText(home).assertHasClickAction().assertHeightIsAtLeast(48.dp)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        val h = heading.getUnclippedBoundsInRoot()
        val a = action.getUnclippedBoundsInRoot()
        if (long) {
            assertTrue("$h, $a", h.bottom <= a.top && a.left > h.left && a.right >= h.right)
            action.performScrollTo()
        } else {
            assertTrue("$h, $a", h.right < a.left && h.top < a.bottom && h.bottom > a.top)
        }
        action.assertIsDisplayed()
        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(home, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        val layout = results.single()
        assertEquals(1, layout.lineCount)
        assertFalse(layout.isLineEllipsized(0))
        assertTrue(layout.getLineRight(0) <= layout.size.width + 1f)

        fun confirmation() {
            compose.onNode(isDialog()).assertIsDisplayed()
            compose.onNodeWithText(title).assertIsDisplayed()
                .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
            compose.onNodeWithText(explanation).performScrollTo().assertIsDisplayed()
            for (label in listOf(stay, go)) {
                compose.onNodeWithText(label).performScrollTo().assertIsDisplayed()
                    .assertHasClickAction().assertHeightIsAtLeast(48.dp)
            }
            assertEquals(before, freshState().activeSession)
        }

        action.performClick()
        confirmation()
        compose.onNodeWithText(stay).performScrollTo().performClick()
        compose.onNode(isDialog()).assertDoesNotExist()
        assertEquals(AppScreen.Runner, state.screen)
        assertEquals(before, state.activeSession)
        compose.onNodeWithText("Instruction 2").assertIsDisplayed()
        compose.runOnIdle { requireNotNull(dispatcher).onBackPressed() }
        confirmation()
        compose.onNodeWithText(go).performScrollTo().performClick()
        compose.onNodeWithText(resume).performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithText("Instruction 2").assertIsDisplayed()
        assertEquals(AppScreen.Runner, state.screen)
        assertEquals(before, state.activeSession)
        assertEquals(before, freshState().activeSession)
        assertEquals(setOf(StepStatus.DONE, StepStatus.SKIPPED), before.statuses.values.toSet())
        assertArrayEquals(original, catalog.readBytes())
    }

    @Test fun phonePortrait() = checkPath(1f, false)
    @Test @Config(qualifiers = "w832dp-h384dp-mdpi") fun phoneLandscape() = checkPath(1f, false)
    @Test @Config(qualifiers = "w800dp-h1280dp-mdpi") fun tabletPortrait() = checkPath(1f, false)
    @Test @Config(qualifiers = "w1280dp-h800dp-mdpi") fun tabletLandscape() = checkPath(1f, false)
    @Test @Config(qualifiers = "fi-w360dp-h720dp-mdpi") fun phoneLarge() = checkPath(2f, true)
    @Test @Config(qualifiers = "fi-w832dp-h384dp-mdpi") fun phoneLandscapeLarge() = checkPath(2f, true)
    @Test @Config(qualifiers = "fi-w800dp-h1280dp-mdpi") fun tabletLarge() = checkPath(2f, true)
    @Test @Config(qualifiers = "fi-w1280dp-h800dp-mdpi") fun tabletLandscapeLarge() = checkPath(2f, true)
    @Test @Config(qualifiers = "fi-w320dp-h640dp-mdpi") fun narrowPhoneLarge() = checkPath(2f, true)
    @Test @Config(qualifiers = "fi-w360dp-h720dp-mdpi") fun shortNameLarge() = checkPath(2f, true, false)
    @Test fun shortName() = checkPath(1f, false, false)
}
