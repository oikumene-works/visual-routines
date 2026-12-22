package io.github.ewoc2026.visualroutines

import android.content.Context
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.util.Locale
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en")
class GuideBookmarkTest {
    private val context get() = ApplicationProvider.getApplicationContext<Context>()

    @Test fun oneLocalPositionCoversEveryTopicAndTheSectionIntroduction() {
        val store = GuideBookmarkStore(context)
        assertNull(store.read())
        val sections = context.resources.guideRows(emptyList()).map { it.key }
        val headings = context.resources.guideRows(sections).filterIsInstance<GuideRow.Heading>()
        val rows = context.resources.guideRows(headings.map { it.key })
        val paragraphs = rows.filterIsInstance<GuideRow.Paragraph>().groupBy { it.key.substringBeforeLast("-p") }
        val topics = headings.filterNot { it.section }.map { it.key }
        assertEquals(topics.toSet() + "resume", paragraphs.keys)
        val fresh = GuideBookmarkStore(context)
        for ((key, body) in paragraphs) {
            val title = headings.single { it.key == key }.title
            store.save(body.last().key)
            assertEquals(GuideDestination(title, body.last().key), fresh.resolve(requireNotNull(fresh.read())))
        }
        assertEquals(1, context.getSharedPreferences("guide_bookmark", Context.MODE_PRIVATE).all.size)
    }

    @Test fun aDifferentEditionReturnsToTheLocalizedTopicInsteadOfGuessingTheStep() {
        val english = GuideBookmarkStore(context)
        english.save("steps-1-p3")
        val fi = context.createConfigurationContext(Configuration().apply { setLocale(Locale.forLanguageTag("fi")) })
        val finnish = GuideBookmarkStore(fi)
        assertEquals(GuideDestination("Kokeile esimerkkirutiinia", "steps-1"),
            finnish.resolve(requireNotNull(finnish.read())))
        finnish.save("steps-1-p3")
        assertEquals(GuideDestination("Try an example routine", "steps-1"),
            english.resolve(requireNotNull(english.read())))
    }

    @Test fun changedTextFallsBackToTheHeadingAndAnUnknownTopicOffersNoAction() {
        val store = GuideBookmarkStore(context)
        store.save("steps-1-p3")
        val saved = requireNotNull(store.read())
        val heading = GuideDestination("Try an example routine", "steps-1")
        assertEquals(heading, store.resolve(saved.replace("\"revision\":\"", "\"revision\":\"old-")))
        assertEquals(heading, store.resolve(saved.replace("\"paragraph\":3", "\"paragraph\":999")))
        assertNull(store.resolve(saved.replace("\"heading\":\"", "\"heading\":\"removed-")))
        assertNull(store.resolve("incomplete"))
    }
}
