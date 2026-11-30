package com.otusfoss.mail.core.remoteimages.domain

import kotlin.test.Test
import kotlin.test.assertEquals

class TrackingPixelsTest {
    @Test
    fun dropsTinyAndHiddenImages() {
        val html =
            """
            <img src="https://a.example/logo.png" width="120" height="40">
            <img src="https://t.example/open.gif" width="1" height="1">
            <img src="https://t.example/zero.gif" width=0 height=0>
            <img src='https://t.example/px.gif' WIDTH="2px" HEIGHT="1">
            <img src="https://t.example/none.gif" style="display: none !important">
            <img src="https://t.example/hidden.gif" style="border:0;visibility:hidden">
            <img src="https://t.example/w0.gif" style="width:0;max-width:100%">
            <img src="https://t.example/h0.gif" style="HEIGHT: 0px">
            <img src="https://b.example/photo.jpg" style="width:600px;height:auto">
            """.trimIndent()
        assertEquals(listOf("https://a.example/logo.png", "https://b.example/photo.jpg"), visibleImageUrls(html))
    }

    @Test
    fun keepsImagesThatOnlyLookSmall() {
        val html =
            """
            <img src="https://a.example/one-side.png" width="1">
            <img src="https://a.example/percent.png" width="1%" height="1%">
            <img src="https://a.example/spacer.gif" width="1" height="1" style="width:600px;height:20px">
            <img src="https://a.example/max.png" style="max-width:0">
            <img src="https://a.example/three.png" width="3" height="1">
            <img src="https://a.example/plain.png">
            """.trimIndent()
        assertEquals(remoteImageUrls(html), visibleImageUrls(html))
    }

    @Test
    fun keepsAnAddressThatAVisibleImageAlsoShows() {
        val html =
            """<img src="https://a.example/x.png" width="1" height="1"><img src="https://a.example/x.png" width="300">"""
        assertEquals(listOf("https://a.example/x.png"), visibleImageUrls(html))
    }
}
