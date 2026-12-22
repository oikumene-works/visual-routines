package io.github.ewoc2026.visualroutines

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.*
import org.junit.Test
import org.w3c.dom.Element

/** Read source XML before Android can replace a missing translation with the default text. */
class TranslationResourcesTest {
    private val res = File("src/main/res")
    private val xml = DocumentBuilderFactory.newInstance().apply {
        setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
    }.newDocumentBuilder()
    private val defaultLanguage = requireNotNull(RoutineReadingLanguage.English.languageTag)
    private val interfaces = AppLanguageChoice.entries.mapNotNull { it.tag }
    private val reading = RoutineReadingLanguage.entries.mapNotNull { it.languageTag }

    private fun Element.children(): List<Element> =
        (0 until childNodes.length).mapNotNull { childNodes.item(it) as? Element }

    private fun texts(tag: String): Map<String, Element> {
        val folder = res.resolve(if (tag == defaultLanguage) "values" else "values-$tag")
        val files = requireNotNull(folder.listFiles()) { "Missing $folder" }
        return files.filter { it.extension == "xml" }.flatMap { xml.parse(it).documentElement.children() }
            .filter { it.tagName in setOf("string", "string-array", "plurals") }
            .associateBy { it.getAttribute("name") }
    }

    @Test fun declaredInterfacesMatchBothPickersAndHaveExactLanguageMarkers() {
        val declared = xml.parse(res.resolve("xml/locale_config.xml")).documentElement.children()
            .map { it.getAttribute("android:name") }
        assertEquals(interfaces.sorted(), declared.sorted())
        assertEquals(interfaces.distinct(), interfaces)
        assertEquals(reading.distinct(), reading)
        assertTrue(defaultLanguage in interfaces)
        assertTrue(reading.containsAll(interfaces))
        for (tag in interfaces) {
            val strings = texts(tag)
            for (marker in listOf("interface_language_tag", "example_content_language")) {
                assertEquals("$tag/$marker", tag, strings[marker]?.textContent)
            }
        }
    }

    @Test fun allInterfacesContainTheCompleteLocalTextAndGuideKeys() {
        val base = texts(defaultLanguage)
        val required = base.filterValues { it.getAttribute("translatable") != "false" }.keys
        for (tag in interfaces) {
            val local = texts(tag)
            assertEquals("$tag missing translations", emptySet<String>(), required - local.keys)
            assertEquals("$tag unknown translations", emptySet<String>(), local.keys - base.keys)
            for (key in required) {
                val path = "$tag/$key"
                val source = base.getValue(key)
                val target = local.getValue(key)
                assertEquals(path, source.tagName, target.tagName)
                when (source.tagName) {
                    "string" -> {
                        val expected = when {
                            // The Finnish visible labels omit the number. The spoken labels keep it.
                            tag == "fi" && key in setOf("step_note_label", "step_image_description_label") -> emptySet()
                            // Finnish confirms the step only. English also names the image.
                            tag == "fi" && key in setOf("step_image_selected_announcement",
                                "step_image_replaced_announcement") -> setOf("%1\$d")
                            else -> arguments(base.resolve(key), path)
                        }
                        assertEquals(path, expected, arguments(local.resolve(key), path))
                    }
                    "plurals" -> {
                        val quantities = target.children().associateBy { it.getAttribute("quantity") }
                        val original = source.children().associateBy { it.getAttribute("quantity") }
                        assertTrue(path, "other" in quantities)
                        if (tag in setOf("en", "fi")) assertEquals(path, setOf("one", "other"), quantities.keys)
                        for ((quantity, item) in quantities) {
                            val pattern = original[quantity] ?: original.getValue("other")
                            assertEquals("$path/$quantity", arguments(pattern.textContent, path),
                                arguments(item.textContent, path))
                        }
                    }
                    "string-array" -> {
                        val items = target.children()
                        assertTrue(path, items.isNotEmpty() && items.all { it.textContent.isNotBlank() })
                        // The guide generator checks topic structure. Languages can split paragraphs differently.
                        if (!key.startsWith("guide_")) assertEquals(path, source.children().size, items.size)
                    }
                }
            }
        }
    }

    @Test fun readingOnlyDescriptionsStayIndependentOfInterfaceLocales() {
        val base = texts(defaultLanguage)
        val descriptions = base.keys.filter { it.startsWith("bundled_image_") && it.endsWith("_description") }
        assertEquals(BundledImageLibrary.all.size, descriptions.size)
        for (tag in reading - interfaces.toSet()) {
            assertFalse("Unexpected interface for $tag", res.resolve("values-$tag").exists())
            for (key in descriptions) {
                val translated = "${key}_$tag"
                assertEquals(translated, "false", base.getValue(translated).getAttribute("translatable"))
                assertTrue(translated, base.resolve(translated).isNotBlank())
            }
        }
    }

    private fun Map<String, Element>.resolve(key: String): String {
        var name = key
        val visited = mutableSetOf<String>()
        while (true) {
            check(visited.add(name)) { "Cyclic reference in $key" }
            val value = getValue(name).textContent
            if (!value.startsWith("@string/")) return value
            name = value.removePrefix("@string/")
        }
    }

    // Ordering and reuse are translation choices. The argument index and type are the contract.
    private val placeholder = Regex("""%[1-9][0-9]*[$][ds]""")
    private val formatStart = Regex("""%(?:[0-9]+[$]|[a-zA-Z])""")

    private fun arguments(text: String, path: String): Set<String> {
        // The Finnish system-theme title already includes the full description.
        assertTrue("Empty text in $path", text.isNotBlank() || path == "fi/appearance_system_description")
        val unescaped = text.replace("%%", "")
        val args = placeholder.findAll(unescaped).map { it.value }.toSet()
        // A literal percentage in unformatted prose has no argument contract.
        if (args.isNotEmpty() || formatStart.containsMatchIn(unescaped)) {
            assertFalse("Unexpected format in $path: $text", '%' in placeholder.replace(unescaped, ""))
        }
        return args
    }
}
