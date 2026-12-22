package io.github.ewoc2026.visualroutines

import android.content.Context
import android.content.SharedPreferences
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.Assert.assertTrue

/** Each open uses a fresh wrapper over the same files in Robolectric's private test application. */
internal class ProgressFixture {
    val context: Context = ApplicationProvider.getApplicationContext()
    val preferences: SharedPreferences = context.getSharedPreferences("active_routine", Context.MODE_PRIVATE)
    val file: File = ProgressStore.appPrivateFile(context.filesDir)
    val examples = TestBundledLanguages()
    val catalog = RoutineCatalog(examples.english)
    val first = examples.english.first()
    val second = examples.english[1]

    fun open(
        backend: AtomicDocumentBackend = AndroidXAtomicDocumentBackend(file),
        source: SharedPreferences = preferences,
        content: BundledRoutineContentSource = examples,
    ) = ProgressStore(AtomicDocumentIo(backend), LegacyProgressSource(source), content)

    fun seed(change: SharedPreferences.Editor.() -> Unit) {
        assertTrue(preferences.edit().clear().apply(change).commit())
    }

    fun seedIds(routine: Routine = first, language: String? = null) = seed {
        putString("routine_id", routine.id)
        putString("current_step_id", routine.steps[1].id)
        putStringSet("done_step_ids", setOf(routine.steps[0].id))
        putStringSet("skipped_step_ids", setOf(routine.steps[1].id))
        if (language != null) putString("bundled_content_language", language)
    }

    fun marked(routine: Routine, language: String? = "en") = ActiveSession(
        routine.id,
        routine.steps[1].id,
        mapOf(routine.steps[0].id to StepStatus.DONE, routine.steps[1].id to StepStatus.SKIPPED),
        language,
    )
}

internal fun ProgressResult.verified(): ProgressResult.Verified {
    assertTrue("Expected a verified result, got $this", this is ProgressResult.Verified)
    return this as ProgressResult.Verified
}

internal fun ProgressResult.run(routine: Routine) = verified().runs.getValue(routine.id)
