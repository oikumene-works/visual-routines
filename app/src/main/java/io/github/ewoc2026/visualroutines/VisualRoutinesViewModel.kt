package io.github.ewoc2026.visualroutines

import android.content.Context
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

/** Owns app state across Android configuration changes. */
internal class VisualRoutinesViewModel private constructor(
    private val application: VisualRoutinesApplication,
    settingsStore: SettingsStore,
) : ViewModel(), DefaultLifecycleObserver {
    val state: VisualRoutinesState = VisualRoutinesState(
        application.progressStore, application.routineRepository, settingsStore, application.historyStore,
    ) { action -> viewModelScope.launch { action() } }

    init {
        viewModelScope.launch {
            application.historyStore.expiryVersion.collect { version ->
                if (version != 0L) state.historyExpired()
            }
        }
        viewModelScope.launch {
            // Schedule from verified storage even when the activity is no longer drawing frames.
            application.historyStore.needsDailyExpiry.filterNotNull().collect { needed ->
                HistoryExpiryWorker.schedule(application, needed)
            }
        }
    }

    /** The single activity starts on both cold launch and return from the background. */
    override fun onStart(owner: LifecycleOwner) {
        viewModelScope.launch { application.expireHistory() }
    }

    class Factory(
        private val context: Context,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass == VisualRoutinesViewModel::class.java)
            val applicationContext = context.applicationContext
            val application = applicationContext as? VisualRoutinesApplication
                ?: error("VisualRoutinesApplication must own process-scoped dependencies.")
            val settings = SharedPreferencesSettingsStore(applicationContext)
            settings.prepareErrorLogIntroduction()
            return VisualRoutinesViewModel(application, settings) as T
        }
    }
}
