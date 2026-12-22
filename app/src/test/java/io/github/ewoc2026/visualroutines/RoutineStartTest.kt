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

/** Checks the preview separately from the point at which the app saves a new run. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "fi-w360dp-h720dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RoutineStartTest {
    @get:Rule val compose = createComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<VisualRoutinesApplication>()
    private val id = UUID.randomUUID().toString()
    private val instructions = listOf("Ota takki.", "Ota avain.", "Sulje ovi.", "Kävele pysäkille.")
    private var dispatcher: OnBackPressedDispatcher? = null

    private fun freshState() = testState(app, app.routineRepository)

    private fun show(state: VisualRoutinesState, scale: Float) {
        RuntimeEnvironment.setFontScale(scale)
        compose.setContent {
            dispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                VisualRoutinesApp(state)
            }
        }
    }

    private fun checkText(label: String) {
        val layouts = mutableListOf<TextLayoutResult>()
        val node = compose.onNodeWithText(label, useUnmergedTree = true)
        node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val text = layouts.single()
        assertTrue("Clipped height: $label", text.multiParagraph.height <= text.size.height + 1f)
        repeat(text.lineCount) { i ->
            assertFalse(text.isLineEllipsized(i))
            assertTrue("$label, line $i", text.getLineLeft(i) >= -1f && text.getLineRight(i) <= text.size.width + 1f)
        }
        node.performScrollTo().assertIsDisplayed()
    }

    private fun checkStart(
        scale: Float,
        single: Boolean = false,
        english: Boolean = false,
        extraLong: Boolean = false,
    ) {
        val name = when {
            single -> "Bussille"
            extraLong -> "Bussille ja kirjastoon – " + "kävely koulun kautta pysäkille ja takaisin ".repeat(4).trim()
            else -> "Bussille 100 % – matka kirjastoon ja takaisin pitkän koulupäivän jälkeen"
        }
        val guidance = if (english) "You will see one step at a time." else "Näet yhden askeleen kerrallaan."
        val count = if (english) "4 steps" else if (single) "1 askel" else "4 askelta"
        val note = if (english) {
            "You can pause and continue from the same step later."
        } else {
            "Voit keskeyttää rutiinin ja jatkaa myöhemmin samasta askeleesta."
        }
        val start = if (english) "Start" else "Aloita"
        val back = if (english) "Back" else "Takaisin"
        val steps = instructions.take(if (single) 1 else 4)
        app.seedLegacyRoutine(id, name, steps.map { RoutineStepContent(it) })
        val catalog = JsonRoutineStore.appPrivateFile(app.filesDir)
        val original = catalog.readBytes()
        val state = freshState()
        show(state, scale)

        fun open() {
            compose.onNode(hasText(name) and hasText(count)).performScrollTo().performClick()
            compose.onNodeWithText(name).assertIsDisplayed()
                .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.TraversalIndex, 0f))
            assertEquals(AppScreen.RoutineStart(id), state.screen)
            assertNull(state.activeSession)
            assertNull(freshState().activeSession)
        }
        open()
        val labels = listOf(name, guidance, count, note, start)
        val bounds = labels.map { compose.onNodeWithText(it).getUnclippedBoundsInRoot() }
        assertTrue(bounds.zipWithNext().all { (first, next) -> first.bottom <= next.top })
        val button = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)
        compose.onNodeWithContentDescription(back).assertIsDisplayed().assert(button)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.TraversalIndex, 1f))
            .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).performClick()
        compose.waitForIdle()
        assertEquals(AppScreen.Home, state.screen)
        assertNull(freshState().activeSession)

        open()
        labels.forEach { checkText(it) }
        compose.runOnIdle { requireNotNull(dispatcher).onBackPressed() }
        assertEquals(AppScreen.Home, state.screen)
        assertNull(freshState().activeSession)

        open()
        compose.onNodeWithText(start).performScrollTo().assertIsDisplayed().assert(button)
            .assertHeightIsAtLeast(48.dp).performClick()
        compose.onNodeWithText(instructions.first()).assertIsDisplayed()
        assertEquals(AppScreen.Runner, state.screen)
        val session = requireNotNull(state.activeSession)
        assertEquals(id, session.routineId)
        assertEquals(state.routine(id).steps.first().id, session.currentStepId)
        assertTrue(session.statuses.isEmpty())
        assertEquals(session, freshState().activeSession)
        assertArrayEquals(original, catalog.readBytes())
    }

    @Test fun phonePortrait() = checkStart(1f, single = true)
    @Test @Config(qualifiers = "fi-w832dp-h384dp-land-mdpi") fun phoneLandscape() = checkStart(1f)
    @Test @Config(qualifiers = "fi-w800dp-h1280dp-mdpi") fun tabletPortrait() = checkStart(1f)
    @Test @Config(qualifiers = "fi-w1280dp-h800dp-land-mdpi") fun tabletLandscape() = checkStart(1f)
    @Test fun phoneLarge() = checkStart(2f)
    @Test @Config(qualifiers = "fi-w832dp-h320dp-land-mdpi") fun shortLandscapeLarge() = checkStart(2f)
    @Test @Config(qualifiers = "fi-w800dp-h1280dp-mdpi") fun tabletLarge() = checkStart(2f)
    @Test @Config(qualifiers = "fi-w1280dp-h800dp-land-mdpi") fun tabletLandscapeLarge() = checkStart(2f)
    @Test @Config(qualifiers = "fi-w320dp-h640dp-mdpi") fun narrowPhoneLarge() = checkStart(2f)
    @Test @Config(qualifiers = "fi-w640dp-h320dp-land-mdpi") fun tallHeading() = checkStart(2f, extraLong = true)
    @Test @Config(qualifiers = "en-w360dp-h720dp-mdpi") fun english() = checkStart(2f, english = true)

    @Test fun backingOutPreservesAnotherRun() {
        app.routineRepository.createRoutine(id, "Bussille", instructions.map { RoutineStepContent(it) })
        val other = UUID.randomUUID().toString()
        app.routineRepository.createRoutine(other, "Tauko", listOf(RoutineStepContent("Istu.")))
        val state = freshState().apply {
            startRoutine(id)
            done()
            backHome()
        }
        val before = requireNotNull(freshState().activeSession)
        show(state, 1f)
        compose.onNodeWithText("Tauko").performScrollTo().performClick()
        compose.onNodeWithText("Aloita").assertExists()
        compose.onNodeWithContentDescription("Takaisin").performClick()
        compose.waitForIdle()
        assertEquals(AppScreen.Home, state.screen)
        assertEquals(before, state.activeSession)
        assertEquals(before, freshState().activeSession)
    }

    @Test fun sharedCardCounts() {
        app.routineRepository.createRoutine(id, "Bussille", instructions.map { RoutineStepContent(it) })
        app.routineRepository.createRoutine(UUID.randomUUID().toString(), "Tauko", listOf(RoutineStepContent("Istu.")))
        val state = freshState().apply { openManageRoutines() }
        show(state, 1f)
        fun checkCounts() {
            listOf("1 askel", "4 askelta").forEach { compose.onNodeWithText(it).performScrollTo().assertIsDisplayed() }
        }
        checkCounts()
        compose.runOnIdle { state.openReorderRoutines() }
        assertEquals(AppScreen.ReorderRoutines, state.screen)
        checkCounts()
        compose.runOnIdle { state.openCopyChooser() }
        compose.onNodeWithText("Esimerkkirutiinit").performClick()
        val example = state.exampleRoutines.first()
        compose.onNode(hasText(example.name) and hasText("${example.steps.size} askelta"))
            .performScrollTo().assertIsDisplayed()
    }
}
