package io.github.ewoc2026.visualroutines

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import androidx.core.content.edit
import java.security.MessageDigest
import java.util.Locale
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

internal data class GuideDestination(val title: String, val key: String)

/** One local position. The guide's topic numbers can change when a topic is inserted. */
@Serializable
private data class GuideBookmark(val heading: String, val revision: String, val paragraph: Int)

private fun String.fingerprint() = MessageDigest.getInstance("SHA-256").digest(toByteArray()).toHexString()

/** Keep the bookmark out of the settings file included in device transfers. */
internal class GuideBookmarkStore(private val context: Context) {
    private val preferences = context.getSharedPreferences("guide_bookmark", Context.MODE_PRIVATE)
    private val outline by lazy { englishOutline() }

    // English is the built-in default. This lookup never changes the app locale.
    // The generator checks that the topic headings are unique in each edition.
    @SuppressLint("AppBundleLocaleChanges")
    private fun englishOutline(): Map<String, String> {
        val english = context.createConfigurationContext(Configuration().apply { setLocale(Locale.ENGLISH) })
        val resources = english.resources
        val sections = resources.guideRows(emptyList()).map { it.key }
        return resources.guideRows(sections).filterIsInstance<GuideRow.Heading>()
            .associate { it.key to it.title.fingerprint() }
    }

    fun read(): String? = preferences.all["position"] as? String

    fun resolve(encoded: String): GuideDestination? {
        val saved = try {
            Json.decodeFromString<GuideBookmark>(encoded)
        } catch (_: IllegalArgumentException) {
            return null
        }
        val topic = outline.entries.singleOrNull { it.value == saved.heading }?.key ?: return null
        val rows = rowsFor(topic)
        val heading = rows.filterIsInstance<GuideRow.Heading>().single { it.key == topic }
        val paragraphs = rows.paragraphsFor(topic)
        if (paragraphs.isEmpty()) return null
        val paragraph = paragraphs.getOrNull(saved.paragraph)?.takeIf { paragraphs.revision() == saved.revision }
        return GuideDestination(heading.title, paragraph?.key ?: topic)
    }

    fun save(key: String) {
        val topic = key.substringBeforeLast("-p")
        val heading = outline[topic] ?: return
        val paragraphs = rowsFor(topic).paragraphsFor(topic)
        val index = paragraphs.indexOfFirst { it.key == key }
        if (index < 0) return
        val encoded = Json.encodeToString(GuideBookmark(heading, paragraphs.revision(), index))
        if (encoded != read()) preferences.edit { putString("position", encoded) }
    }

    private fun rowsFor(topic: String) =
        context.resources.guideRows(listOf(topic.substringBefore('-'), topic))

    private fun List<GuideRow>.paragraphsFor(topic: String) =
        filterIsInstance<GuideRow.Paragraph>().filter { it.key.startsWith("$topic-p") }

    private fun List<GuideRow.Paragraph>.revision() = joinToString("\u0000") { it.text }.fingerprint()
}
