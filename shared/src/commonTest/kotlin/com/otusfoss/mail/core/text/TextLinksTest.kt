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
