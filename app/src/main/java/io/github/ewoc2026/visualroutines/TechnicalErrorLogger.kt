package io.github.ewoc2026.visualroutines

import android.util.Log

/** Certainty established by the existing write/reconciliation path, not by logging. */
internal enum class RoutineSaveOutcome(val code: String) {
    NotAttempted("not_attempted"),
    NotCommitted("not_committed"),
    Uncertain("uncertain"),
    RequestedStateFound("requested_state_found"),
    Unknown("unknown"),
}

/** Closed technical values only: never accept exceptions, content, identifiers or paths. */
internal fun interface RoutineSaveFailureSink {
    fun write(stage: DocumentIoOperation?, outcome: RoutineSaveOutcome)
}

internal object LogcatRoutineSaveFailureSink : RoutineSaveFailureSink {
    const val TAG = "VR.Error"

    override fun write(stage: DocumentIoOperation?, outcome: RoutineSaveOutcome) {
        Log.w(TAG, "routine_save stage=${stage?.description ?: "unknown"} outcome=${outcome.code}")
    }
}

/** A catalog-load result expressed entirely as fixed technical values. */
internal fun interface RoutineLoadFailureSink {
    fun write(kind: RoutineStoreFailureKind, stage: DocumentIoOperation?, outcome: DocumentCommitOutcome?)
}

internal object LogcatRoutineLoadFailureSink : RoutineLoadFailureSink {
    override fun write(kind: RoutineStoreFailureKind, stage: DocumentIoOperation?, outcome: DocumentCommitOutcome?) {
        val outcomeCode = when (outcome) {
            DocumentCommitOutcome.NOT_ATTEMPTED -> "not_attempted"
            DocumentCommitOutcome.NOT_COMMITTED -> "not_committed"
            DocumentCommitOutcome.MAY_HAVE_COMMITTED -> "uncertain"
            null -> "unknown"
        }
        Log.w(
            LogcatRoutineSaveFailureSink.TAG,
            "routine_load kind=${kind.code} stage=${stage?.description ?: "unknown"} outcome=$outcomeCode",
        )
    }
}

/** One confirmed rejection, without preference values, routine identity or exception details. */
internal fun interface ProgressRestoreFailureSink {
    fun write(kind: ProgressRestoreFailureKind)
}

internal object LogcatProgressRestoreFailureSink : ProgressRestoreFailureSink {
    override fun write(kind: ProgressRestoreFailureKind) {
        Log.w(LogcatRoutineSaveFailureSink.TAG, "progress_restore kind=${kind.code} outcome=not_restored")
    }
}

/** Existing technical failures only; normal input refusals have no diagnostic kind. */
internal enum class ImageImportDiagnosticKind(val code: String) {
    Unreadable("unreadable"),
    Storage("storage"),
}

internal fun interface ImageImportFailureSink {
    fun write(operation: ImageImportOperation, kind: ImageImportDiagnosticKind)
}

internal object LogcatImageImportFailureSink : ImageImportFailureSink {
    override fun write(operation: ImageImportOperation, kind: ImageImportDiagnosticKind) {
        Log.w(
            LogcatRoutineSaveFailureSink.TAG,
            "image_import operation=${operation.code} kind=${kind.code} outcome=failed",
        )
    }
}

/** A failed publication attempt; some earlier image copies may already exist. */
internal fun interface ImagePublicationFailureSink {
    fun write()
}

internal object LogcatImagePublicationFailureSink : ImagePublicationFailureSink {
    override fun write() {
        Log.w(LogcatRoutineSaveFailureSink.TAG, "image_publish outcome=failed")
    }
}

/** Best-effort diagnostics; checks the current opt-in for each event and retains no events. */
internal class TechnicalErrorLogger(
    private val isEnabled: () -> Boolean,
    private val sink: RoutineSaveFailureSink = LogcatRoutineSaveFailureSink,
    private val loadSink: RoutineLoadFailureSink = LogcatRoutineLoadFailureSink,
    private val progressRestoreSink: ProgressRestoreFailureSink = LogcatProgressRestoreFailureSink,
    private val imageImportSink: ImageImportFailureSink = LogcatImageImportFailureSink,
    private val imagePublicationSink: ImagePublicationFailureSink = LogcatImagePublicationFailureSink,
) {
    fun routineSaveFailed(stage: DocumentIoOperation?, outcome: RoutineSaveOutcome) =
        whenEnabled { sink.write(stage, outcome) }

    fun routineLoadFailed(kind: RoutineStoreFailureKind, stage: DocumentIoOperation?, outcome: DocumentCommitOutcome?) =
        whenEnabled { loadSink.write(kind, stage, outcome) }

    fun progressRestoreFailed(kind: ProgressRestoreFailureKind) =
        whenEnabled { progressRestoreSink.write(kind) }

    fun imageImportFailed(operation: ImageImportOperation, failure: ImageImportFailure) {
        val kind = when (failure) {
            ImageImportFailure.UNREADABLE -> ImageImportDiagnosticKind.Unreadable
            ImageImportFailure.STORAGE -> ImageImportDiagnosticKind.Storage
            ImageImportFailure.UNSUPPORTED, ImageImportFailure.TOO_LARGE -> return
        }
        whenEnabled { imageImportSink.write(operation, kind) }
    }

    fun imagePublicationFailed() = whenEnabled { imagePublicationSink.write() }

    private fun whenEnabled(write: () -> Unit) {
        try {
            if (isEnabled()) write()
        } catch (_: Exception) {
            // A preference/sink failure must not replace the storage result or trigger a retry.
        }
    }

    companion object {
        val Disabled = TechnicalErrorLogger(isEnabled = { false })
    }
}
