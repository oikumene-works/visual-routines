package io.github.ewoc2026.visualroutines

/** A selectable routine loaded from bundled content or the local user store. */
internal data class Routine(
    val id: String,
    val name: String,
    val steps: List<RoutineStep>,
    val readingLanguage: RoutineReadingLanguage = RoutineReadingLanguage.TalkBackDefault,
)

/** One concrete action with a stable identity inside its routine. */
internal data class RoutineStep(
    val id: String,
    val instruction: String,
    val supportingInstruction: String? = null,
    val image: RoutineStepImage? = null,
)

/** A stable reference and accessibility role for one optional step image. */
internal data class RoutineStepImage(
    val source: RoutineImageSource,
    val assetId: String,
    val semanticRole: RoutineImageSemanticRole,
    val descriptionOverride: String? = null,
) {
    init {
        require(assetId.trim().isNotEmpty()) { "Image asset id must not be blank." }
        require(descriptionOverride == null || descriptionOverride.trim().isNotEmpty()) {
            "Image description override must not be blank."
        }
    }
}

internal enum class RoutineImageSource {
    BUNDLED,
    IMPORTED,
}

internal enum class RoutineImageSemanticRole {
    INFORMATIVE,
    REDUNDANT,
}

internal enum class StepStatus {
    DONE,
    SKIPPED,
}

/** The cursor, marks and original content language of one run. */
internal data class ActiveSession(
    val routineId: String,
    val currentStepId: String,
    val statuses: Map<String, StepStatus> = emptyMap(),
    /** Null denotes legacy English for bundled runs; personal routines do not use this field. */
    val bundledContentLanguage: String? = null,
    /** Until the user answers, a final Skip is still reversible progress. */
    val awaitingRecordingChoice: Boolean = false,
)

internal fun Routine.stepIndex(stepId: String): Int = steps.indexOfFirst { it.id == stepId }
