package io.github.ewoc2026.visualroutines

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.os.Build
import android.os.LocaleList
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.edit
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowBuild

/** AppCompat skips the device context wrapper on Robolectric. Initialize it before Compose
 * checks the fingerprint for its own main-thread synchronization. */
internal fun enableSeparateActivityResources() {
    val fingerprint = Build.FINGERPRINT
    try {
        ShadowBuild.setFingerprint("app-language-context")
        AppCompatDelegate.create(Activity(), null)
    } finally {
        ShadowBuild.setFingerprint(fingerprint)
    }
}

/** Exercise the real activity, the process catalog and the saved run as separate language owners. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "fi-rFI")
class AppLanguageActivityTest {
    private val app get() = ApplicationProvider.getApplicationContext<VisualRoutinesApplication>()
    private val languages get() = app.getSharedPreferences("app_language", Context.MODE_PRIVATE)
    private val MainActivity.state get() = ViewModelProvider(this)[VisualRoutinesViewModel::class.java].state

    @Before fun useSeparateActivityResources() = enableSeparateActivityResources()

    @After fun resetProcessPreference() {
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())
    }

    @Test @Config(sdk = [23, 29, 32, 33, 35])
    fun changingDeviceLanguageWhileRunningChangesControlsButKeepsTheStepAndMarks() {
        Robolectric.buildActivity(MainActivity::class.java).setup().use { activity ->
            val state = activity.get().state.awaitProgress()
            state.completeErrorLogIntroduction(false)
            val original = state.exampleRoutines.first()
            assertEquals("Liinavaatteiden vaihto", original.name)
            state.startRoutine(original.id)
            state.awaitProgress()
            state.done()
            state.awaitProgress()
            state.skip()
            state.awaitProgress()
            state.previous()
            state.awaitProgress()
            val saved = requireNotNull(state.activeSession)
            assertEquals(original.steps[1].id, saved.currentStepId)
            assertEquals(mapOf(original.steps[0].id to StepStatus.DONE,
                original.steps[1].id to StepStatus.SKIPPED), saved.statuses)
            assertEquals("Tehty", activity.get().getString(R.string.done_action))
            // Change device resources, including the application context, before recreating the UI.
            RuntimeEnvironment.setQualifiers("en-rGB")
            assertEquals("Done", app.getString(R.string.done_action))
            activity.recreate()
            assertSame(state, activity.get().state)
            assertEquals(AppScreen.Runner, state.screen)
            assertEquals("Done", activity.get().getString(R.string.done_action))
            assertEquals("Change bed linen", state.exampleRoutines.first().name)
            assertEquals(original, state.routine(original.id))
            assertEquals(saved, state.activeSession)
            assertEquals(saved, app.savedRuns().values.single().session)
        }
    }

    @Test @Config(sdk = [23, 29, 32])
    fun olderAndroidPersistsEnglishAndUsesItForNewContentWithoutRewritingThePausedRun() {
        Robolectric.buildActivity(MainActivity::class.java).setup().use { activity ->
            val state = activity.get().state.awaitProgress()
            state.completeErrorLogIntroduction(false)
            val original = state.exampleRoutines.first()
            state.startRoutine(original.id)
            state.awaitProgress()
            state.done()
            state.awaitProgress()
            state.confirmPause()
            val saved = requireNotNull(state.activeSession)
            state.openSettings()
            state.openAppearanceSettings()
            AppLanguageChoice.English.select(activity.get())
            activity.recreate()
            assertSame(state, activity.get().state)
            assertEquals(AppScreen.AppearanceSettings, state.screen)
            assertEquals("Appearance", activity.get().getString(R.string.appearance_title))
            assertEquals("Ulkoasu", app.getString(R.string.appearance_title))
            assertEquals("Change bed linen", state.exampleRoutines.first().name)
            assertEquals("en", app.bundledRoutineContent.current().languageTag)
            assertEquals(original, state.routine(original.id))
            assertEquals(saved, app.savedRuns().values.single().session)
            state.openRoutineCopy(original.id)
            val draft = (state.screen as AppScreen.CreateRoutine).draft
            assertEquals(RoutineReadingLanguage.English, draft.readingLanguage)
            assertEquals(state.exampleRoutines.first().steps.first().instruction, draft.steps.first().instruction)
            assertEquals("en", languages.getString("language_tag", null))
            AppLanguageChoice.Device.select(activity.get())
            activity.recreate()
            assertEquals("Ulkoasu", activity.get().getString(R.string.appearance_title))
            assertEquals("fi", app.bundledRoutineContent.current().languageTag)
            assertEquals(draft, (state.screen as AppScreen.CreateRoutine).draft)
            assertEquals(saved, state.activeSession)
            assertTrue(languages.all.isEmpty())
        }
    }

    @Test @Config(sdk = [23, 29, 32], qualifiers = "en-rGB")
    fun storedFinnishAppliesBeforeActivityCreationAndWinsOverEnglishDevice() {
        AppLanguageChoice.Finnish.select(app)
        resetProcessPreference()
        restoreAppLanguage(app)
        Robolectric.buildActivity(MainActivity::class.java).setup().use { activity ->
            assertEquals("Appearance", app.getString(R.string.appearance_title))
            assertEquals("Ulkoasu", activity.get().getString(R.string.appearance_title))
            assertEquals("Liinavaatteiden vaihto", activity.get().state.exampleRoutines.first().name)
            assertEquals(AppLanguageChoice.Finnish, AppLanguageChoice.current())
        }
    }

    @Test @Config(sdk = [33, 35])
    fun upgradePreservesAnExistingAndroidChoiceEvenWithAnOlderSavedPreference() {
        val manager = app.getSystemService(LocaleManager::class.java)
        manager.applicationLocales = LocaleList.forLanguageTags("en-GB")
        languages.edit { putString("language_tag", "fi") }
        restoreAppLanguage(app)
        Robolectric.buildActivity(MainActivity::class.java).setup().use {
            assertEquals("en-GB", manager.applicationLocales.toLanguageTags())
            assertTrue(languages.all.isEmpty())
        }
    }

    @Test @Config(sdk = [33, 35])
    fun upgradeTransfersOnceAndDoesNotUndoALaterReturnToDeviceLanguage() {
        val manager = app.getSystemService(LocaleManager::class.java)
        languages.edit { putString("language_tag", "en") }
        restoreAppLanguage(app)
        assertEquals("en", manager.applicationLocales.toLanguageTags())
        assertTrue(languages.all.isEmpty())
        manager.applicationLocales = LocaleList.getEmptyLocaleList()
        restoreAppLanguage(app)
        assertTrue(manager.applicationLocales.isEmpty)
    }
}
