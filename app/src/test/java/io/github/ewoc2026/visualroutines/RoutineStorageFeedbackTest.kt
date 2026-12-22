package io.github.ewoc2026.visualroutines

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.IOException
import java.util.UUID
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Exercises the list and editor against the same document before, during and after a fault. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "fi-w360dp-h720dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RoutineStorageFeedbackTest {
    @get:Rule val compose = createComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<VisualRoutinesApplication>()
    private val backend = RecordingAtomicDocumentBackend()
    private var unreadable = false
    private var missing = false
    private val document = object : AtomicDocumentBackend by backend {
        override fun hasReadableData() = !missing && backend.hasReadableData()
        override fun readFully(): ByteArray {
            if (unreadable) throw IOException("private diagnostic detail")
            return backend.readFully()
        }
    }
    private val repository = JsonRoutineRepository(
        JsonRoutineStore(AtomicDocumentIo(document), "feedback test"), resourceExamples(),
    )
    private val id = UUID.randomUUID().toString()
    private val steps = listOf(RoutineStepContent("Ota avain."), RoutineStepContent("Sulje ovi."))
    private val readError = "Sovellus ei pystynyt lukemaan omia rutiinejasi. Siksi ne eivät näy luettelossa."
    private val retry = "Yritä uudelleen"
    private val notSaved = "Sovellus ei pystynyt tallentamaan rutiinia. Voit yrittää uudelleen tai jatkaa muokkaamista."
    private val unconfirmedExit = "Sovellus ei pystynyt varmistamaan, tallentuiko rutiini. Jos poistut nyt, voit menettää muutoksesi."
    private val unconfirmed = "Sovellus ei pystynyt varmistamaan, tallentuiko rutiini. Voit yrittää tallennusta uudelleen."

    private fun freshState(settings: HomeSettings = HomeSettings()) = testState(
        app, repository, InMemorySettingsStore(settings),
    )

    private fun launch(state: VisualRoutinesState, scale: Float = 1f) {
        RuntimeEnvironment.setFontScale(scale)
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                VisualRoutinesApp(state)
            }
        }
    }

    private fun feedback(message: String): Int {
        val node = compose.onNodeWithText(message).assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
        val layouts = mutableListOf<TextLayoutResult>()
        node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val layout = layouts.single()
        assertFalse(layout.hasVisualOverflow)
        repeat(layout.lineCount) { assertFalse(layout.isLineEllipsized(it)) }
        return node.fetchSemanticsNode().id
    }

    private fun click(label: String) {
        compose.onNodeWithText(label).performScrollTo().assertIsDisplayed().assertIsEnabled()
            .assertHasClickAction().assertHeightIsAtLeast(48.dp).performClick()
    }

    private fun pause(): ActiveSession {
        repository.createRoutine(id, "Aamu", steps)
        val state = freshState()
        state.startRoutine(id)
        state.done()
        state.confirmPause()
        return requireNotNull(state.activeSession)
    }

    @Test fun failedReadIsNotAnEmptyListAndRetryRestoresProgressWithoutWriting() {
        val paused = pause()
        val original = backend.readFully()
        unreadable = true
        val state = freshState(HomeSettings(showExampleRoutines = false))
        launch(state, 2f)
        val first = feedback(readError)
        compose.onNodeWithText("Ei näytettäviä rutiineja.").assertDoesNotExist()
        compose.onNodeWithText("private diagnostic detail", substring = true).assertDoesNotExist()
        click(retry)
        assertNotEquals(first, feedback(readError))
        compose.onNodeWithContentDescription("Hallitse rutiineja").performClick()
        feedback(readError)
        compose.onNodeWithText("Sinulla ei ole vielä omia rutiineja.").assertDoesNotExist()
        unreadable = false
        missing = true
        click(retry)
        feedback(readError)
        missing = false
        click(retry)
        compose.onNodeWithText(readError).assertDoesNotExist()
        compose.onNodeWithText("Aamu").performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("Muokkaa rutiinia ”Aamu”").assertDoesNotExist()
        compose.onNodeWithContentDescription("Poista rutiini ”Aamu”").assertDoesNotExist()
        assertEquals(paused, state.activeSession)
        assertNull(state.userRoutineLoadError)
        assertEquals(1, backend.startWriteCount)
        assertArrayEquals(original, backend.readFully())
    }

    @Test fun retryOnHomeWorksWithEditingOffAndLeavesTheRunningExampleAlone() {
        repository.createRoutine(id, "Aamu", steps)
        unreadable = true
        val state = freshState(HomeSettings(allowRoutineEditing = false))
        val example = state.exampleRoutines.first()
        launch(state)
        feedback(readError)
        compose.onNodeWithContentDescription("Hallitse rutiineja").assertDoesNotExist()
        compose.onNodeWithText(example.name).performScrollTo().assertIsDisplayed()
        compose.runOnIdle {
            state.startRoutine(example.id)
            state.confirmPause()
        }
        val active = requireNotNull(state.activeSession)
        unreadable = false
        click(retry)
        compose.onNodeWithText(readError).assertDoesNotExist()
        compose.onNodeWithText("Aamu").performScrollTo().assertIsDisplayed()
        assertEquals(active, state.activeSession)
        assertFalse(state.homeSettings.allowRoutineEditing)
    }

    @Test fun firstUseWithNoDocumentIsStillAnEmptyList() {
        val state = freshState(HomeSettings(showExampleRoutines = false))
        launch(state)
        compose.onNodeWithText("Ei näytettäviä rutiineja.").assertIsDisplayed()
        compose.onNodeWithText(retry).assertDoesNotExist()
        compose.onNodeWithContentDescription("Hallitse rutiineja").performClick()
        compose.onNodeWithText("Sinulla ei ole vielä omia rutiineja.").assertIsDisplayed()
        compose.onNodeWithText(readError).assertDoesNotExist()
    }

    @Test fun exampleStartPreservesProgressHiddenByAReadFailure() {
        val paused = pause()
        unreadable = true
        val state = freshState()
        val example = state.exampleRoutines.first()
        state.openRoutine(example.id)
        state.startRoutine(example.id)
        assertNull(state.dialog)
        val running = state.currentRun
        state.confirmPause()
        unreadable = false
        state.retryRoutineLoad()
        assertEquals(paused, state.progress.runs[id]?.session)
        assertEquals(running, state.progress.runs[example.id])
        assertEquals(state.progress.runs.toMap(), freshState().progress.runs.toMap())
    }

    @Test fun laterSuccessfulCreateAlsoRecoversTheListAndPausedRun() {
        val paused = pause()
        unreadable = true
        val state = freshState()
        state.openCreateRoutine()
        assertFalse(state.createRoutine("Ilta", steps))
        assertTrue(state.routineReadFailures > 0)
        unreadable = false
        assertTrue(state.createRoutine("Ilta", steps))
        assertEquals(0, state.routineReadFailures)
        assertEquals(2, state.userRoutineIds.size)
        assertEquals(paused, state.activeSession)
    }

    private fun checkRecovery(scale: Float, english: Boolean = false) {
        repository.createRoutine(id, "Aamu", steps)
        unreadable = true
        val state = freshState(HomeSettings(showExampleRoutines = false))
        launch(state, scale)
        feedback(if (english) "The app could not read your personal routines, so they are not shown in this list." else readError)
        unreadable = false
        click(if (english) "Try again" else retry)
        compose.onNodeWithText("Aamu").performScrollTo().assertIsDisplayed()
        compose.runOnIdle { state.openEditRoutine(id) }
        compose.onNodeWithText(if (english) "Routine name" else "Rutiinin nimi")
            .performScrollTo().performTextReplacement("Ilta")
        val saveLabel = if (english) "Save" else "Tallenna"
        val original = backend.readFully()
        backend.failSync = true
        click(saveLabel)
        val message = if (english) "The app could not save the routine. You can try again or keep editing." else notSaved
        val first = feedback(message)
        val save = compose.onNodeWithText(saveLabel)
        if (scale == 1f) save.assertIsDisplayed()
        val buttonId = save.fetchSemanticsNode().id
        click(saveLabel)
        assertNotEquals(first, feedback(message))
        assertEquals(buttonId, save.fetchSemanticsNode().id)
        assertArrayEquals(original, backend.readFully())
        compose.onNodeWithText("Ilta").assertExists()
        compose.onNodeWithText("Ota avain.").assertExists()
        assertTrue(state.screen is AppScreen.EditRoutine)
        backend.failSync = false
        click(saveLabel)
        compose.onNodeWithText(message).assertDoesNotExist()
        compose.onNodeWithText("Ilta").performScrollTo().assertIsDisplayed()
        assertEquals(AppScreen.ManageRoutines, state.screen)
        val restored = freshState()
        assertEquals(setOf(id), restored.userRoutineIds)
        assertEquals("Ilta", restored.routine(id).name)
        assertEquals(steps.map { it.instruction }, restored.routine(id).steps.map { it.instruction })
    }

    @Test fun phonePortrait() = checkRecovery(1f)
    @Test @Config(qualifiers = "fi-w832dp-h384dp-land-mdpi") fun phoneLandscape() = checkRecovery(1f)
    @Test @Config(qualifiers = "fi-w800dp-h1280dp-mdpi") fun tabletPortrait() = checkRecovery(1f)
    @Test @Config(qualifiers = "fi-w1280dp-h800dp-land-mdpi") fun tabletLandscape() = checkRecovery(1f)
    @Test @Config(qualifiers = "fi-w320dp-h640dp-mdpi") fun narrowPhoneLarge() = checkRecovery(2f)
    @Test @Config(qualifiers = "fi-w640dp-h320dp-land-mdpi") fun shortLandscapeLarge() = checkRecovery(2f)
    @Test @Config(qualifiers = "fi-w800dp-h1280dp-mdpi") fun tabletLarge() = checkRecovery(2f)
    @Test @Config(qualifiers = "fi-w1280dp-h800dp-land-mdpi") fun tabletLandscapeLarge() = checkRecovery(2f)
    @Test @Config(qualifiers = "en-w360dp-h720dp-mdpi") fun english() = checkRecovery(2f, english = true)

    private fun savedPane(name: String) = compose.onNode(SemanticsMatcher.expectValue(
        SemanticsProperties.PaneTitle, "Rutiini $name on tallennettu.",
    ))

    @Test fun freshCreateConfirmsOnlyTheSuccessfulRetryAndDoesNotReplayOnTheNextVisit() {
        val state = freshState().apply { openCreateRoutine(CreateRoutineDraft("  Aamu · ilta  ", steps)) }
        launch(state)
        backend.failSync = true
        click("Tallenna")
        savedPane("Aamu · ilta").assertDoesNotExist()
        backend.failSync = false
        click("Tallenna")
        savedPane("Aamu · ilta").assertExists()
        compose.runOnIdle { state.openSettings() }
        compose.runOnIdle { state.backHome() }
        savedPane("Aamu · ilta").assertDoesNotExist()
    }

    @Test fun createFailureStaysInThisDraftAndDoesNotTurnIntoAReadFailureOnCancel() {
        val state = freshState()
        val draft = CreateRoutineDraft("Aamu", steps)
        state.openCreateRoutine(draft)
        launch(state)
        backend.failSync = true
        click("Tallenna")
        feedback(notSaved)
        assertNull(backend.committedBytes())
        click("Poistu muokkauksesta")
        compose.onNodeWithText("Poistutaanko tallentamatta?").assertDoesNotExist()
        compose.onNodeWithText(readError).assertDoesNotExist()
        compose.runOnIdle { state.openCreateRoutine(draft) }
        compose.onNodeWithText(notSaved).assertDoesNotExist()
        backend.failSync = false
        click("Tallenna")
        compose.onNodeWithText("Aamu").assertExists()
        assertEquals(1, freshState().userRoutineIds.size)
    }

    @Test fun uncertainEditSurvivesFailedRetryUntilTheLatestDraftIsSaved() {
        repository.createRoutine(id, "Aamu", steps)
        val state = freshState().apply { openEditRoutine(id) }
        launch(state)
        compose.onNodeWithText("Rutiinin nimi").performScrollTo().performTextReplacement("Ilta")
        backend.readFailuresAfterCommit = 2
        click("Tallenna")
        val first = feedback(unconfirmed)
        assertEquals("Ilta", freshState().routine(id).name)
        compose.onNodeWithText("Rutiinin nimi").performScrollTo().performTextReplacement("Yö")
        backend.readFailuresAfterCommit = 0
        backend.failSync = true
        click("Tallenna")
        assertNotEquals(first, feedback(unconfirmed))
        compose.onNodeWithText(notSaved).assertDoesNotExist()
        backend.failSync = false
        click("Tallenna")
        compose.onNodeWithText(unconfirmed).assertDoesNotExist()
        assertEquals(setOf(id), freshState().userRoutineIds)
        assertEquals("Yö", freshState().routine(id).name)
    }

    @Test fun leavingAnUnconfirmedCreateShowsTheActualListWithoutRepeatingTheWrite() {
        val state = freshState().apply { openCreateRoutine(CreateRoutineDraft("Aamu", steps)) }
        launch(state)
        backend.readFailuresAfterCommit = 2
        click("Tallenna")
        feedback(unconfirmed)
        click("Poistu muokkauksesta")
        compose.onNodeWithText("Jos poistut nyt, rutiini ei tallennu.").assertDoesNotExist()
        compose.onNodeWithText(unconfirmedExit).assertExists()
        click("Jatka muokkausta")
        feedback(unconfirmed)
        click("Poistu muokkauksesta")
        click("Poistu tallentamatta")
        savedPane("Aamu").assertDoesNotExist()
        compose.onNodeWithText("Aamu").assertExists()
        assertEquals(freshState().userRoutineIds, state.userRoutineIds)
        assertEquals(1, backend.startWriteCount)
    }

    @Test fun unreadableListOnExitDoesNotOfferStaleEditsAndCanRecover() {
        repository.createRoutine(id, "Aamu", steps)
        val state = freshState().apply { openEditRoutine(id) }
        launch(state)
        compose.onNodeWithText("Rutiinin nimi").performScrollTo().performTextReplacement("Ilta")
        backend.readFailuresAfterCommit = 2
        click("Tallenna")
        feedback(unconfirmed)
        unreadable = true
        click("Poistu muokkauksesta")
        compose.onNodeWithText(unconfirmedExit).assertExists()
        click("Poistu tallentamatta")
        feedback(readError)
        compose.onNodeWithText("Aamu").assertDoesNotExist()
        compose.onNodeWithContentDescription("Muokkaa rutiinia ”Aamu”").assertDoesNotExist()
        unreadable = false
        click(retry)
        compose.onNodeWithText("Ilta").assertExists()
        assertEquals(2, backend.startWriteCount)
    }

    @Test fun missingDocumentDuringEditCannotCrashOrRecreateTheList() {
        repository.createRoutine(id, "Aamu", steps)
        val state = freshState().apply { openEditRoutine(id) }
        launch(state)
        compose.onNodeWithText("Rutiinin nimi").performScrollTo().performTextReplacement("Ilta")
        missing = true
        click("Tallenna")
        feedback(notSaved)
        assertEquals(1, backend.startWriteCount)
        missing = false
        click("Tallenna")
        compose.onNodeWithText(notSaved).assertDoesNotExist()
        assertEquals("Ilta", freshState().routine(id).name)
    }
}
