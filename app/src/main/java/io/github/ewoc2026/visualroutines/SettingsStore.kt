package io.github.ewoc2026.visualroutines

import android.content.Context
import androidx.core.content.edit

internal data class HomeSettings(
    val showExampleRoutines: Boolean = true,
    val allowRoutineEditing: Boolean = true,
    val appearanceMode: AppearanceMode = AppearanceMode.System,
    val darkThemeStyle: DarkThemeStyle = DarkThemeStyle.Standard,
    val showEditingAccessGuidance: Boolean = true,
    val collapsedTips: Set<String> = emptySet(),
    val technicalErrorLoggingEnabled: Boolean = false,
    val errorLogIntroductionPending: Boolean = false,
)

internal enum class AppTip(val storageValue: String) { Editing("editing") }

internal interface SettingsStore {
    fun load(): HomeSettings

    fun save(settings: HomeSettings)
}

internal class SharedPreferencesSettingsStore(private val context: Context) : SettingsStore {
    private val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    /**
     * Initializes the introduction once, before repositories create local files.
     * Existing/restored data and uncertain install metadata never trigger a new choice.
     * A pending choice survives interruption and subsequent package updates.
     */
    fun prepareErrorLogIntroduction() {
        if (preferences.contains(KEY_ERROR_LOG_INTRODUCTION_PENDING)) return
        val pending = preferences.all.isEmpty() &&
            context.getSharedPreferences("active_routine", Context.MODE_PRIVATE).all.isEmpty() &&
            context.filesDir.listFiles()?.isEmpty() == true && isFreshInstallation()
        preferences.edit { putBoolean(KEY_ERROR_LOG_INTRODUCTION_PENDING, pending) }
    }

    @Suppress("DEPRECATION") // The own-package query also supports API 23-32.
    private fun isFreshInstallation(): Boolean = try {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        info.firstInstallTime > 0 && info.firstInstallTime == info.lastUpdateTime
    } catch (_: Exception) {
        // Settings remains available; failed classification must not enable logging.
        false
    }

    override fun load(): HomeSettings {
        // Read raw appearance values so a wrong type cannot crash startup or erase its companion.
        val stored = preferences.all
        return HomeSettings(
            showExampleRoutines = preferences.getBoolean(KEY_SHOW_EXAMPLE_ROUTINES, true),
            allowRoutineEditing = preferences.getBoolean(KEY_ALLOW_ROUTINE_EDITING, true),
            appearanceMode = AppearanceMode.fromStoredValue(stored[KEY_APPEARANCE_MODE]),
            darkThemeStyle = DarkThemeStyle.fromStoredValue(stored[KEY_DARK_THEME_STYLE]),
            showEditingAccessGuidance = stored[KEY_EDITING_ACCESS_GUIDANCE] as? Boolean ?: true,
            collapsedTips = (stored[KEY_COLLAPSED_TIPS] as? Set<*>)?.filterIsInstance<String>()?.toSet().orEmpty(),
            technicalErrorLoggingEnabled = stored[KEY_TECHNICAL_ERROR_LOGGING] as? Boolean ?: false,
            errorLogIntroductionPending = stored[KEY_ERROR_LOG_INTRODUCTION_PENDING] as? Boolean ?: false,
        )
    }

    override fun save(settings: HomeSettings) {
        preferences.edit {
            putBoolean(KEY_SHOW_EXAMPLE_ROUTINES, settings.showExampleRoutines)
            putBoolean(KEY_ALLOW_ROUTINE_EDITING, settings.allowRoutineEditing)
            putString(KEY_APPEARANCE_MODE, settings.appearanceMode.storageValue)
            putString(KEY_DARK_THEME_STYLE, settings.darkThemeStyle.storageValue)
            putBoolean(KEY_EDITING_ACCESS_GUIDANCE, settings.showEditingAccessGuidance)
            putStringSet(KEY_COLLAPSED_TIPS, settings.collapsedTips)
            putBoolean(KEY_TECHNICAL_ERROR_LOGGING, settings.technicalErrorLoggingEnabled)
            putBoolean(KEY_ERROR_LOG_INTRODUCTION_PENDING, settings.errorLogIntroductionPending)
        }
    }

    private companion object {
        const val PREFERENCES_NAME = "home_settings"
        const val KEY_SHOW_EXAMPLE_ROUTINES = "show_example_routines"
        const val KEY_ALLOW_ROUTINE_EDITING = "allow_routine_editing"
        const val KEY_APPEARANCE_MODE = "appearance_mode"
        const val KEY_DARK_THEME_STYLE = "dark_theme_style"
        const val KEY_EDITING_ACCESS_GUIDANCE = "show_editing_access_guidance"
        const val KEY_COLLAPSED_TIPS = "collapsed_tips"
        const val KEY_TECHNICAL_ERROR_LOGGING = "technical_error_logging_enabled"
        const val KEY_ERROR_LOG_INTRODUCTION_PENDING = "error_log_introduction_pending"
    }
}

internal class InMemorySettingsStore(
    private var settings: HomeSettings = HomeSettings(),
) : SettingsStore {
    override fun load(): HomeSettings = settings

    override fun save(settings: HomeSettings) {
        this.settings = settings
    }
}
