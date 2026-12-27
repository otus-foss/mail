package com.otusfoss.mail.core.messages.data

import com.otusfoss.mail.testing.withinTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

class HtmlTextTest {
    @Test
    fun aNewsletterReadsAsItsVisibleText() {
        val html =
            """
            <!DOCTYPE html><html><head><meta charset="utf-8"><title>Weekly news</title>
            <style>p { color: red; } a > b { }</style><script>if (a < b) document.write("<p>Hi</p>")</script>
            </head><body><!-- tracking --><table><tr><td><h1>Hello&nbsp;Ada</h1>
            <p>Two    lines<br>in   one paragraph.</p>
            <p>Prices &lt; &euro;5 &amp; more&hellip;</p></td></tr></table></body></html>
            """.trimIndent()
        assertEquals("Hello Ada\n\nTwo lines\nin one paragraph.\n\nPrices < €5 & more…", html.htmlToText())
    }

    @Test
    fun blocksStartNewLinesAndCellsStayApart() {
        val html =
            "<div>One</div><div>Two</div>Three<ul><li>Four</li><li>Five</li></ul><hr>Six" +
                "<table><tr><td>A</td><td>B</td></tr><tr><th>C</th></tr></table>"
        assertEquals("One\nTwo\nThree\n\nFour\nFive\n\nSix\n\nA B\nC", html.htmlToText())
    }

    @Test
    fun breaksNeverLeaveMoreThanOneBlankLine() {
        assertEquals("Line\n\nGap", "Line<br><br>Gap".htmlToText())
        assertEquals("Hi\n\nthere", "<br><p>Hi</p><br><br><br><p></p><div></div>there<br>".htmlToText())
        assertEquals("Hello world again", "  Hello\n   world\r\n\tagain  ".htmlToText())
    }

    @Test
    fun onlyTheFindersReadingMarksWhereCellsEnd() {
        val rows =
            "<table><tr><td></td><td colspan=2>Dates</td></tr>" +
                "<tr><td>88213</td><td></td><td>29 January</td></tr><tr><td>Total</td><td></td></tr></table>"
        assertEquals("Dates\n88213 29 January\nTotal", rows.htmlToText())
        assertEquals("\tDates\t\n88213\t\t29 January\nTotal\t", rows.htmlToText(markCells = true))
        // Blocks set on lines of their own stay as they are, and hostile rows add only so much.
        assertEquals(
            "A\nB",
            "<table><tr><td><p>A</p></td><td><p>B</p></td></tr></table>"
                .htmlToText(
                    markCells = true,
                ).replace("\n\n", "\n"),
        )
        // A cell that runs over two lines keeps its last one to itself.
        val stacked = "<tr><td>A<br>1</td><td>B<br>2</td><td>C</td></tr><tr><td>D</td><td>E</td></tr>"
        assertEquals("A\n1\nB\n2\nC\nD\tE", "<table>$stacked</table>".htmlToText(markCells = true))
        // A cell that spans rows holds its column in the rows below.
        val first = "<tr><td rowspan=2>A</td><td>B</td><td rowspan=2>C</td></tr>"
        val spanning = "$first<tr><td>D</td></tr><tr><td>E</td></tr>"
        assertEquals("A\tB\tC\n\tD\t\nE", "<table>$spanning</table>".htmlToText(markCells = true))
        val hostile = "<td colspan=999999999>".repeat(10_000) + "x"
        assertEquals(51, hostile.htmlToText(markCells = true).length)
    }

    @Test
    fun characterReferencesAreDecodedOnceAndNeverBecomeMarkup() {
        assertEquals("é é é 😀 😀", "&#233; &#xE9; &#XE9 &#128512; &#x1F600;".htmlToText())
        assertEquals(List(4) { "\uFFFD" }.joinToString(" "), "&#0; &#xD800; &#x110000; &#99999999999;".htmlToText())
        assertEquals("<b>bold</b> &amp;", "&lt;b&gt;bold&lt;/b&gt; &amp;amp;".htmlToText())
        // Browsers read 128 to 159 as Windows-1252, which old mail tools still write for quotes and dashes.
        assertEquals("don’t – “q” €5 Ÿ", "don&#146;t &#150; &#147;q&#148; &#x80;5 &#159;".htmlToText())
        assertEquals(
            "AT&T &copy2026 &unknown; a=1&b=2 & &; &#",
            "AT&T &copy2026 &unknown; a=1&b=2 & &; &#".htmlToText(),
        )
    }

    @Test
    fun accentedLettersWrittenByNameAreDecoded() {
        assertEquals(
            "Zürich fällig Année già Straße Œuvre",
            "Z&uuml;rich f&auml;llig Ann&eacute;e gi&agrave; Stra&szlig;e &OElig;uvre".htmlToText(),
        )
        // The names are case-sensitive, and the last one of the run is in its place.
        assertEquals("Ö ö ÿ", "&Ouml; &ouml; &yuml;".htmlToText())
    }

    @Test
    fun aQuotedGreaterThanSignDoesNotEndATag() {
        val html = """<a href="https://x.example/?a>b" title='1 > 0'>Link</a> <span title=it's>ok</span>"""
        assertEquals("Link ok", html.htmlToText())
    }

    @Test
    fun commentsAndHiddenElementsDropTheirContent() {
        assertEquals("xyw", "<!-->x<!--->y<!-- z -->w".htmlToText())
        assertEquals(
            "Everyone",
            "<!--[if mso]><table><tr><td>Outlook</td></tr></table><![endif]-->Everyone".htmlToText(),
        )
        assertEquals("Shown", "<!--[if !mso]><!-->Shown<!--<![endif]-->".htmlToText())
        assertEquals("c", "<STYLE>a</styles>b</Style >c".htmlToText())
        assertEquals("1 < 2 and 3 <= 4", "1 < 2 and 3 <= 4".htmlToText())
    }

    @Test
    fun markupCutOffAtTheEndIsDropped() {
        listOf("Start<a href=\"https://example", "Start<!-- never closed", "Start<style>p{}", "Start<title>T")
            .forEach { assertEquals("Start", it.htmlToText(), it) }
        assertEquals("Start&am", "Start&am".htmlToText())
    }

    @Test
    fun hugeMalformedMarkupIsReadInOnePass() {
        // Each would take minutes if a search restarted at every position.
        val dropped = listOf("<!--", "<a title='", "<style>", "</styl", "<x", "<!x", "<p>")
        dropped.forEach { assertEquals("", it.repeat(REPEATS).htmlToText(), it) }
        val kept = listOf("&#", "&amp", "<")
        kept.forEach { assertEquals(it.repeat(REPEATS).length, it.repeat(REPEATS).htmlToText().length, it) }
    }

    private companion object {
        const val REPEATS = 100_000
    }

    @Test
    fun hiddenElementsLeftOpenAreNotSearchedAgainFromEachOne() {
        // Searching to the end from each of them takes minutes.
        val open = "<p hidden>x".repeat(100_000)
        val nested = "<div hidden>".repeat(100_000) + "</span>".repeat(100_000)
        withinTime(5.seconds) { listOf(open, nested).forEach { assertTrue(it.htmlToText().isEmpty()) } }
        // As in a browser, one left open holds all that follows it, and a closed one ends at its end tag.
        assertEquals("ac", "a<div hidden>b<div></div></div>c".htmlToText())
        assertEquals("a", "a<div hidden><div>b</div><div hidden>c</div><div>d</div>".htmlToText())
    }

    @Test
    fun hiddenElementsAndTheirNestedContentGo() {
        val html =
            "<div style=\"display: none; max-height: 0\">Preview <div>text</div> here</div>" +
                "<p>Shown</p><span hidden>Secret</span><div style=\"VISIBILITY:hidden\">Gone</div>After"
        assertEquals("Shown\n\nAfter", html.htmlToText())
    }

    @Test
    fun wordsThatOnlyContainHiddenHideNothing() {
        val html =
            "<div style=\"overflow: hidden !important\">One</div><div class=\"hidden md:block\">Two</div>" +
                "<div style=\"backface-visibility: hidden\">Three</div><a title=\"Show hidden\">Four</a>"
        assertEquals("One\nTwo\nThree\nFour", html.htmlToText())
    }

    @Test
    fun aHiddenElementLeftOpenEndsWhereABrowserEndsIt() {
        assertEquals("Your code\n\nEnd", "<p hidden>Preview<p>Your code</p>End".htmlToText())
        assertEquals("A\nC", "<ul><li>A<li hidden>B<li>C</ul>".htmlToText())
        assertEquals("Shown", "<table><tr><td><span hidden>Secret</td><td>Shown</td></tr></table>".htmlToText())
    }

    @Test
    fun commentsAndEmptyElementsInsideAHiddenOneDoNotKeepItOpen() {
        assertEquals("Body", "<div style=\"display:none\"><!--[if mso]><div><![endif]-->x</div>Body".htmlToText())
        assertEquals("Body", "<div style=\"display:none\"><br/><img/></div>Body".htmlToText())
    }

    @Test
    fun aHiddenElementLeavesNoBreak() {
        assertEquals("Hello World", "Hello <div style=\"display:none\">x</div>World".htmlToText())
    }

    @Test
    fun hidingAnEmptyElementHidesNothingAfterIt() {
        assertEquals("Shown", "<img style=\"display:none\" src=\"x\">Shown".htmlToText())
        assertEquals("Shown", "<svg><path style=\"display:none\"/></svg>Shown".htmlToText())
        // HTML elements have no `/>` form, so a browser leaves this one open.
        assertEquals("", "<div style=\"display:none\"/>Gone".htmlToText())
    }

    @Test
    fun textHiddenTheWayPreviewLinesHideItGoes() {
        listOf(
            "font-size:0",
            "font-size: 0px !important",
            "max-height:0",
            "max-height:0px; overflow:hidden",
            "mso-hide:all; font-size:0; max-height:0",
            "opacity:0",
        ).forEach { assertEquals("Body", "<div style=\"$it\">Preview</div>Body".htmlToText(), it) }
        listOf(
            "font-size:0.9em",
            "font-size:10px",
            "max-height:0.5em",
            "max-height:100px",
            "mso-hide:all",
            "opacity:0.5",
        ).forEach {
            assertEquals("Shown\nBody", "<div style=\"$it\">Shown</div>Body".htmlToText(), it)
        }
    }

    @Test
    fun aColumnWithNoFontSizeKeepsWhatSizesItsTextAgain() {
        val columns =
            """<table><tr><td style="font-size:0px"><div style="font-size:0">
            <div style="font-family:Arial;font-size:13px">Due 29.01.2027</div></div></td></tr></table>"""
        assertEquals("Due 29.01.2027", columns.htmlToText())
        assertEquals("Due", "<div style=\"font-size:0\"><p style=\"font: 14px Arial\">Due</p></div>".htmlToText())
        assertEquals("After", "<div style=\"font-size:0\"><b style=\"font-size:0\">x</b></div>After".htmlToText())
    }
}
