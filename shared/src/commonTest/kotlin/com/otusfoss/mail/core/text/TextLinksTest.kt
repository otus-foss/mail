package com.otusfoss.mail.core.text

import kotlin.test.Test
import kotlin.test.assertEquals

class TextLinksTest {
    private fun links(text: String) = textLinks(text).map { text.substring(it.range) to it.url }

    @Test
    fun webAndMailAddressesOpenWhatTheyName() {
        assertEquals(
            listOf(
                "https://otus.test/a?b=1&c=(2)" to "https://otus.test/a?b=1&c=(2)",
                "www.otus.test" to "https://www.otus.test",
                "ada.l+mail@home.test" to "mailto:ada.l+mail@home.test",
            ),
            links("See https://otus.test/a?b=1&c=(2), www.otus.test or write to ada.l+mail@home.test."),
        )
    }

    @Test
    fun aMailAddressThatStartsLikeAWebAddressOpensAsMail() {
        assertEquals(
            listOf(
                "http-support@otus.test" to "mailto:http-support@otus.test",
                "www.info@otus.test" to "mailto:www.info@otus.test",
            ),
            links("Mail http-support@otus.test or www.info@otus.test"),
        )
    }

    @Test
    fun aWebAddressWithAnAtSignStaysAWebAddress() {
        assertEquals(
            listOf(
                "https://ada@otus.test/a" to "https://ada@otus.test/a",
                "www.otus.test/?to=ada@home.test" to "https://www.otus.test/?to=ada@home.test",
            ),
            links("https://ada@otus.test/a and www.otus.test/?to=ada@home.test"),
        )
    }

    @Test
    fun whatSurroundsAnAddressIsNotPartOfIt() {
        listOf("<%s>", "(%s)", "\"%s\"", "%s!", "*%s*", "[%s]").forEach { frame ->
            val url = "https://otus.test/login"
            assertEquals(listOf(url to url), links(frame.replace("%s", url)), frame)
        }
    }

    @Test
    fun otherTextHasNoLinks() {
        assertEquals(emptyList(), links("Meet @ada at 10:30, file://etc, javascript:alert(1), a@b, e.g. this"))
        assertEquals(emptyList(), links("a".repeat(200_000)))
    }
}
