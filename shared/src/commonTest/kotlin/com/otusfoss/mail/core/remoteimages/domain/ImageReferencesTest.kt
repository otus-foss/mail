package com.otusfoss.mail.core.remoteimages.domain

import kotlin.test.Test
import kotlin.test.assertEquals

class ImageReferencesTest {
    @Test
    fun listsHttpsImagesOnceInOrder() {
        val html =
            """<p><IMG alt=x SRC="https://a.example/1.png?u=1&amp;v=2"><img src='https://b.example/2.gif'>""" +
                """<img src=https://a.example/1.png?u=1&amp;v=2><img src="http://plain.example/3.png"></p>"""
        assertEquals(listOf("https://a.example/1.png?u=1&v=2", "https://b.example/2.gif"), remoteImageUrls(html))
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
}
