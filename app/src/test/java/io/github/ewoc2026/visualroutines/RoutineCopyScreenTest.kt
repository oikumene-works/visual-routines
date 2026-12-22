package io.github.ewoc2026.visualroutines

import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File
import java.util.UUID
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Use the production chooser, editor and saved-state handoff with synthetic personal routines. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "fi-w360dp-h720dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RoutineCopyScreenTest {
    @get:Rule val compose = createComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<VisualRoutinesApplication>()
    private val disk = RecordingAtomicDocumentBackend()
    private val store = JsonRoutineStore(AtomicDocumentIo(disk), "copy test")
    private val repository = JsonRoutineRepository(store, app.bundledRoutineContent)
    private val restore = StateRestorationTester(compose)
    private val steps = listOf(RoutineStepContent("Nouse."), RoutineStepContent("Pukeudu.", "Ota sukat."))
    private val title = "Uuden rutiinisi historian tallennus on pois päältä."
    private val body get() = app.getString(R.string.copy_history_body)
    private var dispatcher: OnBackPressedDispatcher? = null
    private var state = lazy { testState(app, repository) }
    private fun id(number: Int) = UUID(1, number.toLong()).toString()
    private fun launch(vararg names: String, scale: Float = 1f, pause: Boolean = false) {
        store.update {
            StoredRoutineDocument(routines = names.mapIndexed { i, name ->
                storedRoutine(id(i), name, steps, RoutineReadingLanguage.Finnish)
            })
        }
        if (pause) {
            state.value.startRoutine(id(0))
            state.value.done()
            state.value.confirmPause()
        }
        state.value.openManageRoutines()
        RuntimeEnvironment.setFontScale(scale)
        restore.setContent {
            dispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                VisualRoutinesApp(state.value)
            }
        }
    }

    private fun restart() {
        compose.runOnIdle { state = lazy { testState(app, repository) } }
        restore.emulateSavedInstanceStateRestore()
    }

    private fun back() = compose.runOnIdle { requireNotNull(dispatcher).onBackPressed() }
    private fun text(label: String) = compose.onNodeWithText(label)
    private fun click(label: String) = text(label).performScrollTo().assertIsDisplayed().performClick()
    private fun sources() = compose.onNodeWithTag("copy-sources")

    private fun assertChoiceCount(group: String, announcement: String) {
        compose.onNode(hasText(group) or hasContentDescription(group)).assertIsSelected()
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.PaneTitle)).assertCountEquals(1)
        val list = sources().fetchSemanticsNode().config
        assertEquals(announcement, list[SemanticsProperties.PaneTitle])
        assertEquals(-1, list[SemanticsProperties.CollectionInfo].rowCount)
        assertTrue(SemanticsActions.ScrollToIndex in list)
    }

    @Test fun countExcludesGuidanceAndNamesThatNeedCorrection() {
        launch("Aamu", "Aamu", "Ilta")
        click("Toisen pohjalta")
        assertChoiceCount("Omat rutiinit", "Valittavana on yksi rutiini.")
        text(app.getString(R.string.copy_chooser_guidance)).assertIsDisplayed()
        text("Tarkista nimet – 2 rutiinia nimeltä Aamu").assertHasClickAction()
        text("Ilta").assertHasClickAction().assertContentDescriptionEquals("Ilta. Askelia on 2.")
    }

    @Test fun emptyPersonalGroupKeepsItsOwnGuidanceAndDoesNotCountIt() {
        launch()
        click("Toisen pohjalta")
        assertChoiceCount("Esimerkkirutiinit", "Valittavana on neljä rutiinia.")
        text("Omat rutiinit").performClick()
        assertChoiceCount("Omat rutiinit", "Valittavana on nolla rutiinia.")
        text(app.getString(R.string.copy_empty_title)).assertIsDisplayed()
        text("Esimerkkirutiinit").assertIsNotSelected()
    }

    @Test fun sameSizeGroupsStillOpenDistinctPanes() {
        launch("Aamu", "Päivä", "Ilta", "Yö")
        click("Toisen pohjalta")
        val count = "Valittavana on neljä rutiinia."
        assertChoiceCount("Omat rutiinit", count)
        val own = sources().fetchSemanticsNode().id
        text("Omat rutiinit").performClick()
        assertEquals(own, sources().fetchSemanticsNode().id)
        text("Esimerkkirutiinit").performClick()
        assertChoiceCount("Esimerkkirutiinit", count)
        assertNotEquals(own, sources().fetchSemanticsNode().id)
    }

    private fun assertExampleTabLines(label: String, expected: List<String>) {
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(label, useUnmergedTree = true).assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val layout = layouts.single()
        assertFalse(layout.hasVisualOverflow)
        assertEquals(expected, List(layout.lineCount) { i ->
            label.substring(layout.getLineStart(i), layout.getLineEnd(i, visibleEnd = true))
        })
    }

    @Test fun narrowFinnishExampleTabBreaksAtTheCompoundBoundaryInBothStates() {
        launch("Aamu", scale = 2f)
        click("Toisen pohjalta")
        val name = "Esimerkkirutiinit"
        val lines = listOf("Esimerkki-", "rutiinit")
        val tab = compose.onNodeWithContentDescription(name)
        assertExampleTabLines(lines.joinToString("\n"), lines)
        val initial = tab.assertIsNotSelected().assertHasClickAction().getUnclippedBoundsInRoot()
        tab.performClick()
        assertExampleTabLines(lines.joinToString("\n"), lines)
        assertEquals(initial, tab.assertIsSelected().getUnclippedBoundsInRoot())
        text("Omat rutiinit").performClick()
        tab.assertIsNotSelected()
    }

    @Test fun finnishExampleTabKeepsTheWholeWordWhenItFits() = checkWholeExampleTab(1f)

    @Test @Config(qualifiers = "fi-w800dp-h1280dp-mdpi")
    fun largeFinnishExampleTabFitsOnOneLineOnTablet() = checkWholeExampleTab(2f)

    private fun checkWholeExampleTab(scale: Float) {
        launch("Aamu", scale = scale)
        click("Toisen pohjalta")
        val name = "Esimerkkirutiinit"
        assertExampleTabLines(name, listOf(name))
        text(name).assertIsNotSelected().performClick()
        assertExampleTabLines(name, listOf(name))
        text(name).assertIsSelected()
    }

    private fun SemanticsNodeInteraction.scrollByPixels(pixels: Float) {
        performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, pixels) }
        compose.waitForIdle()
    }

    @Test fun clippedChoiceKeepsItsOwnNameAndCountWithoutCoveringTheGroups() {
        launch(*Array(24) { "Aamu " + it.toString().padStart(2, '0') })
        click("Toisen pohjalta")
        val list = sources()
        val viewport = list.fetchSemanticsNode().boundsInRoot
        val row = text("Aamu 01")
        val button = text("Esimerkkirutiinit").fetchSemanticsNode().touchBoundsInRoot
        assertTrue(button.bottom <= viewport.top)
        // Leave just the card's bottom padding visible above the next row.
        list.scrollByPixels(row.fetchSemanticsNode().boundsInRoot.bottom - viewport.top - 10f)
        val edge = row.fetchSemanticsNode()
        assertEquals(10f, edge.boundsInRoot.height, 1f)
        assertEquals(edge.boundsInRoot, edge.touchBoundsInRoot)
        assertEquals(listOf("Aamu 01. Askelia on 2."), edge.config[SemanticsProperties.ContentDescription])
        assertEquals(button, text("Esimerkkirutiinit").fetchSemanticsNode().touchBoundsInRoot)
        text("Aamu 02").assertHasClickAction().assertHeightIsAtLeast(92.dp)

        list.performScrollToKey(id(8))
        val last = text("Aamu 08")
        list.scrollByPixels(last.fetchSemanticsNode().boundsInRoot.top - viewport.bottom + 10f)
        val lowerEdge = last.fetchSemanticsNode()
        assertEquals(10f, lowerEdge.boundsInRoot.height, 1f)
        assertEquals(lowerEdge.boundsInRoot, lowerEdge.touchBoundsInRoot)
        last.assertContentDescriptionEquals("Aamu 08. Askelia on 2.").assertHasClickAction()
    }

    @Test fun exampleChoiceAnnouncesNameAndCountOnTheClickableRow() {
        launch()
        click("Toisen pohjalta")
        compose.onNode(hasText("Liinavaatteiden vaihto") and hasText("9 askelta"))
            .assertHasClickAction().assertContentDescriptionEquals("Liinavaatteiden vaihto. Askelia on 9.")
    }

    @Test fun partiallyVisibleExitHasItsCentreInsideTheEditor() {
        launch("Aamutoimet", scale = 2f)
        click("Toisen pohjalta")
        text("Aamutoimet").performClick()
        val editor = compose.onNodeWithTag("routine-editor-scroll")
        val bottom = editor.fetchSemanticsNode().boundsInRoot.bottom
        val exit = text("Poistu muokkauksesta").performScrollTo()
        exit.assertHeightIsAtLeast(52.dp)
        editor.scrollByPixels(exit.fetchSemanticsNode().boundsInRoot.top - bottom + 10f)
        val edge = exit.fetchSemanticsNode()
        assertEquals(10f, edge.boundsInRoot.height, 1f)
        assertEquals(edge.boundsInRoot, edge.touchBoundsInRoot)
        assertTrue(edge.touchBoundsInRoot.center.y < bottom)
        for (label in listOf("Lisää askel", "Tallenna", "Poistu muokkauksesta")) {
            text(label).assertHasClickAction().assertContentDescriptionEquals(label)
        }
    }

    @OptIn(ExperimentalRoborazziApi::class)
    private fun capture(name: String) {
        if (System.getenv("VR_CAPTURE_EXAMPLE_PREVIEWS") != "1") return
        val file = File("build/reports/routine-copy/fi-$name.png")
        file.parentFile!!.mkdirs()
        compose.onRoot().captureRoboImage(file.absolutePath,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
    }

    @Test fun pausedSourceCanBeCopiedInFinnishOrderWithHistoryOffAndNoAutomaticRun() {
        launch("Öljynvaihto", "Zumba", "Aamu", "Äänitys", "Aamu (kopio)", pause = true)
        val before = store.load()
        val progress = state.value.unfinishedRuns.single()
        capture("management")
        click("Toisen pohjalta")
        text("Omat rutiinit").assertIsSelected()
        capture("chooser")
        val ordered = listOf("Aamu", "Aamu (kopio)", "Zumba", "Äänitys", "Öljynvaihto")
        val tops = ordered.map { text(it).getUnclippedBoundsInRoot().top }
        assertTrue(tops.zipWithNext().all { (a, b) -> a < b })
        sources().performScrollToKey(id(0))
        text("Öljynvaihto").performClick()
        val editor = state.value.screen as AppScreen.CreateRoutine
        text("Rutiinin nimi").assert(hasText("Öljynvaihto (kopio)"))
        assertEquals(before, store.load())
        text("Tallenna").performScrollTo()
        capture("notice")
        val order = listOf("Lisää askel", title, body, "Tallenna", "Poistu muokkauksesta")
        val bounds = order.map { text(it).getUnclippedBoundsInRoot() }
        assertTrue(bounds.zipWithNext().all { (a, b) -> a.bottom <= b.top })
        val emphasis = text(body).fetchSemanticsNode().config[SemanticsProperties.Text].single()
        assertEquals(setOf("Suoritushistoria", "Ota tallennus käyttöön"), emphasis.spanStyles
            .filter { it.item.fontWeight == FontWeight.Bold }.map { emphasis.text.substring(it.start, it.end) }.toSet())
        click("Tallenna")
        assertEquals(AppScreen.RoutineStart(editor.routineId), state.value.screen)
        assertNull(state.value.currentRun)
        assertEquals(listOf(progress), state.value.unfinishedRuns)
        text("Öljynvaihto (kopio)").assertIsDisplayed()
        text("Aloita").performScrollTo().assertIsEnabled()
        click("Suoritushistoria")
        text("Ota tallennus käyttöön").performScrollTo().assertIsEnabled()
        back()
        assertEquals(AppScreen.RoutineStart(editor.routineId), state.value.screen)
        back()
        assertEquals(AppScreen.Home, state.value.screen)
        assertEquals(before.routines, store.load().routines.dropLast(1))
        assertEquals(editor.routineId, store.load().routines.last().id)
    }

    @Test @Config(qualifiers = "fi-w640dp-h320dp-land-mdpi")
    fun largeLandscapeRestoresBothListPositionsAfterDiscardAndBack() {
        launch(*Array(99) { "Aamu " + it.toString().padStart(2, '0') }, scale = 2f)
        val before = disk.committedBytes()
        val entry = text("Toisen pohjalta").performScrollTo().assertIsDisplayed()
        val original = entry.getUnclippedBoundsInRoot()
        entry.performClick()
        assertChoiceCount("Omat rutiinit", "Valittavana on yhdeksänkymmentäyhdeksän rutiinia.")
        sources().assertHeightIsAtLeast(72.dp).performScrollToKey(id(80))
        val row = text("Aamu 80").assertIsDisplayed().getUnclippedBoundsInRoot()
        val personalListId = sources().fetchSemanticsNode().id
        capture("landscape")
        text("Esimerkkirutiinit").performClick()
        assertChoiceCount("Esimerkkirutiinit", "Valittavana on neljä rutiinia.")
        assertNotEquals(personalListId, sources().fetchSemanticsNode().id)
        sources().performScrollToKey("prepare-for-exercise")
        val example = text("Harjoitukseen valmistautuminen").assertIsDisplayed().getUnclippedBoundsInRoot()
        text("Omat rutiinit").performClick()
        assertChoiceCount("Omat rutiinit", "Valittavana on yhdeksänkymmentäyhdeksän rutiinia.")
        assertEquals(row, text("Aamu 80").getUnclippedBoundsInRoot())
        text("Esimerkkirutiinit").performClick()
        assertEquals(example, text("Harjoitukseen valmistautuminen").getUnclippedBoundsInRoot())
        text("Omat rutiinit").performClick()
        assertEquals(row, text("Aamu 80").getUnclippedBoundsInRoot())
        text("Aamu 80").performClick()
        val saved = state.value.screen
        text("Rutiinin nimi").performTextReplacement("Uusi nimi")
        restart()
        assertEquals(saved, state.value.screen)
        text("Rutiinin nimi").assert(hasText("Uusi nimi"))
        for (label in listOf(title, body)) {
            val result = mutableListOf<TextLayoutResult>()
            text(label).performScrollTo().assertIsDisplayed()
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(result) }
            val layout = result.single()
            assertFalse(layout.hasVisualOverflow)
            assertFalse((0 until layout.lineCount).any(layout::isLineEllipsized))
        }
        capture("landscape-notice")
        click("Poistu muokkauksesta")
        text("Poistutaanko tallentamatta?").assertExists()
        click("Poistu tallentamatta")
        text("Omat rutiinit").assertIsSelected()
        assertEquals(row, text("Aamu 80").assertIsDisplayed().getUnclippedBoundsInRoot())
        back()
        assertEquals(original, text("Toisen pohjalta").assertIsDisplayed().getUnclippedBoundsInRoot())
        assertArrayEquals(before, disk.committedBytes())
    }

    @Test fun saveStaysInTheEditorUntilOneConfirmedCopyExists() {
        launch("Aamutoimet", "Aamutoimet (kopio)")
        click("Toisen pohjalta")
        text("Aamutoimet").performClick()
        val editor = state.value.screen as AppScreen.CreateRoutine
        text("Rutiinin nimi").assert(hasText("Aamutoimet (kopio 2)")).performTextReplacement("Aamutoimet")
        click("Tallenna")
        text(app.getString(R.string.name_taken)).assertExists()
        assertEquals(editor, state.value.screen)
        text("Rutiinin nimi").performScrollTo().performTextReplacement("Vapaapäivä")
        disk.failSync = true
        click("Tallenna")
        assertEquals(editor, state.value.screen)
        assertEquals(2, store.load().routines.size)
        disk.failSync = false
        disk.readFailuresAfterCommit = 2
        click("Tallenna")
        assertEquals(editor, state.value.screen)
        assertTrue(state.value.userRoutineLoadError!!.mayHaveCommitted)
        disk.readFailuresAfterCommit = 0
        restart()
        text("Rutiinin nimi").assert(hasText("Vapaapäivä"))
        text(title).assertExists()
        click("Tallenna")
        assertEquals(AppScreen.RoutineStart(editor.routineId), state.value.screen)
        assertEquals(listOf("Aamutoimet", "Aamutoimet (kopio)", "Vapaapäivä"), store.load().routines.map { it.title })
        assertEquals(2, disk.commitCount)
    }
}
