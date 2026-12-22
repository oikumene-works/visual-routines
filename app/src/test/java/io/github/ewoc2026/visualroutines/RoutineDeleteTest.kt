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
import java.io.File
import java.util.UUID
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Drives the management dialog against an actual routine document with controllable write and read failures. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "fi-w360dp-h720dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RoutineDeleteTest {
    @get:Rule val compose = createComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<VisualRoutinesApplication>()
    private val backend = RecordingAtomicDocumentBackend()
    private val store = JsonRoutineStore(AtomicDocumentIo(backend), "routine deletion test")
    private val repository = JsonRoutineRepository(
        store, resourceExamples(),
    )
    private val longName = "Bussille 100 % – matka kirjastoon ja takaisin pitkän koulupäivän jälkeen"
    private val id = UUID.randomUUID().toString()
    private val paused = UUID.randomUUID().toString()
    private val other = UUID.randomUUID().toString()
    private val question = "Poistetaanko tämä rutiini?"
    private val originals = "Alkuperäiset kuvat säilyvät tallennuspaikassaan."
    private val failure = "Sovellus ei pystynyt poistamaan rutiinia. Voit yrittää uudelleen."
    private val unknown = "Poistamista ei voitu varmistaa. Voit tarkistaa, onko rutiini vielä tallessa."

    private fun freshState() = testState(app, repository)

    private fun seedHistory(saved: Int = 2) {
        val today = HistoryClock.Device.today()
        fun entry() = Completion(UUID.randomUUID().toString(), id, today)
        val policy = RecordingPolicy(id, true, 90, today)
        File(app.filesDir, "recording.json").writeText(Json.encodeToString(RecordingFile(1, listOf(policy), listOf(entry()))))
        File(app.filesDir, "history.json").writeText(Json.encodeToString(HistoryFile(1, List(saved) { entry() })))
    }

    private fun seed(name: String = "Bussille", images: Boolean = false): VisualRoutinesState {
        val steps = listOf(RoutineStepContent("Ota takki."), RoutineStepContent("Ota avain."))
        val image = RoutineStepImage(
            source = RoutineImageSource.BUNDLED,
            assetId = "bed-linen-remove-sheet",
            semanticRole = RoutineImageSemanticRole.INFORMATIVE,
            descriptionOverride = "Lakana",
        )
        store.seedLegacyRoutine(paused, "Aamu", steps)
        store.seedLegacyRoutine(id, name, if (images) steps.map { it.copy(image = image) } else steps)
        store.seedLegacyRoutine(other, "Ilta", steps)
        return freshState().apply {
            startRoutine(paused)
            done()
            confirmPause()
            openManageRoutines()
        }
    }

    private fun launch(scale: Float = 1f, name: String = "Bussille", images: Boolean = false): VisualRoutinesState {
        val state = seed(name, images)
        RuntimeEnvironment.setFontScale(scale)
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                VisualRoutinesApp(state)
            }
        }
        return state
    }

    private fun icon(name: String = "Bussille", english: Boolean = false) =
        compose.onNodeWithContentDescription(if (english) "Delete $name" else "Poista rutiini ”$name”")

    private fun action(label: String) = compose.onNode(hasText(label) and hasAnyAncestor(isDialog()))
        .performScrollTo().assertIsDisplayed().assertHasClickAction().assertHeightIsAtLeast(48.dp)
        .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))

    private fun checkText(label: String) {
        val layouts = mutableListOf<TextLayoutResult>()
        val condition = hasAnyAncestor(isDialog())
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

    private fun checkDialog(scale: Float, english: Boolean = false) {
        if (scale > 1f) seedHistory()
        val state = launch(scale, longName, images = true)
        val before = backend.readFully()
        val progress = requireNotNull(state.activeSession)
        val title = if (english) "Delete this routine?" else question
        val warning = if (english) "This cannot be undone." else "Poistamista ei voi perua."
        val images = if (english) "The original images stay where they are." else originals
        val keep = if (english) "Keep routine" else "Älä poista"
        val delete = if (english) "Delete routine" else "Poista rutiini"
        icon("Aamu", english).assertDoesNotExist()
        icon(longName, english).performScrollTo().assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).performClick()
        compose.onNodeWithText(title).assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        val history = when {
            scale == 1f -> null
            english -> "This would permanently delete 2 recorded completions and 1 completion waiting to be recorded " +
                "from this device."
            else -> "Tältä laitteelta poistuisi pysyvästi 2 kirjattua suoritusta ja 1 kirjaamista odottava suoritus."
        }
        val labels = listOfNotNull(longName, title, warning, history, images, keep, delete)
        labels.forEach(::checkText)
        labels.map { compose.onNode(hasText(it) and hasAnyAncestor(isDialog())).getUnclippedBoundsInRoot() }
            .zipWithNext().forEach { (first, next) -> assertTrue(first.bottom <= next.top) }
        action(delete)
        action(keep).performClick()
        compose.onNode(isDialog()).assertDoesNotExist()
        assertArrayEquals(before, backend.readFully())
        icon(longName, english).performScrollTo().performClick()
        action(delete).performClick()
        compose.onNode(isDialog()).assertDoesNotExist()
        assertEquals(AppScreen.ManageRoutines, state.screen)
        assertEquals(setOf(paused, other), state.userRoutineIds)
        assertEquals(state.routines, freshState().routines)
        assertEquals(progress, freshState().activeSession)
    }

    @Test fun phonePortrait() = checkDialog(1f)
    @Test @Config(qualifiers = "fi-w832dp-h384dp-land-mdpi") fun phoneLandscape() = checkDialog(1f)
    @Test @Config(qualifiers = "fi-w800dp-h1280dp-mdpi") fun tabletPortrait() = checkDialog(1f)
    @Test @Config(qualifiers = "fi-w1280dp-h800dp-land-mdpi") fun tabletLandscape() = checkDialog(1f)
    @Test @Config(qualifiers = "fi-w320dp-h640dp-mdpi") fun narrowPhoneLarge() = checkDialog(2f)
    @Test @Config(qualifiers = "fi-w640dp-h320dp-land-mdpi") fun shortLandscapeLarge() = checkDialog(2f)
    @Test @Config(qualifiers = "fi-w800dp-h1280dp-mdpi") fun tabletLarge() = checkDialog(2f)
    @Test @Config(qualifiers = "fi-w1280dp-h800dp-land-mdpi") fun tabletLandscapeLarge() = checkDialog(2f)
    @Test @Config(qualifiers = "en-w360dp-h720dp-mdpi") fun english() = checkDialog(2f, english = true)

    @Test fun failedHistoryReadOffersOnlyCancelAndRetryBeforeShowingPendingOnlyDisclosure() {
        val state = launch(2f)
        File(app.filesDir, "history.json").writeText("broken")
        val before = backend.startWriteCount
        icon().performScrollTo().performClick()
        error("Suoritushistoriaa ei nyt voitu tarkistaa. Rutiinia ei ole poistettu.")
        compose.onNodeWithText("Poista rutiini").assertDoesNotExist()
        state.confirmDeleteRoutine(id)
        action("Sulje")
        seedHistory(saved = 0)
        action("Yritä uudelleen").performClick()
        checkText("Tältä laitteelta poistuisi pysyvästi 1 kirjaamista odottava suoritus.")
        assertEquals(before, backend.startWriteCount)
        action("Poista rutiini").performClick()
        assertFalse(id in freshState().userRoutineIds)
    }

    private fun error(message: String): Int {
        val node = compose.onNodeWithText(message).assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
        checkText(message)
        return node.fetchSemanticsNode().id
    }

    @Test @Config(qualifiers = "fi-w640dp-h320dp-land-mdpi")
    fun repeatedFailedWritesCanBeCancelledOrRetriedWithoutLosingProgress() {
        val state = launch(scale = 2f)
        val before = backend.readFully()
        val progress = requireNotNull(state.activeSession)
        icon().performScrollTo().performClick()
        compose.onNodeWithText(originals).assertDoesNotExist()
        backend.failSync = true
        action("Poista rutiini").performClick()
        val first = error(failure)
        action("Poista rutiini").performClick()
        assertNotEquals(first, error(failure))
        action("Älä poista").performClick()
        assertArrayEquals(before, backend.readFully())
        icon().performScrollTo().performClick()
        compose.onNodeWithText(failure).assertDoesNotExist()
        action("Poista rutiini").performClick()
        error(failure)
        backend.failSync = false
        action("Poista rutiini").performClick()
        assertNull(state.dialog)
        assertNull(state.userRoutineLoadError)
        assertEquals(setOf(paused, other), freshState().userRoutineIds)
        assertEquals(progress, freshState().activeSession)
    }

    @Test fun checkingAnUncertainWriteFindsTheDeletionWithoutWritingAgain() {
        val state = launch()
        icon().performScrollTo().performClick()
        backend.readFailuresAfterCommit = 3
        action("Poista rutiini").performClick()
        val first = error(unknown)
        action("Sulje")
        compose.onNodeWithText("Poista rutiini").assertDoesNotExist()
        val writes = backend.startWriteCount
        state.confirmDeleteRoutine(id)
        action("Tarkista tilanne").performClick()
        assertNotEquals(first, error(unknown))
        action("Tarkista tilanne").performClick()
        assertNull(state.dialog)
        assertEquals(setOf(paused, other), state.userRoutineIds)
        assertEquals(writes, backend.startWriteCount)
    }

    @Test fun checkingAnUnchangedDocumentRequiresANewConfirmationToDelete() {
        val state = launch()
        val before = backend.readFully()
        icon().performScrollTo().performClick()
        backend.applyCommit = false
        action("Poista rutiini").performClick()
        error(unknown)
        val writes = backend.startWriteCount
        backend.applyCommit = true
        action("Tarkista tilanne").performClick()
        error(failure)
        assertEquals(writes, backend.startWriteCount)
        assertArrayEquals(before, backend.readFully())
        action("Älä poista").performClick()
        assertTrue(id in state.userRoutineIds)
    }

    @Test fun closingWithAnUnreadableDocumentProtectsTheCachedEntryUntilManagementCanRefresh() {
        val state = seed()
        val progress = requireNotNull(state.activeSession)
        backend.readFailuresAfterCommit = 4
        state.requestDeleteRoutine(id)
        state.confirmDeleteRoutine(id)
        val writes = backend.startWriteCount
        state.dismissDialog()
        assertNull(state.dialog)
        assertEquals(AppScreen.Home, state.screen)
        assertFalse(state.homeRoutines.any { it.id == id })
        state.openManageRoutines()
        assertTrue((state.dialog as AppDialog.DeleteRoutine).unconfirmed)
        state.dismissDialog()
        assertNull(state.dialog)
        assertEquals(AppScreen.ManageRoutines, state.screen)
        assertEquals(setOf(paused, other), state.userRoutineIds)
        assertEquals(progress, freshState().activeSession)
        assertEquals(writes, backend.startWriteCount)
    }

    @Test fun confirmationRequiresTheSameEditableInactivePersonalRoutineAndAnOpenDialog() {
        val state = seed()
        val example = state.routines.first { it.id !in state.userRoutineIds }
        val writes = backend.startWriteCount
        state.confirmDeleteRoutine(id)
        state.requestDeleteRoutine(paused)
        state.requestDeleteRoutine(example.id)
        assertNull(state.dialog)
        state.requestDeleteRoutine(id)
        state.confirmDeleteRoutine(other)
        assertEquals(AppDialog.DeleteRoutine(id), state.dialog)
        state.dismissDialog()
        state.confirmDeleteRoutine(id)
        state.requestDeleteRoutine(id)
        state.updateAllowRoutineEditing(false)
        state.confirmDeleteRoutine(id)
        assertNull(state.dialog)
        assertEquals(writes, backend.startWriteCount)
        assertEquals(state.routines, freshState().routines)
    }

    @Test fun afterCorrectingTwoIdenticalNamesDeletionReconcilesAReadFailureById() {
        val state = seed(name = "Ilta")
        state.requestDeleteRoutine(id)
        assertNull(state.dialog)
        val view = (state.screen as AppScreen.CorrectNames).view
        view.choose()
        view.select(view.rows.single { it.id == other })
        view.confirm()
        assertEquals("Ilta", state.routine(other).name)
        assertEquals("Ilta (1)", state.routine(id).name)
        state.openManageRoutines()
        backend.readFailuresAfterCommit = 1
        val writes = backend.startWriteCount
        state.requestDeleteRoutine(id)
        state.confirmDeleteRoutine(id)
        state.confirmDeleteRoutine(id)
        assertNull(state.dialog)
        assertEquals(setOf(paused, other), state.userRoutineIds)
        assertEquals(state.routines, freshState().routines)
        assertEquals(writes + 1, backend.startWriteCount)
    }
}
