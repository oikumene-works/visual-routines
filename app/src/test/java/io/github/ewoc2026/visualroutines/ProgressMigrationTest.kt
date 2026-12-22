package io.github.ewoc2026.visualroutines

import android.content.Context
import android.content.SharedPreferences
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Only synthetic legacy preferences and local files inside the Robolectric sandbox. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "fi")
class ProgressMigrationTest {
    private val f = ProgressFixture()
    private val personal = Routine(
        "10101010-1010-4010-8010-101010101010",
        "Bussille",
        listOf(
            RoutineStep("20202020-2020-4020-8020-202020202020", "Ota kortti."),
            RoutineStep("30303030-3030-4030-8030-303030303030", "Ota avaimet."),
        ),
    )
    private val complete = RoutineCatalog(listOf(personal) + f.catalog.routines, setOf(personal.id))
    private val missing = f.catalog.copy(userRoutineLoadError = RoutineStoreException("Synthetic failure"))

    @Test
    @Config(sdk = [23, 35])
    fun everyReleasedExampleCursorRemainsEnglishUnderFinnishUi() = runBlocking {
        val content = ResourceBundledRoutineContentSource(f.context)
        val catalog = RoutineCatalog(content.current().routines)
        assertEquals("fi", content.current().languageTag)
        var cases = 0
        for (old in PublishedExampleCatalog.all) {
            for (step in old.steps) {
                if (f.file.exists()) assertTrue(f.file.delete())
                f.seed {
                    putString("routine_id", old.id)
                    putString("current_step_id", step.id)
                    putStringSet("done_step_ids", setOf(old.steps[0].id))
                    putStringSet("skipped_step_ids", setOf(old.steps[1].id))
                }
                val run = f.open(content = content).load(catalog).run(old)
                assertEquals(f.marked(old).copy(currentStepId = step.id), run.session)
                assertTrue(f.preferences.all.isEmpty())
                assertEquals(run, f.open(content = content).load(catalog).run(old))
                cases++
            }
        }
        assertEquals(26, cases)
    }

    @Test fun explicitLanguageSurvivesFirstWriteForAnotherRun() = runBlocking {
        f.seedIds(f.first, "fi")
        val b = f.open().start(f.catalog, f.second.id, UUID.randomUUID()).run(f.second)
        val disk = f.open().load(f.catalog).verified()
        assertEquals(f.marked(f.first, "fi"), disk.runs.getValue(f.first.id).session)
        assertEquals("en", b.session.bundledContentLanguage)
        assertEquals(b, disk.runs[f.second.id])
        assertTrue(f.preferences.all.isEmpty())
    }

    @Test fun indexedCursorAndMarksWaitForThePersonalCatalog() = runBlocking {
        f.seed {
            putString("routine_id", personal.id)
            putInt("current_step", 1)
            putStringSet("done_steps", setOf("0"))
            putStringSet("skipped_steps", setOf("1"))
        }
        val original = f.preferences.all
        val unresolved = f.open().load(missing).verified()
        assertEquals(setOf(personal.id), unresolved.unavailable)
        assertFalse(f.file.exists())
        assertEquals(original, f.preferences.all)
        val example = f.open().start(missing, f.first.id, UUID.randomUUID()).run(f.first)
        val updated = f.open().save(missing, example, f.marked(f.first)).run(f.first)
        assertEquals(setOf(personal.id), f.open().load(missing).verified().unavailable)
        assertEquals(original, f.preferences.all)
        val recovered = f.open().load(complete).verified()
        assertTrue(recovered.unavailable.isEmpty())
        assertEquals(updated, recovered.runs[f.first.id])
        assertEquals(f.marked(personal, null), recovered.runs.getValue(personal.id).session)
        assertTrue(f.preferences.all.isEmpty())
        val verified = f.file.readBytes()
        assertEquals(recovered, f.open().load(complete).verified())
        assertArrayEquals(verified, f.file.readBytes())
    }

    @Test fun pendingImportRejectsAChangedSourceEvenWhenTheIdMatches() = runBlocking {
        f.seedIds(personal)
        val other = f.open().start(missing, f.first.id, UUID.randomUUID()).run(f.first)
        val reserved = f.file.readBytes()
        f.seedIds(f.second)
        assertEquals(setOf(personal.id), f.open().load(complete).verified().unavailable)
        f.seedIds(personal)
        assertTrue(f.preferences.edit().putString("current_step_id", personal.steps[0].id).commit())
        val changed = f.preferences.all
        val waiting = f.open().load(complete).verified()
        assertEquals(setOf(personal.id), waiting.unavailable)
        assertEquals(mapOf(f.first.id to other), waiting.runs)
        assertEquals(ProgressResult.Failure.Unavailable, f.open().start(complete, personal.id, UUID.randomUUID()))
        assertEquals(changed, f.preferences.all)
        assertArrayEquals(reserved, f.file.readBytes())
        assertTrue(f.preferences.edit().clear().commit())
        assertEquals(waiting, f.open().load(complete).verified())
        f.seedIds(personal)
        assertEquals(f.marked(personal, null), f.open().load(complete).run(personal).session)
    }

    @Test fun unreadablePreferencesAreUnsafeUntilTheOldIdHasBeenReserved() = runBlocking {
        f.seedIds(personal)
        val before = f.preferences.all
        val failing = object : SharedPreferences by f.preferences {
            override fun getAll(): MutableMap<String, *> = throw IOException("Synthetic read failure")
        }
        val token = UUID.randomUUID()
        assertEquals(ProgressResult.Failure.Unreadable, f.open(source = failing).start(missing, f.first.id, token))
        assertFalse(f.file.exists())
        val other = f.open().start(missing, f.first.id, token).run(f.first)
        val preserved = f.open(source = failing).load(complete).verified()
        assertEquals(setOf(personal.id), preserved.unavailable)
        assertEquals(other, preserved.runs[f.first.id])
        val updated = f.open(source = failing).save(complete, other, f.marked(f.first)).run(f.first)
        assertEquals(before, f.preferences.all)
        assertTrue(f.preferences.edit().putInt("current_step_id", 5).commit())
        assertEquals(updated, f.open().load(complete).run(f.first))
        f.seedIds(personal)
        val recovered = f.open().load(complete).verified()
        assertEquals(f.marked(personal, null), recovered.runs.getValue(personal.id).session)
        assertEquals(updated, recovered.runs[f.first.id])
    }

    @Test fun versionThreePersonalDocumentMigratesIndependentlyOfPausedProgress() = runBlocking {
        val file = JsonRoutineStore.appPrivateFile(f.context.filesDir)
        val id = personal.id
        val stepA = personal.steps[0].id
        val stepB = personal.steps[1].id
        val versionThree = """{"formatVersion":3,"routines":[{"id":"$id","title":"Bussille","steps":[
            {"id":"$stepA","instruction":"Ota kortti."},{"id":"$stepB","instruction":"Ota avaimet."}]}]}"""
        file.writeText(versionThree)
        val image = File(f.context.filesDir, "user_images/test.png")
        assertTrue(image.parentFile!!.mkdirs())
        image.writeBytes(byteArrayOf(7, 42, 16))
        val settings = f.context.getSharedPreferences("home_settings", Context.MODE_PRIVATE)
        assertTrue(settings.edit().putBoolean("allow_routine_editing", false).commit())
        val beforeSettings = settings.all
        f.seedIds(personal)
        val original = f.preferences.all
        fun catalog() = JsonRoutineRepository(JsonRoutineStore(file), f.examples).loadCatalog()
        val upgraded = catalog()
        assertEquals(personal, upgraded.routines.first())
        assertEquals(original, f.preferences.all)
        assertTrue(file.readText().contains("\"formatVersion\": 4"))
        val versionFour = file.readBytes()
        val run = f.open().load(upgraded).run(personal)
        assertEquals(f.marked(personal, null), run.session)
        assertFalse(f.file.readText().contains("Bussille"))
        assertFalse(f.file.readText().contains("Ota kortti"))
        val other = f.open().start(upgraded, f.first.id, UUID.randomUUID()).run(f.first)
        assertEquals(run, f.open().remove(upgraded, other).run(personal))
        assertEquals(run, f.open().load(catalog()).run(personal))
        assertArrayEquals(versionFour, file.readBytes())
        assertArrayEquals(byteArrayOf(7, 42, 16), image.readBytes())
        assertEquals(beforeSettings, settings.all)
    }

    @Test fun invalidLegacyValuesNeverTurnIntoAFirstStepOrEraseTheSource() = runBlocking {
        val malformed: List<SharedPreferences.Editor.() -> Unit> = listOf(
            { putInt("routine_id", 0) },
            { putInt("current_step_id", 1) },
            { remove("current_step_id") },
            { putInt("current_step", 1) },
            { putString("done_step_ids", "wrong type") },
            { putStringSet("skipped_step_ids", setOf(f.first.steps[0].id)) },
            { putInt("bundled_content_language", 0) },
            { putString("unknown_field", "future data") },
            { clear(); putString("routine_id", f.first.id); putInt("current_step", -1) },
            { clear(); putString("routine_id", f.first.id); putInt("current_step", 0); putStringSet("done_steps", setOf("x")) },
        )
        for (change in malformed) {
            f.seedIds()
            assertTrue(f.preferences.edit().apply(change).commit())
            val before = f.preferences.all
            assertEquals(ProgressResult.Failure.InvalidData, f.open().load(f.catalog))
            assertEquals(ProgressResult.Failure.InvalidData, f.open().start(f.catalog, f.second.id, UUID.randomUUID()))
            assertEquals(before, f.preferences.all)
            assertFalse(f.file.exists())
        }
    }

    @Test fun missingStepsAndUnavailableLanguagesDoNotPermitReplacement() = runBlocking {
        for (language in listOf("sv", "en")) {
            f.seedIds(f.first, language)
            if (language == "en") assertTrue(f.preferences.edit().putStringSet("done_step_ids", setOf("gone")).commit())
            val original = f.preferences.all
            assertEquals(setOf(f.first.id), f.open().load(f.catalog).verified().unavailable)
            assertEquals(ProgressResult.Failure.Unavailable, f.open().start(f.catalog, f.first.id, UUID.randomUUID()))
            assertEquals(original, f.preferences.all)
            assertFalse(f.file.exists())
        }
    }
}
