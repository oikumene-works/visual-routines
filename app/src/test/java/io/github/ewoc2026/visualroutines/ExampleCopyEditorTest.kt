package io.github.ewoc2026.visualroutines

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.unit.Density
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Exercises the management entry, real editor, saved-state restoration and persistent copy. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ExampleCopyEditorTest {
    @get:Rule val compose = createComposeRule()
    private val application get() = ApplicationProvider.getApplicationContext<VisualRoutinesApplication>()
    private fun freshState() = testState(
        application, application.routineRepository,
    )
    private var state = lazy { freshState() }
    private val restoration = StateRestorationTester(compose)

    private fun launch(fontScale: Float = 1f, previewName: String? = null) {
        state.value.openManageRoutines()
        restoration.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                VisualRoutinesApp(state.value)
            }
        }
        compose.onNodeWithText("From scratch").performScrollTo()
            .assertIsDisplayed().assertHasClickAction()
        compose.onNodeWithText("From another").performScrollTo()
            .assertIsDisplayed().assertHasClickAction()
        previewName?.let { capture("$it-management") }
        compose.onNodeWithText("From another").performClick()
        compose.onNodeWithText("Choose a routine to start from").assertIsDisplayed()
    }

    @OptIn(ExperimentalRoborazziApi::class)
    private fun capture(name: String) {
        if (System.getenv("VR_CAPTURE_EXAMPLE_PREVIEWS") == "1") {
            val output = File("build/reports/routine-copy/$name.png")
            requireNotNull(output.parentFile).mkdirs()
            compose.onRoot().captureRoboImage(output.absolutePath,
                roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        }
    }

    private fun checkLayout(name: String, fontScale: Float = 1f) {
        launch(fontScale, name)
        compose.onNodeWithText("Example routines").assertIsSelected()
        compose.onNodeWithTag("copy-sources")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "4 routines available."))
        capture("$name-chooser-top")
        compose.onNodeWithTag("copy-sources").performScrollToNode(hasText("Chickpea salad bowl"))
        compose.onNodeWithText("Chickpea salad bowl").performScrollTo().assertIsDisplayed().assertHasClickAction()
            .assertContentDescriptionEquals("Chickpea salad bowl, 10 steps")
        capture("$name-chooser")
        compose.onNodeWithText("Chickpea salad bowl").performClick()
        compose.onNodeWithText("Chickpea salad bowl (copy)").assertExists()
        capture("$name-editor")
        val notice = compose.onNodeWithText("Recording is off for your new routine.").performScrollTo().assertIsDisplayed()
        capture("$name-notice")
        val body = compose.onNodeWithText(application.getString(R.string.copy_history_body))
        assertTrue(notice.getUnclippedBoundsInRoot().bottom <= body.getUnclippedBoundsInRoot().top)
        body.performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Save").performScrollTo().assertIsDisplayed().assertIsEnabled()
        compose.onNodeWithText("Cancel").performScrollTo().performClick()
        compose.onNodeWithText("Example routines").assertIsSelected()
        compose.onNodeWithText("Chickpea salad bowl").assertIsDisplayed()
        assertTrue(freshState().userRoutineIds.isEmpty())
    }

    @Test @Config(qualifiers = "w412dp-h915dp-mdpi")
    fun phonePortrait() = checkLayout("phone-portrait")
    @Test @Config(qualifiers = "w915dp-h412dp-mdpi")
    fun phoneLandscape() = checkLayout("phone-landscape")
    @Test @Config(qualifiers = "w800dp-h1280dp-mdpi")
    fun tabletPortrait() = checkLayout("tablet-portrait")
    @Test @Config(qualifiers = "w1280dp-h800dp-mdpi")
    fun tabletLandscape() = checkLayout("tablet-landscape")
    @Test @Config(qualifiers = "w412dp-h915dp-mdpi")
    fun phoneLargeText() = checkLayout("phone-large-text", 2f)
    @Test @Config(qualifiers = "w915dp-h412dp-mdpi")
    fun phoneLandscapeLargeText() = checkLayout("phone-landscape-large-text", 2f)
    @Test @Config(qualifiers = "w800dp-h1280dp-mdpi")
    fun tabletLargeText() = checkLayout("tablet-large-text", 2f)
    @Test @Config(qualifiers = "w1280dp-h800dp-mdpi")
    fun tabletLandscapeLargeText() = checkLayout("tablet-landscape-large-text", 2f)

    @Test fun editedCopyRestoresThenSavesOnceAndRunsIndependently() {
        launch()
        compose.onNodeWithTag("copy-sources").performScrollToNode(hasText("Prepare for exercise"))
        compose.onNodeWithText("Prepare for exercise").performClick()
        val draft = (state.value.screen as AppScreen.CreateRoutine).draft
        compose.onNodeWithText("Routine name").performTextReplacement("My exercise")
        compose.onNodeWithText("Step 1", substring = false).performTextReplacement("Get my shoes.")
        compose.runOnIdle { state = lazy { freshState() } }
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("My exercise").assertExists()
        compose.onNodeWithText("Get my shoes.").assertExists()
        compose.onNodeWithText("Save").performScrollTo().performClick()
        val restored = freshState()
        val copy = restored.routines.single { it.id in restored.userRoutineIds }
        assertEquals("My exercise", copy.name)
        assertEquals("Get my shoes.", copy.steps.first().instruction)
        assertEquals(draft.steps.map { it.id }, copy.steps.map { it.id })
        assertEquals(PublishedExampleCatalog.all.first(), restored.routine("prepare-for-exercise"))
        assertEquals(AppScreen.RoutineStart(copy.id), state.value.screen)
        assertNull(state.value.currentRun)
        compose.onNodeWithText("Start").performScrollTo().performClick()
        compose.onNodeWithText("Get my shoes.").assertIsDisplayed()
    }

    @Test fun chooserBackAndDisabledEditingDoNotCreateACopy() {
        launch()
        compose.onNodeWithText("My routines").performClick().assertIsSelected()
        compose.onNodeWithTag("copy-sources").performScrollToNode(hasText("There are no routines in this group yet."))
        compose.onNodeWithText("You can choose a routine from Example routines.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Manage routines").assertIsDisplayed()
        compose.runOnIdle {
            state.value.backHome()
            state.value.updateAllowRoutineEditing(false)
        }
        compose.onNodeWithContentDescription("Manage routines").assertDoesNotExist()
        compose.onNodeWithText("From another").assertDoesNotExist()
        assertTrue(freshState().userRoutineIds.isEmpty())
    }
}
