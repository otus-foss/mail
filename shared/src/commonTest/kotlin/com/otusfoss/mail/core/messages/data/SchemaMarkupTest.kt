package com.otusfoss.mail.core.messages.data

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SchemaMarkupTest {
    private fun assertItems(
        html: String,
        vararg expected: String,
    ) = assertEquals(expected.map(Json::parseToJsonElement), schemaItems(html))

    private fun script(json: String) = """<script type="application/ld+json">$json</script>"""

    private fun typesOf(html: String) = schemaItems(html).map { it["@type"].text() }

    @Test
    fun typesAreReadWithoutTheirAddressOrPrefix() {
        listOf("http://schema.org/", "https://schema.org/", "https://www.schema.org/", "schema:", "").forEach {
            assertItems(script("""{"@type":"${it}Order"}"""), """{"@type":"Order"}""")
        }
        assertItems(
            script("""{"@type":["http://schema.org/Product","schema:Car"],"part":{"@type":"schema:Offer"}}"""),
            """{"@type":["Product","Car"],"part":{"@type":"Offer"}}""",
        )
        assertEquals(
            listOf("http://data-vocabulary.org/Event"),
            typesOf(script("""{"@type":"http://data-vocabulary.org/Event"}""")),
        )
    }

    @Test
    fun arraysAndGraphsHoldSeveralItems() {
        val graph = """{"@context":"https://schema.org","@graph":[{"@type":"A"},{"@type":"B"},{"name":"untyped"}]}"""
        assertEquals(listOf("A", "B"), typesOf(script(graph)))
        assertEquals(listOf("A", "B"), typesOf(script("""[{"@type":"A"},[{"@type":"B"}]]""")))
    }

    @Test
    fun scriptsAreReadWithParametersCapitalsAndWrappers() {
        val item = """{"@type":"Order"}"""
        listOf(
            """<script type="application/ld+json; charset=utf-8">$item</script>""",
            """<SCRIPT TYPE='APPLICATION/LD+JSON'>$item</SCRIPT>""",
            """<script type="application/ld&#x2B;json">$item</script>""",
            script("<!-- $item -->"),
            script("//<![CDATA[\n$item\n//]]>"),
            script("/*<![CDATA[*/ $item /*]]>*/"),
            script("<![CDATA[$item]]>"),
            script("$item;"),
            script("/* booking */ $item"),
        ).forEach { assertEquals(listOf("Order"), typesOf(it), it) }
    }

    @Test
    fun aBrokenScriptIsSkippedAndTheOthersCount() {
        val html = script("""{"@type":"A" "b":1}""") + script("""{"@type":"B"}""") + "<script>var a = {};</script>"
        assertEquals(listOf("B"), typesOf(html))
    }

    @Test
    fun aCommaAfterTheLastEntryIsTolerated() {
        assertItems(script("""{"@type":"A","b":[1,2,],}"""), """{"@type":"A","b":[1,2]}""")
    }

    @Test
    fun referencesInJsonStringsAreDecodedOnceAsInMicrodata() {
        val json = script("""{"@type":"A","name":"Z&uuml;rich &amp;amp; Bern","at":{"name":"L&#39;Aube"}}""")
        val microdata =
            """<div itemscope itemtype="https://schema.org/A"><meta itemprop="name" content="Z&uuml;rich &amp;amp; Bern">
            <div itemprop="at" itemscope><span itemprop="name">L&#39;Aube</span></div></div>"""
        listOf(json, microdata).forEach {
            assertItems(it, """{"@type":"A","name":"Zürich &amp; Bern","at":{"name":"L'Aube"}}""")
        }
    }

    @Test
    fun microdataNestsAndReadsValuesFromTheirAttributes() {
        val html = """
            <div itemscope itemtype="http://schema.org/FlightReservation">
              <meta itemprop="reservationNumber" content="AB&#49;2">
              <link itemprop="reservationStatus" href="http://schema.org/ReservationConfirmed">
              <div itemprop="reservationFor" itemscope itemtype="http://schema.org/Flight">
                <time itemprop="departureTime" datetime="2027-03-12T20:00">12 March</time>
                <div itemprop="departureAirport" itemscope itemtype="http://schema.org/Airport">
                  <span itemprop="name">Z&uuml;rich <b>Airport</b></span>
                </div>
                <img itemprop="image" src="https://example.org/a.png"/>
              </div>
            </div>
        """
        assertItems(
            html,
            """{"@type":"FlightReservation","reservationNumber":"AB12",
                "reservationStatus":"http://schema.org/ReservationConfirmed",
                "reservationFor":{"@type":"Flight","departureTime":"2027-03-12T20:00",
                  "departureAirport":{"@type":"Airport","name":"Zürich Airport"},
                  "image":"https://example.org/a.png"}}""",
        )
    }

    @Test
    fun aPropertyThatStandsTwiceBecomesAnArray() {
        val html = """
            <div itemscope itemtype="https://schema.org/Order https://schema.org/Product">
              <span itemprop="name sku">One</span><span itemprop="name">Two</span>
            </div>
        """
        assertItems(html, """{"@type":["Order","Product"],"name":["One","Two"],"sku":"One"}""")
    }

    @Test
    fun itemsThatArePropertiesOfNothingStandAlone() {
        val html = """
            <div itemscope itemtype="https://schema.org/A">
              <div itemscope itemtype="https://schema.org/B"><span itemprop="name">inner</span></div>
              <span itemprop="name">outer</span>
            </div>
            <span itemprop="name">stray</span>
        """
        assertItems(html, """{"@type":"B","name":"inner"}""", """{"@type":"A","name":"outer"}""")
    }

    @Test
    fun unclosedElementsStillEndWithTheirItem() {
        val html = """
            <table><tr><td itemscope itemtype="https://schema.org/A">
              <p itemprop="name">First<p itemprop="description">Second
              <span itemprop="sku">Third
            </td></tr></table>
            <div>after</div>
        """
        assertItems(html, """{"@type":"A","name":"First","description":"Second Third","sku":"Third"}""")
        assertItems(
            """<div itemscope itemtype="https://schema.org/A"><span itemprop="name">Open""",
            """{"@type":"A","name":"Open"}""",
        )
    }

    @Test
    fun aClassNamedItemDoesNotStartAnItem() {
        val before = """<div class="order-item">""".repeat(100)
        val item = """<div itemscope itemtype="https://schema.org/A"></div>"""
        assertEquals(listOf("A"), typesOf(before + item))
    }

    @Test
    fun commentsStylesAndTemplatesHoldNoItems() {
        val item = """<div itemscope itemtype="https://schema.org/A"></div>"""
        listOf("<!-- $item -->", "<style>$item</style>", "<template>$item</template>", "a < b itemscope").forEach {
            assertTrue(schemaItems(it).isEmpty(), it)
        }
    }

    @Test
    fun anItemOpenWhereALongBodyIsCutIsLeftOut() {
        val closed = """<div itemscope itemtype="https://schema.org/A"></div>"""
        val open = """<div itemscope itemtype="https://schema.org/B">"""
        assertEquals(listOf("A"), typesOf(closed + open + "x".repeat(200_000)))
    }
}
