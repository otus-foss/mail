package com.otusfoss.mail.core.codes.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.minutes

/** How senders write a code, and what the user types for it. */
private val SHAPES =
    mapOf(
        "4829" to "4829",
        "482913" to "482913",
        "48291374" to "48291374",
        "482 913" to "482913",
        "482-913" to "482913",
        "482\u2011913" to "482913",
        "4829 1374" to "48291374",
        "4 8 2 9 1 3" to "482913",
        "G-482913" to "482913",
        "K7M2QX" to "K7M2QX",
        "DJZ-TLX" to "DJZ-TLX",
        "tt226-5398x" to "tt226-5398x",
        "٤٨٢٩١٣" to "482913",
        "۴۸۲۹۱۳" to "482913",
    )

/** What names a code in front of it, in each language the finder reads and in right-to-left text. */
private val NAMED_BEFORE =
    listOf(
        "Your verification code is",
        "OTP:",
        "Ihr Zugangscode lautet",
        "Ihre TAN:",
        "Je verificatiecode is",
        "Votre code de vérification est",
        "Tu código de verificación es",
        "Seu código de acesso:",
        "رمز OTP الخاص بك هو",
        "\u202Bקוד PIN שלך הוא\u202C",
    )

private val NAMED_AFTER =
    listOf(
        "is your Acme code",
        "ist Ihr Zugangscode",
        "is je code",
        "est votre code",
        "es tu código",
        "é o seu código",
        "هو رمز OTP",
        "הוא קוד PIN",
    )

private val LIFETIMES =
    listOf(
        "This code expires in 10 minutes.",
        "Der Code ist 10 Minuten gültig.",
        "Ce code est valable 10 minutes.",
        "Il codice è valido per dieci minuti.",
    )

/** Text around a code with the numbers mail holds, none of which a word names. */
private const val AROUND = "Acme AG, 8004 Zürich, +41 44 482 91 37.\nThe total was CHF 45.90 on 24.12.2026 at 10:30."

class SignInCodeShapesTest {
    @Test
    fun everyShapeIsFoundInEveryLanguage() =
        everyMail { subject, body, code ->
            assertEquals(SignInCode(code), findSignInCode(CodeMail(subject, listOf(body))), body)
            assertEquals(SignInCode(code), findSignInCode(CodeMail(body, listOf(AROUND))), "as the subject: $body")
            assertEquals(
                SignInCode(code),
                findSignInCode(CodeMail(subject, listOf("$AROUND\n$body\n$AROUND", body))),
                body,
            )
        }

    @Test
    fun everyShapeKeepsItsLifetime() =
        everyMail { subject, body, code ->
            LIFETIMES.forEach { lifetime ->
                val found = findSignInCode(CodeMail(subject, listOf("$body\n$lifetime\n$AROUND")))
                assertEquals(SignInCode(code, 10.minutes), found, "$body $lifetime")
            }
        }

    @Test
    fun listMailAndRepliesHaveNoCodeInAnyShape() =
        everyMail { subject, body, _ ->
            assertEquals(null, findSignInCode(CodeMail(subject, listOf(body), fromList = true)), body)
            assertEquals(null, findSignInCode(CodeMail("Re: $subject", listOf(body))), body)
        }

    @Test
    fun theTextOfListMailAndRepliesIsNeverRead() {
        val texts = CountedTexts("Your code is 482913")

        findSignInCode(CodeMail("Your code", texts, fromList = true))
        findSignInCode(CodeMail("Re: Your code", texts))
        assertEquals(0, texts.reads)

        assertEquals("482913", findSignInCode(CodeMail("Your code", texts))?.value)
        assertEquals(1, texts.reads)
    }

    private fun everyMail(check: (subject: String, body: String, code: String) -> Unit) =
        SHAPES.forEach { (written, code) ->
            NAMED_BEFORE.forEach { check("Acme", "$it $written", code) }
            NAMED_AFTER.forEach { check("Acme", "$written $it", code) }
            check("Acme", "Code\n\n$written", code)
        }
}

/** The one [text] of a mail, counting how often the finder takes it. */
private class CountedTexts(
    private val text: String,
) : AbstractList<String>() {
    var reads = 0
        private set

    override val size = 1

    override fun get(index: Int): String = text.also { reads++ }
}
