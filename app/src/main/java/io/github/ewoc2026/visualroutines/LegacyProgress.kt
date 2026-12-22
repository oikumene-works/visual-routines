package io.github.ewoc2026.visualroutines

import android.annotation.SuppressLint
import android.content.SharedPreferences
import java.security.MessageDigest
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * A read-only interpretation of the old single slot. Keep indexes as indexes
 * until the matching routine is available, even across a restart.
 */
@Serializable
internal class LegacyProgress private constructor(
    val routineId: String,
    val language: String?,
    private val indexed: Boolean,
    private val cursor: String,
    private val done: List<String>,
    private val skipped: List<String>,
) {
    /** Stable across preference set iteration orders. Never put this value in logs. */
    fun digest(): String {
        val bytes = Json.encodeToString(this).encodeToByteArray(throwOnInvalidSequence = true)
        return MessageDigest.getInstance("SHA-256").digest(bytes).toHexString()
    }

    /** A missing step must not silently drop a saved mark or move the cursor. */
    fun resolve(routine: Routine, contentLanguage: String?): ActiveSession? {
        if (routine.id != routineId) return null
        val ids = routine.steps.mapTo(mutableSetOf()) { it.id }
        fun step(key: String) = if (indexed) {
            key.toIntOrNull()?.let { routine.steps.getOrNull(it)?.id }
        } else {
            key.takeIf { it in ids }
        }
        val marks = mutableMapOf<String, StepStatus>()
        for (key in done) marks[step(key) ?: return null] = StepStatus.DONE
        for (key in skipped) marks[step(key) ?: return null] = StepStatus.SKIPPED
        return ActiveSession(routineId, step(cursor) ?: return null, marks, contentLanguage)
    }

    companion object {
        private val idKeys = setOf(
            "routine_id", "current_step_id", "done_step_ids", "skipped_step_ids", "bundled_content_language",
        )
        private val indexKeys = setOf("routine_id", "current_step", "done_steps", "skipped_steps")

        /** Inspect one snapshot, without rewriting it during validation. */
        fun read(values: Map<String, *>): LegacyProgress? {
            if (values.isEmpty()) return null
            val indexed = "current_step_id" !in values
            require((if (indexed) indexKeys else idKeys).containsAll(values.keys))
            fun text(key: String) = requireNotNull(values[key] as? String).also { require(it.isNotBlank()) }
            fun marks(key: String): List<String> {
                if (key !in values) return emptyList()
                return requireNotNull(values[key] as? Set<*>).map { raw ->
                    require(raw is String && raw.isNotBlank())
                    if (indexed) {
                        val index = requireNotNull(raw.toIntOrNull())
                        require(index >= 0 && raw == index.toString())
                    }
                    raw
                }.sorted()
            }

            val cursor = if (indexed) {
                val index = requireNotNull(values["current_step"] as? Int)
                require(index >= 0)
                index.toString()
            } else {
                text("current_step_id")
            }
            val done = marks(if (indexed) "done_steps" else "done_step_ids")
            val skipped = marks(if (indexed) "skipped_steps" else "skipped_step_ids")
            require(done.intersect(skipped.toSet()).isEmpty())
            return LegacyProgress(
                text("routine_id"),
                if ("bundled_content_language" in values) text("bundled_content_language") else null,
                indexed, cursor, done, skipped,
            )
        }
    }
}

/** Only an acknowledged import may clean up the exact old slot that it read. */
internal class LegacyProgressSource(
    private val preferences: SharedPreferences,
    private val logger: TechnicalErrorLogger = TechnicalErrorLogger.Disabled,
) {
    /** Diagnose only established legacy rejections from the same read, never an unavailable catalog. */
    fun read(available: (String) -> Routine?): LegacyProgress? {
        val values = preferences.all
        val id = values["routine_id"]
        val routine = (id as? String)?.let(available)
        val index = values["current_step"]
        val indexed = "current_step_id" !in values
        val kind = when {
            id == null -> null
            id !is String -> ProgressRestoreFailureKind.InvalidValueType
            routine == null -> null
            "bundled_content_language" in values && values["bundled_content_language"] !is String ->
                ProgressRestoreFailureKind.InvalidValueType
            indexed && "bundled_content_language" in values -> ProgressRestoreFailureKind.InconsistentSnapshot
            !indexed && values["current_step_id"] !is String || indexed && index != null && index !is Int ->
                ProgressRestoreFailureKind.InvalidValueType
            (if (indexed) listOf("done_steps", "skipped_steps") else listOf("done_step_ids", "skipped_step_ids"))
                .any { it in values && values[it] !is Set<*> } -> ProgressRestoreFailureKind.InvalidValueType
            indexed && (index !is Int || index !in routine.steps.indices) ->
                ProgressRestoreFailureKind.LegacyCursorUnavailable
            else -> null
        }
        kind?.let(logger::progressRestoreFailed)
        return LegacyProgress.read(values)
    }

    // The KTX edit helper discards the commit result needed for a cleanup retry.
    @SuppressLint("UseKtx")
    fun retire(digest: String): Boolean {
        val current = LegacyProgress.read(preferences.all) ?: return true
        if (current.digest() != digest) return false
        // The new document stays authoritative if this best-effort cleanup is interrupted.
        return preferences.edit().clear().commit()
    }
}
