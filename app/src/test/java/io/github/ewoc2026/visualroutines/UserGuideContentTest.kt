package io.github.ewoc2026.visualroutines

import android.content.Context
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Check compiled Android spans as well as the targets available in the localized outline. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class UserGuideContentTest {
    private fun checkGuide(paragraphCount: Int, cuedParagraphCount: Int, cue: String) {
        val resources = ApplicationProvider.getApplicationContext<Context>().resources
        val sections = resources.guideRows(emptyList()).map { it.key }
        val topics = resources.guideRows(sections).filterIsInstance<GuideRow.Heading>().filterNot { it.section }
        val ids = topics.map { it.key }
        assertEquals(7, sections.size)
        assertEquals(46, ids.size)
        val rows = resources.guideRows(sections + ids)
        assertEquals(rows.size, rows.map { it.key }.distinct().size)
        for (topic in topics) {
            assertTrue(rows.any { it.key == "${topic.key}-p0" })
        }
        val paragraphs = rows.filterIsInstance<GuideRow.Paragraph>()
        assertEquals(paragraphCount, paragraphs.size)
        val quotes = paragraphs.filter { it.text.guideInset() == "quote" }
        assertEquals(16, quotes.size)
        val pendingMessage = resources.getString(R.string.recording_pending).replace("\n\n", "\n")
        assertTrue(quotes.any { pendingMessage in it.text })
        val recordedMessage = resources.getString(R.string.pending_success_one)
        assertTrue(quotes.any { recordedMessage in it.text })
        assertTrue(paragraphs.any { it.text.guideInset() == "nested" && it.text.startsWith("• ") })
        val texts = paragraphs.map { it.text.guideText(TextLinkStyles()) {} }
        assertTrue(texts.all { it.isNotBlank() })
        assertTrue(texts.any { '\n' in it.text })
        assertTrue(texts.any { it.spanStyles.any { span -> span.item.fontStyle == FontStyle.Italic } })
        assertTrue(texts.any { it.spanStyles.any { span -> span.item.fontWeight == FontWeight.Bold } })
        // The screen pairs each paragraph with at most one separately named action.
        val linked = texts.filter { it.hasLinkAnnotations(0, it.length) }
        var standalone = 0
        linked.forEach { text ->
            val link = text.getLinkAnnotations(0, text.length).single()
            val target = (link.item as LinkAnnotation.Clickable).tag
            assertTrue(target, target in ids && target.substringBefore('-') in sections)
            assertTrue(target, link.start < link.end)
            val label = text.text.substring(link.start, link.end)
            if (label == text.text) {
                standalone++
            } else {
                val reading = resources.guideParagraphWithLink(text)
                val body = text.guideReading()
                assertEquals("${body.text} $cue", reading.text)
                assertEquals(body.spanStyles, reading.spanStyles)
                assertFalse(reading.hasLinkAnnotations(0, reading.length))
            }
            val heading = topics.single { it.key == target }.title
            val description = resources.guideLinkDescription(target, label)
            assertTrue(description, description.contains(label, ignoreCase = true))
            assertTrue(description, description.contains(heading))
            assertFalse(description, description.contains("?."))
            if (label.equals(heading, ignoreCase = true)) {
                assertEquals(resources.getString(R.string.guide_link, heading), description)
            }
        }
        assertEquals(18, standalone)
        assertEquals(cuedParagraphCount, linked.size - standalone)

        val edit = resources.getStringArray(R.array.guide_personal_3)
        val exit = resources.getString(R.string.exit_editor_action)
        val discard = resources.getString(R.string.leave_without_saving_action)
        assertTrue(edit.any { exit in it && discard in it })
        val history = resources.getString(R.string.home_history_accessibility_label)
        for (body in listOf(R.array.guide_troubleshooting_5, R.array.guide_history_5, R.array.guide_history_6)) {
            val first = resources.getStringArray(body).first { it.startsWith("1. ") }
            assertTrue(first, history in first)
        }

        val scratch = resources.getStringArray(R.array.guide_personal_2)
        val copy = resources.getStringArray(R.array.guide_personal_13)
        for (topic in listOf(scratch, copy)) {
            assertTrue(topic.any { resources.getString(R.string.manage_routines_action) in it })
            assertTrue(topic.any { resources.getString(R.string.create_routine_heading) in it })
        }
        assertTrue(scratch.any { resources.getString(R.string.create_routine_action) in it })
        for (id in listOf(R.string.copy_routine_action, R.string.copy_personal_group, R.string.copy_example_group,
            R.string.save_action, R.string.history_title, R.string.history_enable)) {
            val label = resources.getString(id)
            assertTrue(label, copy.any { label in it })
        }
        val example = resources.getString(R.string.example_bed_linen_name)
        val suffix = resources.getString(R.string.routine_copy_label)
        assertTrue(copy.any { "$example ($suffix)" in it })

        val correction = resources.getStringArray(R.array.guide_troubleshooting_6)
        val actions = listOf(
            resources.getString(R.string.names_settings),
            resources.getString(R.string.names_rename, 1),
            resources.getString(R.string.names_number),
            resources.getString(R.string.names_select, 1),
            resources.getQuantityString(R.plurals.names_confirm, 1, 1),
            resources.getString(R.string.names_expand, 9),
            resources.getQuantityString(R.plurals.names_confirm, 9, 9),
        )
        for (action in actions) assertTrue(action, correction.any { action in it })
    }

    @Test @Config(qualifiers = "en") fun englishGuide() = checkGuide(855, 62, "The next item is a link.")
    @Test @Config(qualifiers = "fi") fun finnishGuide() = checkGuide(855, 62, "Seuraavana on linkki.")
}
