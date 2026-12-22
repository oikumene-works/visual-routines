package io.github.ewoc2026.visualroutines

import android.content.res.Resources
import android.text.SpannableString
import android.text.Spanned
import android.text.style.LocaleSpan
import androidx.annotation.StringRes
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.intl.LocaleList
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.text.Collator
import java.util.Locale

/** A routine's pronunciation hint, independent of the interface language and installed voices. */
@Serializable
internal enum class RoutineReadingLanguage(
    val languageTag: String?,
    @get:StringRes val label: Int,
    @get:StringRes val ownName: Int = label,
    // A standalone reading language maps stable asset IDs to its own unqualified strings.
    val standaloneDescriptions: Map<String, Int>? = null,
) {
    @SerialName("default") TalkBackDefault(null, R.string.reading_language_default),
    @SerialName("en") English("en", R.string.reading_language_english, R.string.app_language_english),
    @SerialName("fi") Finnish("fi", R.string.reading_language_finnish, R.string.app_language_finnish);

    companion object {
        /** Unsupported content languages retain the screen reader's own choice. */
        fun forLanguageTag(tag: String): RoutineReadingLanguage =
            entries.firstOrNull { it.languageTag == tag } ?: TalkBackDefault
    }
}

/** Sort by the translated name even when an option also shows its name in its own language. */
internal fun Resources.readingLanguageOptions(): List<RoutineReadingLanguage> {
    val order = Collator.getInstance(Locale.forLanguageTag(getString(R.string.interface_language_tag)))
    val languages = RoutineReadingLanguage.entries.filter { it.languageTag != null }
        .sortedWith(compareBy(order) { getString(it.label) })
    return listOf(RoutineReadingLanguage.TalkBackDefault) + languages
}

/** Only the second name needs a pronunciation hint. The closed selector uses the short label. */
internal fun Resources.readingLanguageMenuText(language: RoutineReadingLanguage): AnnotatedString {
    val label = getString(language.label)
    val ownName = getString(language.ownName)
    return buildAnnotatedString {
        append(label)
        if (label != ownName) {
            append(" (")
            append(languageTaggedText(ownName, language.languageTag))
            append(")")
        }
    }
}

/** Preserves the written text while exposing its language to Android accessibility. */
internal fun readingText(text: String, language: RoutineReadingLanguage): AnnotatedString =
    languageTaggedText(text, language.languageTag)

/** Leave interface text untagged unless it has its own language, such as a language name. */
internal fun languageTaggedText(text: String, tag: String?): AnnotatedString =
    if (tag == null) AnnotatedString(text) else AnnotatedString(text, SpanStyle(localeList = LocaleList(tag)))

/** Only the instruction carries a reading language. The position and mark follow the interface. */
internal fun readingAnnouncement(
    position: String,
    instruction: String,
    language: RoutineReadingLanguage,
    mark: String? = null,
): CharSequence {
    val text = if (mark == null) "$position. $instruction" else "$position. $mark. $instruction"
    val tag = language.languageTag ?: return text
    return SpannableString(text).apply {
        setSpan(LocaleSpan(Locale.forLanguageTag(tag)), length - instruction.length, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }
}
