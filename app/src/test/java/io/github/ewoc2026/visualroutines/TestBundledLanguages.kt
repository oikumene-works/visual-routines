package io.github.ewoc2026.visualroutines

import android.content.Context

/** Keeps synthetic language switches independent of Android configuration and translation changes. */
internal class TestBundledLanguages : BundledRoutineContentSource {
    var selectedLanguage = "en"
    val english = PublishedExampleCatalog.all
    val finnish = english.mapIndexed { routineIndex, routine ->
        routine.copy(
            name = "Esimerkki ${routineIndex + 1} (testi)",
            steps = routine.steps.mapIndexed { stepIndex, step ->
                step.copy(instruction = "Testiohje ${stepIndex + 1}.")
            },
        )
    }

    override fun current() = BundledRoutineContent(
        selectedLanguage, requireNotNull(inLanguage(selectedLanguage)),
        copyLabel = if (selectedLanguage == "fi") "kopio" else "copy",
    )

    override fun inLanguage(languageTag: String): List<Routine>? = when (languageTag) {
        "en" -> english
        "fi" -> finnish
        else -> null
    }

    fun freshState(context: Context) = testState(
        context,
        JsonRoutineRepository(JsonRoutineStore(JsonRoutineStore.appPrivateFile(context.filesDir)), this),
    )
}
