package io.github.ewoc2026.visualroutines

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Local startup/persistence evidence; no real package upgrade or device transfer is claimed. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ErrorLogIntroductionTest {
    private val app get() = ApplicationProvider.getApplicationContext<VisualRoutinesApplication>()
    private val preferences get() = app.getSharedPreferences("home_settings", Context.MODE_PRIVATE)
    private fun store() = SharedPreferencesSettingsStore(app)
    private fun launch() = VisualRoutinesViewModel.Factory(app).create(VisualRoutinesViewModel::class.java).state.awaitProgress()
    private fun installTimes(first: Long, last: Long) {
        shadowOf(app.packageManager).getInternalMutablePackageInfo(app.packageName).apply {
            firstInstallTime = first
            lastUpdateTime = last
        }
    }

    @Test fun onlyConfirmedFreshInstallationOffersTheChoiceWithoutEnablingLogging() {
        for ((first, last) in listOf(100L to 100L, 100L to 200L, 200L to 100L, 0L to 0L, -1L to -1L)) {
            assertTrue(preferences.edit().clear().commit())
            installTimes(first, last)
            store().prepareErrorLogIntroduction()
            assertEquals(first == 100L && last == 100L, store().load().errorLogIntroductionPending)
            assertFalse(store().load().technicalErrorLoggingEnabled)
            assertEquals(setOf("error_log_introduction_pending"), preferences.all.keys)
        }
    }

    @Test fun factoryShowsFreshChoiceAndInterruptionSurvivesRestartAndPackageUpdate() {
        installTimes(100, 100)
        val first = launch()
        assertEquals(AppScreen.ErrorLogIntroduction, first.screen)
        val before = preferences.all.toMap()
        assertFalse(first.homeSettings.technicalErrorLoggingEnabled)
        assertEquals(AppScreen.ErrorLogIntroduction, launch().screen)
        installTimes(100, 200)
        val restarted = launch()
        assertEquals(AppScreen.ErrorLogIntroduction, restarted.screen)
        assertFalse(restarted.homeSettings.technicalErrorLoggingEnabled)
        assertEquals(before, preferences.all)
    }

    @Test fun existingSettingsFilesOrProgressSkipWithoutOverwritingTheirData() {
        installTimes(100, 100)
        for (enabled in listOf(false, true)) {
            assertTrue(preferences.edit().clear().putBoolean("technical_error_logging_enabled", enabled)
                .putBoolean("allow_routine_editing", false).putString("future_key", "keep").commit())
            val before = preferences.all.toMap()
            store().prepareErrorLogIntroduction()
            assertEquals(before + ("error_log_introduction_pending" to false), preferences.all)
            assertEquals(enabled, store().load().technicalErrorLoggingEnabled)
        }
        for (name in listOf("routines.json", "routines.json.bak", "routines.json.new", "progress.json",
            "progress.json.bak", "progress.json.new", "user_images/retained.png")) {
            assertTrue(preferences.edit().clear().commit())
            val file = File(app.filesDir, name).apply { parentFile!!.mkdirs(); writeText("retained bytes") }
            store().prepareErrorLogIntroduction()
            assertFalse(store().load().errorLogIntroductionPending)
            assertEquals("retained bytes", file.readText())
            assertTrue(file.delete())
            if (file.parentFile != app.filesDir) assertTrue(file.parentFile!!.delete())
        }
        assertTrue(preferences.edit().clear().commit())
        val progress = app.getSharedPreferences("active_routine", Context.MODE_PRIVATE)
        assertTrue(progress.edit().putString("routine_id", "prepare-for-exercise").commit())
        val before = progress.all.toMap()
        store().prepareErrorLogIntroduction()
        assertFalse(store().load().errorLogIntroductionPending)
        assertEquals(before, progress.all)
    }

    @Test fun bothExplicitDecisionsPersistAndTheSettingsChoiceStillWorks() {
        for (enabled in listOf(true, false)) {
            store().save(HomeSettings(errorLogIntroductionPending = true))
            val state = launch()
            state.completeErrorLogIntroduction(enabled)
            assertEquals(AppScreen.Home, state.screen)
            assertEquals(HomeSettings(technicalErrorLoggingEnabled = enabled), store().load())
            val restarted = launch()
            assertEquals(AppScreen.Home, restarted.screen)
            restarted.openErrorLogSettings()
            restarted.updateTechnicalErrorLogging(!enabled)
            assertEquals(HomeSettings(technicalErrorLoggingEnabled = !enabled), launch().homeSettings)
        }
    }

    @Test fun anOldVersionUpgradePreservesRoutinesProgressAndSettingsAndSkipsTheChoice() {
        val personalId = UUID.randomUUID().toString()
        app.routineRepository.createRoutine(personalId, "My routine", listOf(RoutineStepContent("My step")))
        val example = resourceExamples().single { it.id == "prepare-for-exercise" }
        val original = ActiveSession(example.id, example.steps[1].id, bundledContentLanguage = "en")
        app.seedLegacy(original)
        assertTrue(preferences.edit().clear().putBoolean("show_example_routines", false)
            .putBoolean("allow_routine_editing", false).putString("appearance_mode", "dark")
            .putString("dark_theme_style", "black").commit())
        val routineFile = JsonRoutineStore.appPrivateFile(app.filesDir)
        val bytes = routineFile.readBytes()
        val progress = app.getSharedPreferences("active_routine", Context.MODE_PRIVATE).all.toMap()
        installTimes(100, 200)
        val state = launch()
        assertEquals(AppScreen.Home, state.screen)
        assertEquals(HomeSettings(false, false, AppearanceMode.Dark, DarkThemeStyle.Black), state.homeSettings)
        assertEquals(original, state.activeSession)
        assertEquals(listOf(personalId), state.homeRoutines.map { it.id })
        assertArrayEquals(bytes, routineFile.readBytes())
        assertTrue(progress.isNotEmpty())
        assertTrue(app.getSharedPreferences("active_routine", Context.MODE_PRIVATE).all.isEmpty())
        assertEquals(original, app.savedRuns().getValue(example.id).session)
        assertEquals(AppScreen.Home, launch().screen)
    }

    @Test fun missingPackageMetadataAndMalformedMarkerCannotEnableOrReshowTheChoice() {
        val context = object : android.content.ContextWrapper(app) {
            override fun getPackageName() = "nonexistent.test.package"
        }
        SharedPreferencesSettingsStore(context).prepareErrorLogIntroduction()
        assertFalse(store().load().errorLogIntroductionPending)
        for (value in listOf("true", 1, setOf("true"))) {
            val edit = preferences.edit().clear()
            when (value) {
                is String -> edit.putString("error_log_introduction_pending", value)
                is Int -> edit.putInt("error_log_introduction_pending", value)
                else -> edit.putStringSet("error_log_introduction_pending", setOf("true"))
            }
            assertTrue(edit.commit())
            val before = preferences.all.toMap()
            store().prepareErrorLogIntroduction()
            assertFalse(store().load().errorLogIntroductionPending)
            assertFalse(store().load().technicalErrorLoggingEnabled)
            assertEquals(before, preferences.all)
        }
    }

    @Test fun staleOrPermissionlessIntroductionActionsCannotChangeLogging() {
        for (settings in listOf(HomeSettings(), HomeSettings(errorLogIntroductionPending = true, allowRoutineEditing = false),
            HomeSettings(errorLogIntroductionPending = true, technicalErrorLoggingEnabled = true))) {
            val store = InMemorySettingsStore(settings)
            val state = testState(FakeSessionStore(), routineRepository = resourceExampleRepository(), settingsStore = store)
            assertEquals(AppScreen.Home, state.screen)
            state.completeErrorLogIntroduction(!settings.technicalErrorLoggingEnabled)
            assertEquals(settings, store.load())
        }
        store().save(HomeSettings(errorLogIntroductionPending = true))
        val state = launch()
        state.openSettings()
        val before = store().load()
        state.completeErrorLogIntroduction(true)
        assertEquals(before, store().load())
        assertEquals(AppScreen.Settings, state.screen)
    }
}
