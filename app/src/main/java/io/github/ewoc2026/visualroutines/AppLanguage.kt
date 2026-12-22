package io.github.ewoc2026.visualroutines

import android.app.LocaleManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.LocaleList
import android.provider.Settings
import androidx.annotation.RequiresApi
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect

private const val LANGUAGE_TAG = "language_tag"

// Keep this device's override outside the transferable Home settings and routine data.
private fun Context.languagePreferences() = getSharedPreferences("app_language", Context.MODE_PRIVATE)

/** Restore before the first activity. After an OS upgrade, an existing Android choice wins. */
internal fun restoreAppLanguage(context: Context) {
    val preferences = context.languagePreferences()
    val tag = preferences.all[LANGUAGE_TAG] as? String ?: return
    if (AppLanguageChoice.entries.none { it.tag == tag }) return
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
    } else {
        // Read Android directly. AppCompat may not have an active delegate at startup.
        val manager = context.getSystemService(LocaleManager::class.java)
        if (manager.applicationLocales.isEmpty) manager.applicationLocales = LocaleList.forLanguageTags(tag)
        preferences.edit { remove(LANGUAGE_TAG) }
    }
}

/** The selected mode can change while the interface stays in the same language. */
internal enum class AppLanguageMode(@get:StringRes val summary: Int, @get:StringRes val description: Int) {
    Device(R.string.appearance_language_device, R.string.app_language_device),
    Selected(R.string.appearance_language_selected, R.string.app_language_selected),
}

/** AndroidX applies the override to activities, not to the catalog's application context. */
internal fun appLanguageOverrideBefore33(): String? =
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        AppCompatDelegate.getApplicationLocales()[0]?.language
    } else null

/** Only complete interfaces belong here and in locale_config. Reading support can ship separately. */
internal enum class AppLanguageChoice(private val language: RoutineReadingLanguage?) {
    Device(null),
    Finnish(RoutineReadingLanguage.Finnish),
    English(RoutineReadingLanguage.English);

    val tag get() = language?.languageTag
    @get:StringRes val label get() = language?.ownName ?: R.string.app_language_follow_device

    val mode get() = if (this == Device) AppLanguageMode.Device else AppLanguageMode.Selected

    fun select(context: Context) {
        check(Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU)
        context.languagePreferences().edit { putString(LANGUAGE_TAG, tag) }
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag.orEmpty()))
    }

    companion object {
        fun current(): AppLanguageChoice {
            val language = appLanguageOverrideBefore33()
            return entries.firstOrNull { it.tag == language } ?: Device
        }
    }
}

/** Refresh after a system settings visit even when the displayed language did not change. */
@Composable
internal fun appLanguageMode(): AppLanguageMode {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return AppLanguageChoice.current().mode
    val context = LocalContext.current
    var mode by remember(context) { mutableStateOf(readAppLanguageMode(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { mode = readAppLanguageMode(context) }
    return mode
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun readAppLanguageMode(context: Context): AppLanguageMode {
    val manager = context.getSystemService(LocaleManager::class.java)
    return if (manager.applicationLocales.isEmpty) AppLanguageMode.Device else AppLanguageMode.Selected
}

/** Use the installed package, including when a trial and the release are installed side by side. */
internal fun openAppLanguageSettings(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
    val intent = Intent(Settings.ACTION_APP_LOCALE_SETTINGS, Uri.fromParts("package", context.packageName, null))
    return try {
        context.startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }
}
