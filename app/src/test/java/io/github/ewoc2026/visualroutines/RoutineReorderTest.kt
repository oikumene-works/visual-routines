package io.github.ewoc2026.visualroutines

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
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

/** Checks the actual ordering controls against the order read from the routine document. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "fi-w360dp-h720dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RoutineReorderTest {
    @get:Rule val compose = createComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<VisualRoutinesApplication>()
    private val backend = RecordingAtomicDocumentBackend()
    private val store = JsonRoutineStore(AtomicDocumentIo(backend), "routine order test")
    private val repository = JsonRoutineRepository(
        store, resourceExamples(),
    )
    private val longName = "Bussille 100 % – matka kirjastoon ja takaisin pitkän koulupäivän jälkeen"
    private val names = listOf("Aamu", "Bussille", "Ilta")
    private val steps = listOf(RoutineStepContent("Ota takki."), RoutineStepContent("Ota avain."))
    private val title = "Muuta rutiinien järjestystä"

    private fun freshState(repo: RoutineRepository = repository) =
        testState(app, repo)

    private fun seed(items: List<String>) {
        items.forEach { store.seedLegacyRoutine(UUID.randomUUID().toString(), it, steps) }
    }

    private fun launch(items: List<String>, scale: Float = 1f, english: Boolean = false): VisualRoutinesState {
        seed(items)
        val state = freshState().apply {
            startRoutine(routines.first().id)
            done()
            confirmPause()
            openManageRoutines()
        }
        RuntimeEnvironment.setFontScale(scale)
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                VisualRoutinesApp(state)
            }
        }
        val label = if (english) "Reorder routines" else title
        compose.onNodeWithContentDescription(label).assertIsDisplayed().performClick()
        val heading = compose.onNodeWithText(label).assertIsDisplayed()
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        checkText(heading)
        assertEquals(AppScreen.ReorderRoutines, state.screen)
        return state
    }

    private fun checkText(node: SemanticsNodeInteraction) {
        val layouts = mutableListOf<TextLayoutResult>()
        node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val layout = layouts.single()
        assertTrue(layout.multiParagraph.height <= layout.size.height + 1f)
        repeat(layout.lineCount) { i ->
            assertFalse(layout.isLineEllipsized(i))
            assertTrue(layout.getLineLeft(i) >= -1f && layout.getLineRight(i) <= layout.size.width + 1f)
        }
    }

    private fun arrow(name: String, up: Boolean, english: Boolean = false): SemanticsNodeInteraction {
        val label = if (english) {
            if (up) "Move $name up" else "Move $name down"
        } else {
            if (up) "Siirrä rutiinia ”$name” ylemmäs" else "Siirrä rutiinia ”$name” alemmas"
        }
        return compose.onNodeWithContentDescription(label).performScrollTo().assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.TraversalIndex, if (up) 2f else 3f))
            .assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
    }

    private fun result(message: String): Int {
        val node = compose.onNodeWithText(message).assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
        checkText(node)
        return node.fetchSemanticsNode().id
    }

    private fun order(state: VisualRoutinesState) =
        state.routines.filter { it.id in state.userRoutineIds }.map(Routine::name)

    private fun checkMoves(scale: Float, english: Boolean = false) {
        val prefix = (1..10).map { "Rutiini $it" }
        val items = prefix + listOf("Aamu", longName)
        val state = launch(items, scale, english)
        val progress = requireNotNull(state.activeSession)
        val up = if (english) "$longName moved up." else "Rutiini ”$longName” siirrettiin ylemmäs."
        val down = if (english) "$longName moved down." else "Rutiini ”$longName” siirrettiin alemmas."
        arrow(items.first(), true, english).assertIsNotEnabled()
        arrow(longName, false, english).assertIsNotEnabled()
        checkText(compose.onNodeWithText(longName))
        arrow(longName, true, english).assertIsEnabled().performClick()
        result(up)
        assertEquals(prefix + listOf(longName, "Aamu"), order(freshState()))
        val name = compose.onNodeWithText(longName).getUnclippedBoundsInRoot()
        val message = compose.onNodeWithText(up).getUnclippedBoundsInRoot()
        val next = compose.onNodeWithText("Aamu").getUnclippedBoundsInRoot()
        assertTrue(name.bottom <= message.top && message.bottom <= next.top)

        arrow(longName, false, english).assertIsEnabled().performClick()
        result(down)
        compose.onNodeWithText(up).assertDoesNotExist()
        arrow(longName, false, english).assertIsNotEnabled()
        assertEquals(items, order(state))
        assertEquals(items, order(freshState()))
        assertEquals(progress, freshState().activeSession)
        val back = if (english) "Back" else "Takaisin"
        compose.onNodeWithContentDescription(back).performClick()
        assertEquals(AppScreen.ManageRoutines, state.screen)
        compose.onNodeWithContentDescription(back).performClick()
        assertEquals(AppScreen.Home, state.screen)
    }

    @Test fun phonePortrait() = checkMoves(1f)
    @Test @Config(qualifiers = "fi-w832dp-h384dp-land-mdpi") fun phoneLandscape() = checkMoves(1f)
    @Test @Config(qualifiers = "fi-w800dp-h1280dp-mdpi") fun tabletPortrait() = checkMoves(1f)
    @Test @Config(qualifiers = "fi-w1280dp-h800dp-land-mdpi") fun tabletLandscape() = checkMoves(1f)
    @Test @Config(qualifiers = "fi-w320dp-h640dp-mdpi") fun narrowPhoneLarge() = checkMoves(2f)
    @Test @Config(qualifiers = "fi-w640dp-h320dp-land-mdpi") fun shortLandscapeLarge() = checkMoves(2f)
    @Test @Config(qualifiers = "fi-w800dp-h1280dp-mdpi") fun tabletLarge() = checkMoves(2f)
    @Test @Config(qualifiers = "fi-w1280dp-h800dp-land-mdpi") fun tabletLandscapeLarge() = checkMoves(2f)
    @Test @Config(qualifiers = "en-w360dp-h720dp-mdpi") fun english() = checkMoves(2f, english = true)

    @Test fun repeatedFailureReplacesSuccessAndRetrySavesOnlyOneMove() {
        val state = launch(names, 2f)
        val name = names[1]
        val success = "Rutiini ”Bussille” siirrettiin ylemmäs."
        val failure = "Sovellus ei pystynyt tallentamaan uutta järjestystä. Voit yrittää siirtoa uudelleen."
        arrow(name, true).performClick()
        result(success)
        val before = backend.readFully()
        backend.failSync = true
        arrow(name, false).performClick()
        val first = result(failure)
        compose.onNodeWithText(success).assertDoesNotExist()
        compose.onNodeWithText("Rutiini ”Bussille” siirrettiin alemmas.").assertDoesNotExist()
        assertFalse(requireNotNull(state.userRoutineLoadError).mayHaveCommitted)
        arrow(name, false).performClick()
        assertNotEquals(first, result(failure))
        assertArrayEquals(before, backend.readFully())
        assertEquals(listOf(name, names[0], names[2]), order(state))
        backend.failSync = false
        arrow(name, false).performClick()
        result("Rutiini ”Bussille” siirrettiin alemmas.")
        compose.onNodeWithText(failure).assertDoesNotExist()
        assertEquals(names, order(freshState()))
        assertNull(state.userRoutineLoadError)
    }

    @Test fun unconfirmedCommitCanBeRetriedWithoutMovingTwice() {
        val state = launch(names, 2f)
        val message = "Tallennusta ei voitu varmistaa. Näet aiemman järjestyksen. Voit yrittää samaa siirtoa uudelleen."
        val success = "Rutiini ”Ilta” siirrettiin ylemmäs."
        backend.readFailuresAfterCommit = 2
        arrow("Ilta", true).performClick()
        result(message)
        compose.onNodeWithText(success).assertDoesNotExist()
        assertTrue(requireNotNull(state.userRoutineLoadError).mayHaveCommitted)
        assertEquals(names, order(state))
        val saved = listOf("Aamu", "Ilta", "Bussille")
        assertEquals(saved, order(freshState()))
        val writes = backend.startWriteCount
        arrow("Ilta", true).performClick()
        result(success)
        assertEquals(writes, backend.startWriteCount)
        assertEquals(saved, order(state))
        assertEquals(saved, order(freshState()))
    }

    @Test fun successfulReconciliationConfirmsTheMove() {
        val state = launch(names)
        backend.readFailuresAfterCommit = 1
        arrow("Aamu", false).performClick()
        result("Rutiini ”Aamu” siirrettiin alemmas.")
        assertEquals(listOf("Bussille", "Aamu", "Ilta"), order(state))
        assertEquals(order(state), order(freshState()))
        assertNull(state.userRoutineLoadError)
    }

    @Test fun guardsAndAnUnchangedCatalogCannotReportSuccess() {
        seed(names)
        val state = freshState(object : RoutineRepository by repository {
            override fun reorderUserRoutines(routineIds: List<String>) = loadCatalog()
        })
        val first = state.routines.first().id
        assertEquals(RoutineMoveResult.Ignored, state.moveUserRoutine(first, -1))
        assertEquals(RoutineMoveResult.Ignored, state.moveUserRoutine(first, 0))
        assertEquals(RoutineMoveResult.Ignored, state.moveUserRoutine("missing", 1))
        assertEquals(RoutineMoveResult.Unconfirmed, state.moveUserRoutine(first, 1))
        state.updateAllowRoutineEditing(false)
        assertEquals(RoutineMoveResult.Ignored, state.moveUserRoutine(first, 1))
        assertEquals(names, order(state))
    }
}
