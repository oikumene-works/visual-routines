package io.github.ewoc2026.visualroutines

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.captureRoboImage
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.core.app.ActivityOptionsCompat
import androidx.core.view.descendants
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowLog
import org.robolectric.shadows.ShadowViewRootImpl

/** Exercises the real editor and importer with a deterministic system-picker result. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LocalImageEditorTest {
    @get:Rule val compose = createComposeRule()
    private val application get() = ApplicationProvider.getApplicationContext<VisualRoutinesApplication>()
    private var requestCode: Int? = null
    private var pickerIntent: Intent? = null
    private var pickerAvailable = true
    private val registry = object : ActivityResultRegistry() {
        override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
            this@LocalImageEditorTest.requestCode = requestCode
            if (!pickerAvailable) throw ActivityNotFoundException()
            pickerIntent = contract.createIntent(application, input)
        }
    }
    private val owner = object : ActivityResultRegistryOwner {
        override val activityResultRegistry = registry
    }
    private val restoration = StateRestorationTester(compose)
    private lateinit var host: View

    private fun launchEditor(fontScale: Float = 1f) {
        val state = testState(application, application.routineRepository)
        state.openCreateRoutine(CreateRoutineDraft("Image test", listOf(RoutineStepContent("Take the cloth."))))
        restoration.setContent {
            host = LocalView.current
            CompositionLocalProvider(
                LocalActivityResultRegistryOwner provides owner,
                LocalDensity provides Density(LocalDensity.current.density, fontScale),
            ) {
                VisualRoutinesApp(state)
            }
        }
        // Add/remove is backed by an AndroidView; trigger it through its semantics.
        compose.onNodeWithTag("step-1-image-action").performScrollTo().performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasText(application.getString(R.string.select_local_image_action)) and isEnabled())
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun chooseImage() {
        compose.onNodeWithText(application.getString(R.string.select_local_image_action)).performScrollTo().performClick()
        val source = File(application.cacheDir, "synthetic-picker-image.png")
        Bitmap.createBitmap(80, 40, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.BLUE)
            source.outputStream().use { compress(Bitmap.CompressFormat.PNG, 100, it) }
            recycle()
        }
        compose.runOnIdle {
            registry.dispatchResult(requireNotNull(requestCode), Activity.RESULT_OK, Intent().setData(Uri.fromFile(source)))
        }
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(application.getString(R.string.selected_image_heading)).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun action(label: String) = compose.onNodeWithText(label).performScrollTo().assertIsDisplayed()

    private fun failure(message: String): Int {
        compose.waitUntil(5_000) { compose.onAllNodesWithText(message).fetchSemanticsNodes().isNotEmpty() }
        return compose.onNodeWithText(message).assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Assertive))
            .fetchSemanticsNode().id
    }

    private fun returnFile(file: File?) {
        action(application.getString(R.string.select_local_image_action)).performClick()
        compose.runOnIdle {
            if (file == null) registry.dispatchResult(requireNotNull(requestCode), Activity.RESULT_CANCELED, null)
            else registry.dispatchResult(requireNotNull(requestCode), Activity.RESULT_OK, Intent().setData(Uri.fromFile(file)))
        }
    }

    private fun enableReader() {
        shadowOf(application.getSystemService(AccessibilityManager::class.java)).apply {
            setEnabled(true)
            setTouchExplorationEnabled(true)
        }
    }

    private fun moveReaderTo(node: SemanticsNodeInteraction): Int {
        val id = node.assertIsDisplayed().fetchSemanticsNode().id
        compose.runOnIdle {
            val provider = requireNotNull(host.accessibilityNodeProvider)
            assertTrue(provider.performAction(id, AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null))
            assertTrue(host.hasReaderFocus(id))
        }
        return id
    }

    @Test @Config(qualifiers = "en-w412dp-h915dp-mdpi")
    fun writingKeepsInputButYieldsReaderFocusDuringTheKeyboardDelay() {
        enableReader()
        launchEditor()
        compose.onNodeWithTag("step-image-choices").performScrollToKey("everyday-keys")
        compose.onNode(hasContentDescription("Keys.", substring = true)).performClick()
        compose.onNode(hasContentDescription("The image needs a description", substring = true))
            .performScrollTo().performClick()
        val write = action("Write my own image description")
        val field = compose.onNodeWithText("You can now write your own description for the image in step 1.")
        compose.mainClock.autoAdvance = false
        try {
            write.performClick()
            compose.mainClock.advanceTimeBy(300)
            val fieldId = field.assertIsFocused().fetchSemanticsNode().id
            compose.runOnIdle { assertFalse(host.hasReaderFocus(fieldId)) }
            val other = moveReaderTo(compose.onNodeWithTag("step-1-description-action"))
            compose.mainClock.advanceTimeBy(1_200)
            field.assertIsFocused()
            compose.runOnIdle {
                assertTrue(host.hasReaderFocus(other))
                assertFalse(host.hasReaderFocus(fieldId))
            }
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    private fun imageButton() = (host as ViewGroup).descendants.filterIsInstance<android.widget.Button>().single()

    @Test @Config(qualifiers = "en-w800dp-h1280dp-mdpi")
    fun restoringAnImageRespectsANewerMoveBeforeTheNativeButtonIsLaidOut() {
        enableReader()
        launchEditor()
        compose.onNodeWithTag("step-image-choices").performScrollToKey("everyday-keys")
        compose.onNode(hasContentDescription("Keys.", substring = true)).performClick()
        val note = compose.onNodeWithText("Add note to step 1")
        for (move in listOf(false, true)) {
            compose.onNodeWithTag("step-1-image-action").performScrollTo().performClick()
            val restore = moveReaderTo(action("Restore image"))
            val other = note.assertIsDisplayed().fetchSemanticsNode().id
            compose.runOnIdle {
                val provider = requireNotNull(host.accessibilityNodeProvider)
                assertTrue(provider.performAction(restore, AccessibilityNodeInfo.ACTION_CLICK, null))
                if (move) {
                    assertTrue(provider.performAction(other, AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null))
                }
            }
            compose.runOnIdle {
                val button = imageButton()
                assertEquals("Remove image", button.text.toString())
                assertEquals(!move, button.isAccessibilityFocused)
                assertEquals(move, host.hasReaderFocus(other))
                // A direct provider action cannot clear a native View between test cases.
                if (!move) button.performAccessibilityAction(AccessibilityNodeInfo.ACTION_CLEAR_ACCESSIBILITY_FOCUS, null)
            }
        }
    }

    @Test @Config(qualifiers = "en-w800dp-h1280dp-mdpi")
    fun cancellingTheChooserRespectsANewerMoveToAddNote() {
        enableReader()
        launchEditor()
        val cancel = action(application.getString(R.string.cancel_image_choice_action))
        val note = compose.onNodeWithText("Add note to step 1")
        compose.mainClock.autoAdvance = false
        try {
            cancel.performClick()
            compose.mainClock.advanceTimeUntil(1_000) { note.isDisplayed() }
            compose.runOnIdle { assertFalse(imageButton().isAccessibilityFocused) }
            val other = moveReaderTo(note)
            compose.mainClock.advanceTimeBy(600)
            compose.runOnIdle {
                assertFalse(imageButton().isAccessibilityFocused)
                assertTrue(host.hasReaderFocus(other))
            }
        } finally {
            compose.mainClock.autoAdvance = true
        }
        compose.onNodeWithTag("step-1-image-action").performClick()
        action(application.getString(R.string.cancel_image_choice_action)).performClick()
        compose.runOnIdle { assertTrue(imageButton().isAccessibilityFocused) }
    }

    @Test @Config(qualifiers = "en-w360dp-h720dp-mdpi")
    fun readerGetsTheWholeFailureOncePerAttemptAfterThePickerReturns() {
        enableReader()
        launchEditor(2f)
        val choose = application.getString(R.string.select_local_image_action)
        val source = File(application.cacheDir, "absent-image.png")
        val error = application.getString(R.string.image_import_unreadable_error)
        val window = Shadow.extract<ShadowViewRootImpl>(host.rootView.parent)
        fun assertReaderTarget(message: String) {
            compose.waitUntil(5_000) { compose.onAllNodesWithText(message).fetchSemanticsNodes().isNotEmpty() }
            val notice = compose.onNodeWithText(message).assertIsDisplayed()
            val id = notice.fetchSemanticsNode().id
            compose.runOnIdle {
                val info = requireNotNull(host.accessibilityNodeProvider?.createAccessibilityNodeInfo(id))
                assertTrue(info.isVisibleToUser)
                assertEquals(message, info.text.toString())
                assertTrue(info.isAccessibilityFocused)
            }
            notice.assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.LiveRegion))
        }

        compose.runOnIdle { window.callWindowFocusChanged(false) }
        returnFile(source)
        compose.waitUntil(5_000) { compose.onAllNodesWithText(error).fetchSemanticsNodes().isNotEmpty() }
        compose.runOnIdle { window.callWindowFocusChanged(true) }
        assertReaderTarget(error)

        // The user can leave the notice, even when the lazy list recycles its first row.
        moveReaderTo(action(choose))
        val list = compose.onNodeWithTag("step-image-choices")
        list.performScrollToKey("everyday-keys")
        compose.onNodeWithText(error).assertIsNotDisplayed()
        list.performScrollToIndex(0)
        val revisited = compose.onNodeWithText(error).assertIsDisplayed().fetchSemanticsNode().id
        compose.runOnIdle { assertFalse(host.hasReaderFocus(revisited)) }

        returnFile(source)
        assertReaderTarget(error)
        pickerAvailable = false
        repeat(2) {
            action(choose).performClick()
            assertReaderTarget(application.getString(R.string.image_picker_unavailable))
        }
    }

    private fun checkEnglishImageFailures(replacing: Boolean, scale: Float) {
        val blocked = File(application.noBackupFilesDir, ImportedImageStore.DRAFT_DIRECTORY_NAME)
        assertTrue(blocked.createNewFile())
        launchEditor(scale)
        action("Choose a JPEG or PNG image. The routine uses a saved copy of the image. The original stays where it is.")
        if (replacing) {
            compose.onNodeWithTag("step-image-choices").performScrollToKey("everyday-keys")
            compose.onNode(hasContentDescription("Keys.", substring = true)).performClick()
            compose.onNode(hasContentDescription("The image needs a description", substring = true))
                .performScrollTo().performClick()
            action("Write my own image description").performClick()
            action("You can now write your own description for the image in step 1.").performTextInput("House keys.")
            action("Replace image").performClick()
        }

        fun checkFailure(cause: String, recovery: String) {
            val retained = if (replacing) " Your current image is still in place." else ""
            failure("$cause$retained $recovery")
            action("Cancel").assertIsEnabled()
        }

        val target = if (replacing) "the new image" else "this image"
        val source = File(application.cacheDir, "unreadable.png")
        returnFile(source)
        checkFailure("The app couldn’t save a copy of $target.", "Check the free space on your device and try again.")
        assertTrue(blocked.delete())
        returnFile(source)
        checkFailure("The app couldn’t open $target.", "Choose another image.")
        source.writeText("not an image")
        returnFile(source)
        checkFailure("The app doesn’t support this image format.", "Choose a JPEG or PNG image.")
        java.io.RandomAccessFile(source, "rw").use { it.setLength(ImportedImageStore.MAX_SOURCE_BYTES + 1) }
        returnFile(source)
        checkFailure(
            if (replacing) "The new image is too large." else "This image is too large.",
            "Choose a smaller image (up to 32 MB and 100 megapixels).",
        )
        pickerAvailable = false
        action("Choose from device").performClick()
        checkFailure("The app couldn’t open your device’s image picker.", "Choose an image from the list or go back to the step.")
        action("Cancel").performClick()
        action("Take the cloth.")
        if (replacing) {
            action("Keys")
            action("Image description for step 1").assert(hasText("House keys."))
        } else {
            compose.onNodeWithText("Selected image").assertDoesNotExist()
        }
    }

    @Test @Config(qualifiers = "w320dp-h640dp-mdpi")
    fun addingOnPhoneNeverSuggestsAnExistingImage() = checkEnglishImageFailures(false, 2f)

    @Test @Config(qualifiers = "w640dp-h320dp-land-mdpi")
    fun replacingOnWidePhoneKeepsTheImageAndDescription() = checkEnglishImageFailures(true, 2f)

    @Test @Config(qualifiers = "w800dp-h1280dp-mdpi")
    fun replacingOnTabletKeepsTheImageAndDescription() = checkEnglishImageFailures(true, 1f)

    @Test @Config(qualifiers = "w1280dp-h800dp-land-mdpi")
    fun addingOnWideTabletNeverSuggestsAnExistingImage() = checkEnglishImageFailures(false, 1f)

    @Test @Config(qualifiers = "fi-w360dp-h720dp-mdpi")
    fun photoExplainsDescriptionVisibilityWithAndWithoutAStepNote() {
        launchEditor(2f)
        chooseImage()
        val hint = application.getString(R.string.image_description_visibility)
        val choice = compose.onNode(hasContentDescription("Kyllä, kuva tarvitsee kuvauksen.", substring = true))
        assertTrue(action(hint).getUnclippedBoundsInRoot().bottom <= choice.getUnclippedBoundsInRoot().top)
        action("Lisää tarkennus askeleeseen 1").performClick()
        action("Tarkennus, askel 1").performTextReplacement("Sininen liina.")
        action(hint)
    }

    @Test @Config(qualifiers = "fi-w360dp-h720dp-mdpi")
    fun localHintSurvivesFocusButNeverBecomesTheDescriptionAndFailedReplacementKeepsTheImage() {
        launchEditor()
        returnFile(null)
        compose.onNodeWithText("Valitse kuva askeleeseen 1").assertIsDisplayed()
        chooseImage()
        val help = "Näkyykö kuvassa tässä koossa selvästi se, mitä haluat näyttää?"
        fun waitForPreview() = compose.waitUntil(5_000) {
            compose.onAllNodesWithText(help).fetchSemanticsNodes().isNotEmpty()
        }
        waitForPreview()
        val role = "Kyllä, kuva tarvitsee kuvauksen. Kirjoita lyhyesti, mitä kuvassa näkyy. Ruudunlukija lukee kuvauksen ääneen."
        compose.onNodeWithContentDescription(role).performScrollTo().performClick()
        compose.onNodeWithText("Kuvan kuvaus").assertDoesNotExist()
        val hint = "Kirjoita tähän kuvaus ennen rutiinin tallentamista."
        fun field() = action("Ääneen luettava kuvaus, askel 1")
        val placeholder = compose.onNodeWithText(hint, useUnmergedTree = true)
        field().assertIsNotFocused()
        placeholder.assertIsDisplayed()
        field().performClick()
        field().assertIsFocused()
        placeholder.assertIsDisplayed()
        field().performTextInput("S")
        placeholder.assertDoesNotExist()
        field().performTextClearance()
        placeholder.assertIsDisplayed()
        action("Tallenna").assertIsNotEnabled()
        field().performTextReplacement("Sininen liina.")
        val draft = File(application.noBackupFilesDir, ImportedImageStore.DRAFT_DIRECTORY_NAME)
            .walkTopDown().single { it.extension == "png" }
        val bytes = draft.readBytes()
        action("Vaihda kuva").performClick()
        returnFile(File(application.cacheDir, "missing.png"))
        val error = "Kuvaa ei vaihdettu (kuvaa ei voitu avata). Valitse toinen kuva."
        failure(error)
        restoration.emulateSavedInstanceStateRestore()
        failure(error)
        action("Palaa valitsematta kuvaa").performClick()
        action("Vaihda kuva").performClick()
        compose.onNodeWithText(error).assertDoesNotExist()
        returnFile(null)
        action("Palaa valitsematta kuvaa").performClick()
        assertArrayEquals(bytes, draft.readBytes())
        // Returning from the picker reloads the preview and restores the full accessibility label.
        waitForPreview()
        compose.onNodeWithContentDescription(role).assertIsSelected()
        field().assert(hasText("Sininen liina."))
        action("Tallenna").performClick()
        assertEquals(
            RoutineStepImage(RoutineImageSource.IMPORTED, draft.nameWithoutExtension,
                RoutineImageSemanticRole.INFORMATIVE, "Sininen liina."),
            application.routineRepository.loadCatalog().routines.first().steps.first().image,
        )
    }

    @Test @Config(qualifiers = "fi-w640dp-h320dp-land-mdpi")
    fun repeatedPickerFailureHasFreshFeedbackAndKeepsBothExitRoutesReachableAtLargeText() {
        launchEditor(2f)
        pickerAvailable = false
        val error = "Laitteen kuvanvalitsinta ei voitu avata. Voit silti valita kuvan tältä näytöltä tai palata valitsematta kuvaa."
        action("Valitse kuva laitteelta").performClick()
        val first = failure(error)
        action("Valitse kuva laitteelta").performClick()
        assertNotEquals(first, failure(error))
        action("Palaa valitsematta kuvaa").assertIsEnabled()
        compose.onNodeWithTag("step-image-choices").performScrollToKey("everyday-keys")
        compose.onNode(hasContentDescription("Avaimet.", substring = true)).performClick()
        compose.onNodeWithText("Avaimet").assertExists()
        action("Vaihda kuva").performClick()
        action("Valitse kuva laitteelta").performClick()
        failure(error)
        action("Palaa valitsematta kuvaa").performClick()
        compose.onNodeWithText("Avaimet").assertExists()
    }

    @Test @Config(qualifiers = "fi-w320dp-h640dp-mdpi")
    fun failedImportsExplainTheCauseAndRetryAfterStorageIsAvailable() {
        val drafts = File(application.noBackupFilesDir, ImportedImageStore.DRAFT_DIRECTORY_NAME)
        assertTrue(drafts.createNewFile())
        launchEditor(2f)
        val source = File(application.cacheDir, "invalid.png").apply { writeText("not an image") }
        returnFile(source)
        failure("Kuvaa ei lisätty (kopion tallennus epäonnistui). Tarkista laitteen vapaa tila ja yritä uudelleen.")
        assertTrue(drafts.delete())
        returnFile(source)
        failure("Kuvaa ei lisätty (kuvamuoto ei käy). Valitse JPEG- tai PNG-kuva.")
        java.io.RandomAccessFile(source, "rw").use { it.setLength(ImportedImageStore.MAX_SOURCE_BYTES + 1) }
        returnFile(source)
        failure("Kuvaa ei lisätty (kuva on liian suuri). Valitse pienempi kuva.")
        chooseImage()
        action("Vaihda kuva").performClick()
        returnFile(source)
        failure("Kuvaa ei vaihdettu (kuva on liian suuri). Valitse pienempi kuva.")
        source.writeText("not an image")
        returnFile(source)
        failure("Kuvaa ei vaihdettu (kuvamuoto ei käy). Valitse JPEG- tai PNG-kuva.")
        action("Palaa valitsematta kuvaa").performClick()
        compose.onNodeWithText("Valittu kuva").assertExists()
    }

    @Test @Config(qualifiers = "fi-w360dp-h720dp-mdpi")
    fun unavailableDevicePhotoUsesTheShortChoicesAndKeepsTheInstruction() {
        val state = testState(application, application.routineRepository)
        val missing = RoutineStepImage(RoutineImageSource.IMPORTED, java.util.UUID.randomUUID().toString(),
            RoutineImageSemanticRole.INFORMATIVE, "Sininen liina.")
        state.openCreateRoutine(CreateRoutineDraft("Siivous", listOf(RoutineStepContent("Ota liina.", image = missing))))
        compose.setContent { VisualRoutinesApp(state) }
        action("Kuvaa ei voida näyttää.")
        action("Askelohje on edelleen käytössä.")
        compose.onNodeWithText("Näkyykö kuvassa tässä koossa", substring = true).assertDoesNotExist()
        compose.onNodeWithContentDescription("Kyllä, kuva tarvitsee kuvauksen. Kirjoita lyhyesti, mitä kuvassa näkyy.")
            .assertIsSelected()
        compose.onNodeWithContentDescription("Ei, askelohje riittää. Ruudunlukija ohittaa kuvan.")
            .performScrollTo().performClick()
        action("Tallenna").performClick()
        val step = application.routineRepository.loadCatalog().routines.first().steps.first()
        assertEquals("Ota liina.", step.instruction)
        assertEquals(missing.copy(semanticRole = RoutineImageSemanticRole.REDUNDANT), step.image)
    }

    @Test @Config(qualifiers = "w320dp-h640dp-mdpi")
    fun missingBuiltInImageAllowsRemovingOnlyThePersonalDescription() {
        val state = testState(application, application.routineRepository)
        val missing = RoutineStepImage(RoutineImageSource.BUNDLED, "missing-bundled-image",
            RoutineImageSemanticRole.INFORMATIVE, "Keys on the hook.")
        val step = RoutineStepContent("Take your keys.", note = "House key and bike key.", image = missing)
        state.openCreateRoutine(CreateRoutineDraft("Leaving home", listOf(step)))
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                VisualRoutinesApp(state)
            }
        }
        action("Image description for step 1").assert(hasText("Keys on the hook."))
        action("You can still follow the step using the written instruction.")
        compose.onNodeWithText("Use bundled description").assertDoesNotExist()
        action("Remove my image description").performClick()
        compose.onNodeWithText("Image description for step 1").assertDoesNotExist()
        action("Write my own image description").assertHasClickAction()
        action("Step 1").assert(hasText(step.instruction))
        action("Note for step 1").assert(hasText("House key and bike key."))
    }

    private fun checkEditorLayout(name: String, fontScale: Float = 1f) {
        launchEditor(fontScale)
        chooseImage()
        // The heading can appear while the preview is still loading.
        val previewHelp = "Can you see the important details clearly at this size?"
        compose.waitUntil(5_000) { compose.onAllNodesWithText(previewHelp).fetchSemanticsNodes().isNotEmpty() }
        action(previewHelp)
        action(application.getString(R.string.image_description_visibility))
        compose.onNode(hasContentDescription("The image needs a description", substring = true))
            .performScrollTo().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick) { it() }
        compose.onNodeWithText("Screen reader use").performScrollTo()
        if (System.getenv("VR_CAPTURE_LOCAL_IMAGE_PREVIEWS") == "1") {
            val output = File("build/reports/local-user-images/$name.png")
            requireNotNull(output.parentFile).mkdirs()
            compose.onRoot().captureRoboImage(output.absolutePath)
        }
        compose.onNodeWithText("Image description for step 1").performScrollTo().performTextInput("Blue cloth beside the sink.")
        compose.onNodeWithText("Save").performScrollTo().assertIsDisplayed().assertIsEnabled()
    }

    @Test @Config(qualifiers = "w412dp-h915dp-mdpi")
    fun phonePortraitLayout() = checkEditorLayout("phone-portrait")

    @Test @Config(qualifiers = "w915dp-h412dp-mdpi")
    fun phoneLandscapeLayout() = checkEditorLayout("phone-landscape")

    @Test @Config(qualifiers = "w800dp-h1280dp-mdpi")
    fun tabletPortraitLayout() = checkEditorLayout("tablet-portrait")

    @Test @Config(qualifiers = "w1280dp-h800dp-mdpi")
    fun tabletLandscapeLayout() = checkEditorLayout("tablet-landscape")

    @Test @Config(qualifiers = "w412dp-h915dp-mdpi")
    fun phoneLargeTextLayout() = checkEditorLayout("phone-large-text", 2f)

    @Test @Config(qualifiers = "w915dp-h412dp-mdpi")
    fun phoneLandscapeLargeTextLayout() = checkEditorLayout("phone-landscape-large-text", 2f)

    @Test fun pickerIsLocalSingleImageAndCancellationPreservesEditor() {
        val settings = SharedPreferencesSettingsStore(application)
        settings.save(settings.load().copy(technicalErrorLoggingEnabled = true))
        launchEditor()
        compose.onNodeWithText("Choose from device").performClick()
        assertEquals(Intent.ACTION_OPEN_DOCUMENT, pickerIntent?.action)
        assertTrue(pickerIntent!!.getBooleanExtra(Intent.EXTRA_LOCAL_ONLY, false))
        assertFalse(pickerIntent!!.getBooleanExtra(Intent.EXTRA_ALLOW_MULTIPLE, false))
        assertArrayEquals(arrayOf("image/jpeg", "image/png"), pickerIntent!!.getStringArrayExtra(Intent.EXTRA_MIME_TYPES))
        compose.runOnIdle {
            registry.dispatchResult(requireNotNull(requestCode), Activity.RESULT_CANCELED, null)
        }
        compose.onNodeWithText("Cancel").performScrollTo().performClick()
        compose.onNodeWithText("Take the cloth.").assertExists()
        compose.onNodeWithText("Save").performScrollTo().assertIsEnabled()
        assertTrue(ShadowLog.getLogsForTag(LogcatRoutineSaveFailureSink.TAG).isEmpty())
    }

    @Test fun unreadablePickerResultKeepsTheExistingErrorAndUnfinishedEditor() {
        val settings = SharedPreferencesSettingsStore(application)
        settings.save(settings.load().copy(technicalErrorLoggingEnabled = true))
        launchEditor()
        compose.onNodeWithText("Choose from device").performClick()
        val missing = File(application.cacheDir, "missing-person@example.invalid.png")
        compose.runOnIdle {
            registry.dispatchResult(requireNotNull(requestCode), Activity.RESULT_OK, Intent().setData(Uri.fromFile(missing)))
        }
        val message = application.getString(R.string.image_import_unreadable_error)
        compose.waitUntil(5_000) { compose.onAllNodesWithText(message).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(message).assertIsDisplayed()
        val entry = ShadowLog.getLogsForTag(LogcatRoutineSaveFailureSink.TAG).single()
        assertEquals("image_import operation=import kind=unreadable outcome=failed", entry.msg)
        assertNull(entry.throwable)
        compose.onNodeWithText("Cancel").performScrollTo().performClick()
        compose.onNodeWithText("Take the cloth.").assertExists()
        compose.onNodeWithText("Image test").assertExists()
        compose.onNodeWithText("Save").performScrollTo().assertIsEnabled()
    }

    @Test fun publicationFailurePreservesTheUnfinishedEditorAndAllowsSavingAgain() {
        val settings = SharedPreferencesSettingsStore(application)
        settings.save(settings.load().copy(technicalErrorLoggingEnabled = true))
        launchEditor()
        chooseImage()
        compose.onNode(hasContentDescription("The image needs a description", substring = true)).performScrollTo().performClick()
        compose.onNodeWithText("Image description for step 1").performScrollTo().performTextInput("Blue cloth beside the sink.")
        val draft = File(application.noBackupFilesDir, ImportedImageStore.DRAFT_DIRECTORY_NAME)
            .walkTopDown().single { it.isFile && it.extension == "png" }
        val bytes = draft.readBytes()
        val destination = File(application.filesDir, ImportedImageStore.DIRECTORY_NAME).apply { mkdirs() }
        val blocker = File(destination, draft.name).apply { mkdir(); File(this, "blocker").writeText("Synthetic fault") }
        compose.onNodeWithText("Save").performScrollTo().performClick()
        compose.onNodeWithText("Save").assertIsEnabled()
        val failure = "The app could not save the routine. You can try again or keep editing."
        compose.onNodeWithText(failure).assertIsDisplayed()
        assertArrayEquals(bytes, draft.readBytes())
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithText(failure).assertExists()
        compose.onNodeWithText("Image test").assertExists()
        compose.onNodeWithText("Take the cloth.").assertExists()
        compose.onNodeWithText("Blue cloth beside the sink.").assertExists()
        val entry = ShadowLog.getLogsForTag(LogcatRoutineSaveFailureSink.TAG).single()
        assertEquals("image_publish outcome=failed", entry.msg)
        assertNull(entry.throwable)
        assertTrue(blocker.deleteRecursively())
        compose.onNodeWithText("Save").performScrollTo().assertIsEnabled().performClick()
        compose.onNodeWithText(failure).assertDoesNotExist()
        val image = application.routineRepository.loadCatalog().routines.first().steps.first().image
        assertEquals(draft.nameWithoutExtension, image?.assetId)
        assertEquals("Blue cloth beside the sink.", image?.descriptionOverride)
        assertArrayEquals(bytes, File(destination, draft.name).readBytes())
        assertFalse(draft.exists())
        assertEquals(1, ShadowLog.getLogsForTag(LogcatRoutineSaveFailureSink.TAG).size)
    }

    @Test fun exitQuestionRetainsIncompleteImportedImageUntilDiscardIsConfirmed() {
        launchEditor()
        chooseImage()
        val draft = File(application.noBackupFilesDir, ImportedImageStore.DRAFT_DIRECTORY_NAME)
            .walkTopDown().single { it.isFile && it.extension == "png" }
        val bytes = draft.readBytes()
        compose.onNodeWithText("Save").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText("Cancel").performScrollTo().performClick()
        compose.onNodeWithText("Keep editing").performScrollTo().performClick()
        assertArrayEquals(bytes, draft.readBytes())
        compose.onNodeWithText("Cancel").performScrollTo().performClick()
        compose.onNodeWithText("Leave without saving").performScrollTo().performClick()
        compose.onNodeWithText("Image test").assertDoesNotExist()
        assertFalse(draft.exists())
        assertTrue(application.routineRepository.loadCatalog().userRoutineIds.isEmpty())
    }

    @Test fun informativeImageRequiresDescriptionAndRestoresUnfinishedDraft() {
        launchEditor()
        chooseImage()
        compose.onNodeWithText("Save").performScrollTo().assertIsNotEnabled()
        compose.onNode(hasContentDescription("The image needs a description", substring = true)).performScrollTo().performClick()
        compose.onNodeWithText("Image description for step 1").performScrollTo().performTextInput("Blue cloth beside the sink.")
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("Blue cloth beside the sink.").assertExists()
        compose.onNodeWithText("Save").performScrollTo().assertIsEnabled().performClick()
        val image = application.routineRepository.loadCatalog().routines.first().steps.first().image
        assertEquals(RoutineImageSource.IMPORTED, image?.source)
        assertEquals("Blue cloth beside the sink.", image?.descriptionOverride)
        assertNotNull(application.importedImages.decode(requireNotNull(image).assetId, 400))
    }

    @Test fun removedImportSurvivesRecreationAndCanceledOrUnreadablePickerResults() {
        launchEditor()
        chooseImage()
        compose.onNode(hasContentDescription("The image needs a description", substring = true)).performScrollTo().performClick()
        compose.onNodeWithText("Image description for step 1").performScrollTo().performTextInput("Blue cloth.")
        val draft = File(application.noBackupFilesDir, ImportedImageStore.DRAFT_DIRECTORY_NAME)
            .walkTopDown().single { it.isFile && it.extension == "png" }
        val bytes = draft.readBytes()
        val imageAction = compose.onNodeWithTag("step-1-image-action")
        imageAction.performScrollTo().performClick()
        imageAction.performScrollTo().performClick()
        restoration.emulateSavedInstanceStateRestore()
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasText("Choose from device") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Choose from device").performClick()
        compose.runOnIdle { registry.dispatchResult(requireNotNull(requestCode), Activity.RESULT_CANCELED, null) }
        compose.onNodeWithText("Choose from device").performClick()
        val missing = File(application.cacheDir, "missing.png")
        compose.runOnIdle {
            registry.dispatchResult(requireNotNull(requestCode), Activity.RESULT_OK, Intent().setData(Uri.fromFile(missing)))
        }
        val error = application.getString(R.string.image_import_unreadable_error)
        compose.waitUntil(5_000) { compose.onAllNodesWithText(error).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Cancel").performScrollTo().performClick()
        compose.onNodeWithText("Restore image").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Restored the image to step 1.").assertIsDisplayed()
        compose.onNodeWithText("Blue cloth.").assertExists()
        assertArrayEquals(bytes, draft.readBytes())
        compose.onNodeWithText("Save").performScrollTo().performClick()
        val saved = application.routineRepository.loadCatalog().routines.first().steps.first().image
        assertEquals(
            RoutineStepImage(
                RoutineImageSource.IMPORTED, draft.nameWithoutExtension, RoutineImageSemanticRole.INFORMATIVE, "Blue cloth.",
            ),
            saved,
        )
        assertFalse(draft.exists())
    }

    @Test fun redundantImageCanSaveWithoutDescription() {
        launchEditor()
        chooseImage()
        compose.onNode(hasContentDescription("The step instruction is enough", substring = true)).performScrollTo().performClick()
        compose.onNodeWithText("Save").performScrollTo().assertIsEnabled().performClick()
        val image = application.routineRepository.loadCatalog().routines.first().steps.first().image
        assertEquals(RoutineImageSemanticRole.REDUNDANT, image?.semanticRole)
        assertNull(image?.descriptionOverride)
    }
}
