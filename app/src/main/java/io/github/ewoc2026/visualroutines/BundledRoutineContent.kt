package io.github.ewoc2026.visualroutines

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import java.util.Locale

/** The resolved content language, which may differ from an unsupported device language. */
internal data class BundledRoutineContent(
    val languageTag: String,
    val routines: List<Routine>,
    /** Resolved with the current app language, independent of a source routine's reading language. */
    val copyLabel: String,
)

/** Keeps current catalog selection separate from a running example's persisted language. */
internal interface BundledRoutineContentSource {
    /** Returns the actual content language to capture when a new run begins. */
    fun current(): BundledRoutineContent

    /** Returns only the requested language; an unavailable language must not silently switch a run. */
    fun inLanguage(languageTag: String): List<Routine>?
}

/** Resolve an example by its saved tag even when the interface has since changed. */
internal class ResourceBundledRoutineContentSource(private val context: Context) : BundledRoutineContentSource {
    private val catalogs = RoutineReadingLanguage.entries.mapNotNull { it.languageTag }
        .associateWith { tag -> lazy { load(tag) } }

    override fun current(): BundledRoutineContent {
        val tag = appLanguageOverrideBefore33() ?: context.getString(R.string.example_content_language)
        return catalogs[tag]?.value ?: requireNotNull(catalogs.getValue(LEGACY_BUNDLED_CONTENT_LANGUAGE).value)
    }

    override fun inLanguage(languageTag: String): List<Routine>? = catalogs[languageTag]?.value?.routines

    @SuppressLint("AppBundleLocaleChanges")
    private fun load(tag: String): BundledRoutineContent? {
        val config = Configuration().apply { setLocale(Locale.forLanguageTag(tag)) }
        val resources = context.createConfigurationContext(config).resources
        // An available reading language may have no examples. Never relabel Android's fallback.
        if (resources.getString(R.string.example_content_language) != tag) return null
        return BundledRoutineContent(tag, BundledRoutines.load(resources), resources.getString(R.string.routine_copy_label))
    }
}

/** Fixed English catalogs are used by isolated previews and persistence fixtures. */
internal class EnglishBundledRoutineContentSource(
    routines: List<Routine>,
) : BundledRoutineContentSource {
    private val content = BundledRoutineContent(LEGACY_BUNDLED_CONTENT_LANGUAGE, routines, copyLabel = "copy")

    override fun current(): BundledRoutineContent = content

    override fun inLanguage(languageTag: String): List<Routine>? =
        content.routines.takeIf { languageTag == content.languageTag }
}

/** Every published bundled run before language metadata was added used English instructions. */
internal const val LEGACY_BUNDLED_CONTENT_LANGUAGE = "en"
