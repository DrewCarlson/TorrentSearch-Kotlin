package torrentsearch.internal

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime

class XmlTest {

    @Test
    fun readsElementsAndText() {
        val root = assertNotNull(
            parseXml(
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <!-- A comment with a <tag> -->
                <rss version='2.0'><channel>
                  <title>Tom &amp; Jerry &#233;&#x1F600;</title>
                  <text><![CDATA[a < b & c]]></text>
                  <newznab:attr name="a>b" value="1 &quot;2&quot;"/>
                </channel></rss>
                """.trimIndent(),
            ),
        )
        assertEquals("rss", root.name)
        assertEquals("2.0", root.attributes["version"])
        val channel = assertNotNull(root.child("channel"))
        assertEquals("Tom & Jerry é😀", channel.child("title")?.text)
        assertEquals("a < b & c", channel.child("text")?.text)
        assertEquals(mapOf("name" to "a>b", "value" to "1 \"2\""), channel.child("newznab:attr")?.attributes)
    }

    @Test
    fun refusesWhatIsNotComplete() {
        assertNull(parseXml(""))
        assertNull(parseXml("no xml"))
        assertNull(parseXml("<rss><channel></rss>"))
        assertNull(parseXml("<rss><channel>"))
        assertNull(parseXml("<rss><item name=\"a"))
        assertNull(parseXml("<a>".repeat(200) + "</a>".repeat(200)))
    }

    @Test
    fun unknownEntitiesStayAsTheyAre() {
        val root = parseXml("""<!DOCTYPE a><a>&custom; &#0;</a>""")
        assertEquals("&custom; &#0;", root?.text)
    }

    @Test
    fun longNamesAreReadQuickly() {
        val time = measureTime { parseXml("<a ${"b".repeat(100_000)}></a>") }
        assertTrue(time < 5.seconds, "took $time")
    }
}
