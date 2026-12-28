package com.otusfoss.mail.core.remoteimages.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime

class ImageReferencesTest {
    @Test
    fun listsHttpsImagesOnceInOrder() {
        val html =
            """<p><IMG alt=x SRC="https://a.example/1.png?u=1&amp;v=2"><img src='https://b.example/2.gif'>""" +
                """<img src=https://a.example/1.png?u=1&amp;v=2><img src="http://plain.example/3.png"></p>"""
        assertEquals(listOf("https://a.example/1.png?u=1&v=2", "https://b.example/2.gif"), remoteImageUrls(html))
    }

    @Test
    fun readsNumberedCharactersInAnAddress() {
        val html = """<img src="https://a.example/1.png?u&#x3D;1&#38;v&#61;2&AMP;w=3">"""
        assertEquals(listOf("https://a.example/1.png?u=1&v=2&w=3"), remoteImageUrls(html))
    }

    @Test
    fun usesTheFirstSrcsetCandidateWithoutSrc() {
        val html = """<img srcset="https://c.example/small.jpg 1x, https://c.example/big.jpg 2x">"""
        assertEquals(listOf("https://c.example/small.jpg"), remoteImageUrls(html))
    }

    @Test
    fun ignoresInlineAndCidImages() {
        val html = """<img src="data:image/png;base64,AAAA"><img src="cid:logo@x">"""
        assertEquals(emptyList(), remoteImageUrls(html))
    }

    @Test
    fun aQuotedGreaterThanSignDoesNotEndTheTag() {
        val html =
            """<img alt="a > b" src="https://a.example/1.png">""" +
                "<img alt='>' srcset=\"https://b.example/2.png\t2x\">"
        assertEquals(listOf("https://a.example/1.png", "https://b.example/2.png"), remoteImageUrls(html))
    }

    @Test
    fun aTruncatedBodyKeepsTheTagsBeforeTheCut() {
        val html = """<img src="https://a.example/1.png"><p>text<img src="https://a.example/2"""
        assertEquals(listOf("https://a.example/1.png"), remoteImageUrls(html))
    }

    @Test
    fun otherTagsAndOverlongTagsAreSkipped() {
        val long = "x".repeat(MAX_TAG_CHARS)
        val html =
            """<image src="https://a.example/no.png"><img alt="$long" src="https://a.example/long.png">""" +
                """<img src="https://a.example/yes.png">"""
        assertEquals(listOf("https://a.example/yes.png"), remoteImageUrls(html))
    }

    @Test
    fun unclosedTagsTakeLinearTime() {
        val hostile = "<img ".repeat(80_000) + "<img src=\"" + "a".repeat(400_000)
        val elapsed = measureTime { assertEquals(emptyList(), remoteImageUrls(hostile)) }
        assertTrue(elapsed < 5.seconds, "took $elapsed")
    }
}
