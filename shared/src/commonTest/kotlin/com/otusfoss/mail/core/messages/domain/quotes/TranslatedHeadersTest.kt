package com.otusfoss.mail.core.messages.domain.quotes

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Outlook writes the header above a quote in the sender's language. */
class TranslatedHeadersTest {
    private val french =
        listOf("De\u00A0: Ada <ada@example.org>", "Envoyé\u00A0: lundi 4 janvier", "À\u00A0: Alex", "Objet : Devis")
    private val italian =
        listOf("Da: Ada <ada@example.org>", "Inviato: lunedì 4 gennaio", "A: Alex", "Oggetto: Preventivo")

    @Test
    fun frenchAndItalianFieldsNameTheSenderOfAPlainQuote() {
        listOf(french, italian).forEach { fields ->
            val text = "Merci.\n\n-----Original Message-----\n${fields.joinToString("\n")}\n\nTexte"
            val quote = splitPlainQuote(text)
            assertEquals("Ada", quote?.header?.name, text)
            assertEquals("Texte", quote?.quoted, text)
        }
    }

    @Test
    fun frenchAndItalianFieldsSplitAnOutlookDesktopReply() {
        listOf(french, italian).forEach { fields ->
            val header = "<div style=\"border:none;border-top:solid\"><p>${fields.joinToString("<br>")}</p></div>"
            val split = splitHtmlQuote("<p>Merci.</p>$header<p>Texte</p>")
            assertEquals("<p>Merci.</p>", split?.main, header)
            assertEquals("Ada", split?.header?.name, header)
        }
    }

    @Test
    fun aLoneFieldIsNoHeader() {
        assertNull(fieldsHeader(listOf("De : Lausanne")))
        assertNull(fieldsHeader(listOf("Da: domani")))
        val bordered = "<div style=\"border-top:solid\">De : Lausanne</div>"
        assertNull(splitHtmlQuote("<p>Voici.</p>$bordered<p>Suite</p>"))
    }
}
