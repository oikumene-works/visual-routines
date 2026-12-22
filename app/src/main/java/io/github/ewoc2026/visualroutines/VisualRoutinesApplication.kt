package io.github.ewoc2026.visualroutines

import android.app.Application
import android.util.Log
import androidx.work.Configuration
import java.io.File

/** Owns the process-scoped storage and image lifetime boundary. */
class VisualRoutinesApplication : Application(), Configuration.Provider {
    /** WorkManager initializes on demand, including a scheduled launch without an activity. */
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setMinimumLoggingLevel(Log.ERROR).build()

    override fun onCreate() {
        super.onCreate()
        restoreAppLanguage(this)
    }

    internal val technicalErrorLogger: TechnicalErrorLogger by lazy {
        val settings = SharedPreferencesSettingsStore(this)
        TechnicalErrorLogger(isEnabled = { settings.load().technicalErrorLoggingEnabled })
    }
    internal val bundledRoutineContent: BundledRoutineContentSource by lazy {
        ResourceBundledRoutineContentSource(this)
    }
    internal val progressStore: ProgressStore by lazy {
        ProgressStore(
            AtomicDocumentIo(ProgressStore.appPrivateFile(filesDir)),
            LegacyProgressSource(getSharedPreferences("active_routine", MODE_PRIVATE), technicalErrorLogger),
            bundledRoutineContent,
        )
    }
    internal val historyStore: HistoryStore by lazy { HistoryStore(filesDir) }

    internal suspend fun expireHistory() = historyStore.expire(
        readCatalog = { routineRepository.loadCatalog() },
        retireFinished = progressStore::retireFinished,
    )

    internal val importedImages: ImportedImageStore by lazy {
        ImportedImageStore(
            File(filesDir, ImportedImageStore.DIRECTORY_NAME),
            File(noBackupFilesDir, ImportedImageStore.DRAFT_DIRECTORY_NAME),
            technicalErrorLogger,
        )
    }
    internal val routineRepository: RoutineRepository by lazy {
        RoutineLoadLoggingRepository(
            ImageRoutineRepository(
                JsonRoutineRepository(
                    JsonRoutineStore(JsonRoutineStore.appPrivateFile(filesDir)),
                    bundledContent = bundledRoutineContent,
                    errorLogger = technicalErrorLogger,
                ),
                importedImages,
                technicalErrorLogger,
            ),
            technicalErrorLogger,
        )
    }
}
