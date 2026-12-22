package io.github.ewoc2026.visualroutines

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Exercises the real typed preferences and fresh store/state owners, without a device. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SharedPreferencesSettingsStoreTest {
    private val application get() = ApplicationProvider.getApplicationContext<VisualRoutinesApplication>()
    private val preferences get() = application.getSharedPreferences("home_settings", Context.MODE_PRIVATE)
    private fun store() = SharedPreferencesSettingsStore(application)
    private fun freshState() = testState(
        application, application.routineRepository, store(),
    )

    @Test fun aFreshReadUsesDefaultsWithoutCreatingPreferences() {
        assertEquals(HomeSettings(), store().load())
        assertEquals(HomeSettings(), freshState().homeSettings)
        assertTrue(preferences.all.isEmpty())
    }

    @Test fun oldTwoKeySettingsKeepTheirValuesWithoutWritingNewKeysOnRead() {
        for (examples in listOf(false, true)) for (editing in listOf(false, true)) {
            assertTrue(preferences.edit().clear()
                .putBoolean("show_example_routines", examples)
                .putBoolean("allow_routine_editing", editing).commit())
            val before = preferences.all.toMap()
            assertEquals(HomeSettings(examples, editing), freshState().homeSettings)
            assertEquals(before, preferences.all)
        }
    }

    @Test fun allSixPairsRoundTripWithStableTokensAndExistingSettings() {
        val modes = listOf("system" to AppearanceMode.System, "light" to AppearanceMode.Light, "dark" to AppearanceMode.Dark)
        val styles = listOf("standard" to DarkThemeStyle.Standard, "black" to DarkThemeStyle.Black)
        assertTrue(preferences.edit().putString("unrelated_future_key", "keep").commit())
        for ((modeToken, mode) in modes) for ((styleToken, style) in styles) {
            val settings = HomeSettings(false, false, mode, style)
            store().save(settings)
            assertEquals(modeToken, preferences.getString("appearance_mode", null))
            assertEquals(styleToken, preferences.getString("dark_theme_style", null))
            assertEquals(settings, store().load())
            assertEquals(settings, freshState().homeSettings)
            assertEquals("keep", preferences.getString("unrelated_future_key", null))
        }
    }

    @Test fun technicalLoggingRequiresAnExplicitBooleanTrueWithoutRewritingOlderSettings() {
        val saved = HomeSettings(false, false, AppearanceMode.Dark, DarkThemeStyle.Black,
            showEditingAccessGuidance = false, collapsedTips = setOf("editing"))
        store().save(saved)
        for (value in listOf(null, false, true, "true", 1, setOf("true"))) {
            val editor = preferences.edit()
            editor.putFixture("technical_error_logging_enabled", value)
            assertTrue(editor.commit())
            val before = preferences.all.toMap()
            assertEquals(saved.copy(technicalErrorLoggingEnabled = value == true), freshState().homeSettings)
            assertEquals(before, preferences.all)
        }
    }

    @Test fun technicalLoggingChoiceSurvivesFreshStoresAndOtherSettingsChanges() {
        val store = store()
        store.save(store.load().copy(technicalErrorLoggingEnabled = true))
        val state = freshState()
        state.updateAllowRoutineEditing(false)
        state.updateAppearanceMode(AppearanceMode.Dark)
        state.updateTipExpanded(AppTip.Editing, false)
        state.dismissEditingAccessGuidance(showNextTime = false)
        assertTrue(freshState().homeSettings.technicalErrorLoggingEnabled)
        val before = state.homeSettings
        store.save(before.copy(technicalErrorLoggingEnabled = false))
        assertEquals(before.copy(technicalErrorLoggingEnabled = false), freshState().homeSettings)
    }

    @Test fun existingSettingsReceiveGuidanceAndExpandedTipsWithoutRewritingPreferences() {
        assertTrue(preferences.edit().putBoolean("allow_routine_editing", false)
            .putBoolean("show_example_routines", false)
            .putString("appearance_mode", "dark").putString("dark_theme_style", "black").commit())
        val before = preferences.all.toMap()
        val state = freshState()
        assertTrue(state.showEditingAccessGuidance)
        assertTrue(state.isTipExpanded(AppTip.Editing))
        assertEquals(HomeSettings(false, false, AppearanceMode.Dark, DarkThemeStyle.Black), state.homeSettings)
        assertEquals(before, preferences.all)
        assertTrue(preferences.edit().putString("show_editing_access_guidance", "wrong type")
            .putBoolean("collapsed_tips", false).commit())
        val invalid = preferences.all.toMap()
        assertTrue(freshState().showEditingAccessGuidance)
        assertTrue(freshState().isTipExpanded(AppTip.Editing))
        assertEquals(invalid, preferences.all)
    }

    @Test fun guidanceAndTipChoicesSurviveFreshStoresWithoutChangingEditingPermission() {
        val saved = HomeSettings(false, false, AppearanceMode.Light, DarkThemeStyle.Black,
            collapsedTips = setOf("future_tip"))
        store().save(saved)
        val state = freshState().apply { openSettings() }
        state.dismissEditingAccessGuidance(showNextTime = true)
        assertFalse(state.showEditingAccessGuidance)
        assertEquals(saved, freshState().homeSettings)
        assertTrue(freshState().showEditingAccessGuidance)
        state.openEditingSettings()
        state.backToSettings()
        assertFalse(state.showEditingAccessGuidance)
        state.backHome()
        state.openSettings()
        assertTrue(state.showEditingAccessGuidance)
        state.dismissEditingAccessGuidance(showNextTime = false)
        state.updateTipExpanded(AppTip.Editing, false)
        val expected = saved.copy(showEditingAccessGuidance = false, collapsedTips = setOf("future_tip", "editing"))
        assertEquals(expected, freshState().homeSettings)
        assertFalse(freshState().showEditingAccessGuidance)
        assertFalse(freshState().isTipExpanded(AppTip.Editing))
        val restored = freshState()
        restored.updateTipExpanded(AppTip.Editing, true)
        assertEquals(saved.copy(showEditingAccessGuidance = false), freshState().homeSettings)
    }

    @Test fun invalidFieldsDefaultIndependentlyAndReadsNeverRewriteThem() {
        val modes = listOf(null, "system", "light", "dark", "future", "", "DARK", true, 42, setOf("dark"))
        val styles = listOf(null, "standard", "black", "future", "", "BLACK", false, 42L, setOf("black"))
        for (mode in modes) for (style in styles) {
            val edit = preferences.edit().clear()
                .putBoolean("show_example_routines", false)
                .putBoolean("allow_routine_editing", false)
            edit.putFixture("appearance_mode", mode)
            edit.putFixture("dark_theme_style", style)
            assertTrue(edit.commit())
            val before = preferences.all.toMap()
            val expected = HomeSettings(
                false, false,
                when (mode) { "light" -> AppearanceMode.Light; "dark" -> AppearanceMode.Dark; else -> AppearanceMode.System },
                if (style == "black") DarkThemeStyle.Black else DarkThemeStyle.Standard,
            )
            assertEquals("mode=$mode style=$style", expected, store().load())
            assertEquals(expected, freshState().homeSettings)
            assertEquals(before, preferences.all)
        }
    }

    @Test fun independentUpdatesRetainStyleAndBothExistingSettings() {
        val state = freshState()
        state.updateShowExampleRoutines(false)
        state.updateDarkThemeStyle(DarkThemeStyle.Black)
        state.updateAppearanceMode(AppearanceMode.Light)
        assertEquals(HomeSettings(false, true, AppearanceMode.Light, DarkThemeStyle.Black), freshState().homeSettings)
        state.updateAllowRoutineEditing(false)
        for (style in listOf(DarkThemeStyle.Standard, DarkThemeStyle.Black)) {
            state.updateDarkThemeStyle(style)
            val expected = HomeSettings(false, false, AppearanceMode.Light, style)
            assertEquals(expected, state.homeSettings)
            assertEquals(expected, store().load())
            assertEquals(expected, freshState().homeSettings)
        }
        state.updateAppearanceMode(AppearanceMode.Dark)
        state.updateAllowRoutineEditing(true)
        state.updateShowExampleRoutines(true)
        assertEquals(HomeSettings(true, true, AppearanceMode.Dark, DarkThemeStyle.Black), freshState().homeSettings)
        state.updateAppearanceMode(AppearanceMode.System)
        state.updateDarkThemeStyle(DarkThemeStyle.Standard)
        assertEquals(HomeSettings(), freshState().homeSettings)
    }

    @Test fun appearanceUpdatesPreserveCatalogImportedImageProgressAndEditorScreen() {
        val draftId = UUID.randomUUID().toString()
        val routineId = UUID.randomUUID().toString()
        val source = File(application.cacheDir, "appearance-source.png")
        Bitmap.createBitmap(40, 20, Bitmap.Config.ARGB_8888).apply {
            eraseColor(android.graphics.Color.BLUE)
            source.outputStream().use { assertTrue(compress(Bitmap.CompressFormat.PNG, 100, it)) }
            recycle()
        }
        val images = application.importedImages
        images.beginDraft(draftId, emptySet())
        val imageId = images.importImage(draftId) { source.inputStream() }
        application.routineRepository.createRoutine(routineId, "Saved routine", listOf(
            RoutineStepContent("First step.", image = RoutineStepImage(
                RoutineImageSource.IMPORTED, imageId, RoutineImageSemanticRole.INFORMATIVE, "Blue cloth.",
            )),
            RoutineStepContent("Second step."),
        ))
        images.finishDraft(draftId)
        val state = freshState()
        state.openHomeWithPausedSession(routineId, 2)
        val progress = state.activeSession
        val savedProgress = application.savedRuns()
        val catalog = JsonRoutineStore.appPrivateFile(application.filesDir)
        val catalogBytes = catalog.readBytes()
        val image = File(application.filesDir, "${ImportedImageStore.DIRECTORY_NAME}/$imageId.png")
        val imageBytes = image.readBytes()
        state.openCreateRoutine(CreateRoutineDraft("Unsaved draft", listOf(RoutineStepContent("Keep this note.", note = "Notes."))))
        val editor = state.screen
        for (mode in AppearanceMode.entries) {
            state.updateAppearanceMode(mode)
            for (style in DarkThemeStyle.entries) {
                state.updateDarkThemeStyle(style)
                assertEquals(HomeSettings(appearanceMode = mode, darkThemeStyle = style), freshState().homeSettings)
                assertEquals(editor, state.screen)
                assertEquals(progress, state.activeSession)
                assertEquals(progress, freshState().activeSession)
                assertEquals(savedProgress, application.savedRuns())
                assertArrayEquals(catalogBytes, catalog.readBytes())
                assertArrayEquals(imageBytes, image.readBytes())
            }
        }
    }

    private fun SharedPreferences.Editor.putFixture(key: String, value: Any?) {
        when (value) {
            null -> remove(key)
            is String -> putString(key, value)
            is Boolean -> putBoolean(key, value)
            is Int -> putInt(key, value)
            is Long -> putLong(key, value)
            is Set<*> -> putStringSet(key, value.filterIsInstance<String>().toSet())
            else -> error("Unsupported fixture")
        }
    }
}
