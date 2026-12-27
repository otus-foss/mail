package com.otusfoss.mail.core.messages.domain.quotes

import com.otusfoss.mail.core.messages.domain.parseMessageDate
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

/** The lines mail apps write above a quote, and blocks that look like one and are none. */
class QuoteFormsTest {
    private val headers =
        listOf(
            "Le 19 janv. 2027 à 10:02, Karen Dill <k@example.org> a écrit :",
            "Le 19 janv. 2027 à 10:02, Karen Dill\na écrit :",
            "Le 19/01/2027 à 10h02, Karen Dill a écrit\u00A0:",
            "Il giorno mar 19 gen 2027 alle ore 10:02 Karen Dill <k@example.org> ha scritto:",
            "Il giorno mar 19 gen 2027 alle ore 10:02 Karen Dill\nha scritto:",
            "Il 19/01/2027 10:02, Karen Dill ha scritto:",
            "-----Message d'origine-----",
            "-----Message d’origine-----",
            "-----Message\nd'origine-----",
            "-----Messaggio originale-----",
            "-----Messaggio\noriginale-----",
            "Karen Dill <k@example.org> wrote:",
            "Karen Dill <k@example.org>\nwrote:",
        )

    @Test
    fun eachEndsTheSendersOwnTextAlsoWrapped() {
        headers.forEach {
            val own = ownText("Thanks.\n\n$it\nInvoice 4411, due on 29.01.2027")
            assertEquals("Thanks.", own.text.trim(), it)
        }
    }

    @Test
    fun theFoldCutsAtThemToo() {
        headers
            .filterNot { it.startsWith("-----M") && '\n' in it }
            .forEach { assertEquals("Thanks.", splitPlainQuote("Thanks.\n\n$it\n> Due on 29.01.2027")?.body, it) }
    }

    @Test
    fun theyNameWhoWroteTheQuote() {
        assertEquals("Karen Dill", attributionHeader(headers[0])?.name)
        assertEquals("k@example.org", attributionHeader(headers[3])?.address)
        assertEquals("Karen Dill", attributionHeader("Il 19/01/2027 10:02, Karen Dill ha scritto:")?.name)
        assertNull(attributionHeader("Karen Dill <k@example.org> wrote:")?.date)
    }

    @Test
    fun aSentenceThatQuotesSomeoneIsNoHeader() {
        listOf(
            "Il mio capo ha scritto:",
            "Le directeur a écrit :",
            "Here is what she wrote:",
            "As our friend at the desk of the hotel <desk@example.org> wrote:",
        ).forEach { assertNull(attributionHeader(it), it) }
    }

    @Test
    fun aTuesdayShortenedAsMarchKeepsItsMonth() {
        listOf("mar. 13 oct. 2026", "mar 13 ott 2026").forEach {
            assertEquals(LocalDate(2026, 10, 13), parseMessageDate(it), it)
        }
        assertEquals(LocalDate(2026, 3, 10), parseMessageDate("Tue, Mar 10, 2026"))
    }

    @Test
    fun anOutlookHeaderSaysWhenItWasSent() {
        listOf(
            "From: Ada\nSent: Monday\nTo: Robin",
            "Von: Ada\nGesendet: Montag\nAn: Robin",
            "De : Ada\nEnvoyé : lundi\nÀ : Robin",
            "Da: Ada\nInviato: lunedì\nA: Robin",
            "From: Ada\nDate: Monday\nTo: Robin\nSubject: Bill",
        ).forEach { assertEquals("Hi", ownText("Hi\n$it\nold").text, it) }
        listOf(
            "From: Harbour Design\nTo: Robin\nSubject: Invoice 4411\nDue date: 29.01.2027",
            "From: Zurich\nTo: Vienna\nDate: 12.03.2027",
        ).forEach {
            val own = ownText("$it\nThank you.")
            assertFalse(own.headed, it)
            assertEquals("$it\nThank you.", own.text)
        }
    }
}
