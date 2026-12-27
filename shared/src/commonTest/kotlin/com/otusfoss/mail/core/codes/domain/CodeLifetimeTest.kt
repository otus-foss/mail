package com.otusfoss.mail.core.codes.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

private class Lifetime(
    val rule: String,
    val text: String,
    val expected: Duration?,
)

/** Each case is a body under the subject "Your code is 482913", so a code is always found. */
private fun check(vararg cases: Lifetime) =
    cases.forEach { case ->
        val code = findSignInCode(CodeMail("Your code is 482913", listOf(case.text)))
        assertEquals(SignInCode("482913", case.expected), code, "${case.rule}: ${case.text}")
    }

class CodeLifetimeTest {
    @Test
    fun englishPhrases() =
        check(
            Lifetime("valid for", "This code is valid for 10 minutes.", 10.minutes),
            Lifetime("only valid for", "It is only valid for 5 mins.", 5.minutes),
            Lifetime("good for", "The code is good for 1 hour.", 1.hours),
            Lifetime("active for", "Active for ten minutes.", 10.minutes),
            Lifetime("expires in", "Your code expires in 15 minutes.", 15.minutes),
            Lifetime("will expire in", "It will expire in an hour.", 1.hours),
            Lifetime("expire after", "Codes expire after 2 days.", 2.days),
            Lifetime("within", "Please enter it within 10 minutes.", 10.minutes),
            Lifetime("within the next", "Use it within the next 30 minutes.", 30.minutes),
            Lifetime("digits after the word", "Valid for ten (10) minutes.", 10.minutes),
            Lifetime("word after the digits", "Valid for 10 (ten) minutes.", 10.minutes),
            Lifetime("a short unit", "Code expires in 10 min.", 10.minutes),
            Lifetime("hours glued", "Valid for 24h.", 24.hours),
            Lifetime("hyphenated unit", "Valid for 30-minute use.", 30.minutes),
        )

    @Test
    fun theLifetimeOfTheMailIsNotTheCodes() =
        check(
            Lifetime("the email is", "The email is valid for 5 days.", null),
            Lifetime("your email expires", "Your email expires in 5 days.", null),
            Lifetime("sent to your email", "The code we sent to your email is valid for 10 minutes.", 10.minutes),
            Lifetime("the email code", "The email code is valid for 10 minutes.", 10.minutes),
        )

    @Test
    fun otherLanguages() =
        check(
            Lifetime("German gültig für", "Der Code ist gültig für 10 Minuten.", 10.minutes),
            Lifetime("German gültig after", "Er ist 10 Minuten gültig.", 10.minutes),
            Lifetime("German lang gültig", "Er ist zehn Minuten lang gültig.", 10.minutes),
            Lifetime("German läuft ab", "Der Code läuft in einer Stunde ab.", 1.hours),
            Lifetime("German verfällt", "Der Code verfällt nach 15 Min. automatisch.", 15.minutes),
            Lifetime("German without umlaut", "Gueltig fuer 5 Minuten.", 5.minutes),
            Lifetime("German innerhalb", "Bitte geben Sie ihn innerhalb von 10 Minuten ein.", 10.minutes),
            Lifetime("German innerhalb, no code", "Wir melden uns innerhalb von 10 Stunden.", null),
            Lifetime("German innerhalb, code named", "Der Code gilt innerhalb von 10 Minuten.", 10.minutes),
            Lifetime("German Std", "Der Code ist 24 Std. gültig.", 24.hours),
            Lifetime("French valable", "Ce code est valable 10 minutes.", 10.minutes),
            Lifetime("French valable pendant", "Valable pendant une heure.", 1.hours),
            Lifetime("French expire dans", "Ce code expire dans 15 minutes.", 15.minutes),
            Lifetime("French, what the code is for", "Votre code de connexion est valable 10 minutes.", 10.minutes),
            Lifetime("Italian valido per", "Il codice è valido per dieci minuti.", 10.minutes),
            Lifetime("Italian un'ora", "Il codice scade tra un'ora.", 1.hours),
            Lifetime("Dutch geldig", "De code is 10 minuten geldig.", 10.minutes),
            Lifetime("Dutch verloopt", "De code verloopt over 1 uur.", 1.hours),
            Lifetime("Spanish válido por", "El código es válido por 5 minutos.", 5.minutes),
            Lifetime("Spanish caduca", "Caduca en un día.", 1.days),
            Lifetime("Portuguese expira", "O código expira em 30 minutos.", 30.minutes),
        )

    @Test
    fun timesThatSayNothingAboutTheCode() =
        check(
            Lifetime("no time", "Never share this code.", null),
            Lifetime("locked", "After three tries your account is locked for 24 hours.", null),
            Lifetime("business days", "We reply within 2 business days.", null),
            Lifetime("an answer", "Our team will respond within 24 hours.", null),
            Lifetime("a code that has not arrived", "If you don't receive the code within 5 minutes, retry.", null),
            Lifetime("a code on its way", "Your code will arrive within 2 minutes.", null),
            Lifetime("a link", "This sign-in link expires in 24 hours.", null),
            Lifetime("a session", "Your session expires in 30 minutes.", null),
            Lifetime("under a minute", "This code is valid for 0 minutes.", null),
            Lifetime("over a week", "Valid for 30 days.", null),
            Lifetime("a wait", "You can request a new code in 2 minutes.", null),
            Lifetime("seconds", "Request another after 60 seconds.", null),
            Lifetime("a decimal", "Valid for 1.5 hours.", null),
        )

    @Test
    fun withinThatSaysNothingAboutHowLong() =
        check(
            Lifetime("spam folder", "If you don't see the code within 5 minutes, check your spam folder.", null),
            Lifetime("German", "Falls der Code nicht innerhalb von 5 Minuten eintrifft, sende ihn neu.", null),
            Lifetime("Italian", "Se il codice non arriva entro 5 minuti, riprova.", null),
            Lifetime("a new one", "You can only request a new code once within 2 minutes.", null),
            Lifetime("sent twice", "Codes sent within 1 minute are the same.", null),
        )

    @Test
    fun hoursAndMinutes() =
        check(
            Lifetime("and", "This code is valid for 1 hour and 30 minutes.", 90.minutes),
            Lifetime("a space", "This code expires in 1 hour 30 minutes.", 90.minutes),
            Lifetime("und", "Der Code ist gültig für 1 Stunde und 30 Minuten.", 90.minutes),
            Lifetime("et", "Ce code est valable 1 heure et 30 minutes.", 90.minutes),
            Lifetime("e", "Il codice è valido per 1 ora e 30 minuti.", 90.minutes),
            Lifetime("y", "Este código es válido por 1 hora y 30 minutos.", 90.minutes),
            Lifetime("en", "Deze code is geldig gedurende 1 uur en 30 minuten.", 90.minutes),
        )

    @Test
    fun theLifetimeOfSomethingElse() =
        check(
            Lifetime("temporary password", "Your temporary password is valid for 24 hours.", null),
            Lifetime("password reset", "The password reset is valid for 1 hour.", null),
            Lifetime("login", "Your login stays active for 7 days.", null),
            Lifetime("invitation", "This invitation expires in 7 days.", null),
            Lifetime("a trial", "Your trial expires in 3 days.", null),
            Lifetime("a download", "The download is valid for 48 hours.", null),
            Lifetime("a login code is one", "Your login code expires in 10 minutes.", 10.minutes),
            Lifetime(
                "two different",
                "The code is valid for 10 minutes. Your session expires in 30 minutes.",
                null,
            ),
        )

    @Test
    fun onlyTheCodeHasTheCodesLifetime() =
        check(
            Lifetime("a ticket", "Your ticket is valid for 90 minutes.", null),
            Lifetime("German ticket", "Dein Ticket ist 24 Stunden gültig.", null),
            Lifetime("French ticket", "Votre billet est valable 2 heures.", null),
            Lifetime("a guest pass", "Your guest pass is valid for 24 hours.", null),
            Lifetime("a reservation", "Your reservation is good for 15 minutes.", null),
            Lifetime("a prescription", "The prescription is valid for 7 days.", null),
            Lifetime("it, after a ticket", "Your ticket is attached. It is valid for 90 minutes.", null),
            Lifetime("entering a ticket", "Use your ticket within 90 minutes.", null),
            Lifetime("a ticket's validity", "Ticket-Gültigkeit: 90 Minuten", null),
        )

    @Test
    fun theMailAndAnOfferHaveTheirOwnLifetime() =
        check(
            Lifetime("this email", "Your code is 482913. This email is valid for 5 days.", null),
            Lifetime("diese E-Mail", "Ihr Code ist 482913. Diese E-Mail ist gültig für 5 Tage.", null),
            Lifetime("this offer", "Your code is 482913. This offer is valid for 2 days.", null),
            Lifetime("code and link", "Your code is 482913. This code and link expire in 10 minutes.", 10.minutes),
            Lifetime("the link", "Your code is 482913. The code and the link are valid for 10 minutes.", 10.minutes),
            Lifetime("your code and link", "Your code and link are valid for 10 minutes.", 10.minutes),
        )

    @Test
    fun aLinkToEnterTheCodeHasALifetimeOfItsOwn() =
        check(
            Lifetime("one sentence", "The link to enter your code expires in 24 hours.", null),
            Lifetime("two sentences", "Use this link to enter your code. It expires in 24 hours.", null),
            Lifetime("German", "Der Link zur Eingabe des Codes ist 24 Stunden gültig.", null),
        )

    @Test
    fun theCodeAsSubject() =
        check(
            Lifetime("the pin", "Your PIN is valid for 10 minutes.", 10.minutes),
            Lifetime("a one-time password", "The one-time password is valid for 10 minutes.", 10.minutes),
            Lifetime("sent to you", "The code we sent to your email is valid for 10 minutes.", 10.minutes),
            Lifetime("it, after the code", "Your code is below.\n482913\nIt is valid for 10 minutes.", 10.minutes),
            Lifetime("it, after its digits", "Your code is 482913 and is valid for 10 minutes.", 10.minutes),
        )

    @Test
    fun moreWaysToSayIt() =
        check(
            Lifetime("you have", "Your code is below. You have 10 minutes to enter it.", 10.minutes),
            Lifetime("you have, the code", "You have 10 minutes to enter the code.", 10.minutes),
            Lifetime("you have, something else", "You have 10 minutes to enter the draw.", null),
            Lifetime("Gültigkeit", "Gültigkeit: 10 Minuten", 10.minutes),
            Lifetime("durée de validité", "Durée de validité : 15 minutes", 15.minutes),
            Lifetime("valide", "Ce code est valide 10 minutes.", 10.minutes),
        )

    @Test
    fun twoTimesGiveNone() {
        check(
            Lifetime("two codes' times", "Valid for 10 minutes. The backup expires in 1 hour.", null),
            Lifetime("the same twice", "Valid for 60 minutes. It expires in 1 hour.", 1.hours),
        )
    }

    @Test
    fun aPreviewAndAWrappedLineSayItToo() {
        val preview = CodeMail("Sign in", listOf("Your code is 482913. It expires in 10 minutes. Do not sh"))
        assertEquals(10.minutes, findSignInCode(preview)?.lifetime)
        val wrapped = "Here is your code. Please keep in mind that it is only valid for\nthe next 10 minutes."
        check(Lifetime("wrapped paragraph", wrapped, 10.minutes))
    }

    @Test
    fun mailWithoutACodeHasNoLifetime() {
        assertEquals(null, findSignInCode(CodeMail("Sale", listOf("This offer is valid for 10 minutes."))))
    }

    @Test
    fun aLineOfRepeatedPhrasesIsReadWithoutOverflowing() {
        check(Lifetime("repeated", "valid for ".repeat(1_900), null))
        check(Lifetime("repeated numbers", "within 1 ".repeat(2_000), null))
    }

    @Test
    fun aWarningAboutALinkLeavesTheCode() =
        check(
            *listOf(
                "Don't share this link. It expires in 24 hours.",
                "Never forward this sign-in link to anyone. It stays valid for 3 days.",
                "Do not disclose this private URL. It will expire in 2 hours.",
                "Do not give this magic link away. It is active for 45 minutes.",
                "Gib diesen Link nicht weiter. Er ist 24 Stunden gültig.",
                "Ne transmettez à personne ce lien. Il est valable 24 heures.",
                "Non condividere questo collegamento. Il collegamento scade tra un'ora.",
            ).map { Lifetime(it, "Your code is 482913. $it", null) }.toTypedArray(),
            Lifetime("code and link", "Never share this code or link. It expires in 10 minutes.", 10.minutes),
        )

    @Test
    fun aWarningBetweenTheCodeAndItsLifetimeKeepsIt() =
        check(
            *listOf(
                "Do not share it with anyone. It expires in 10 minutes.",
                "Gib ihn niemals weiter. Er ist 10 Minuten gültig.",
                "Ne le partagez avec personne. Il expire dans 10 minutes.",
                "Non condividerlo, non lo condividere. Scade tra 10 minuti.",
            ).map { Lifetime("warning", "Your code is 482913. $it", 10.minutes) }.toTypedArray(),
        )
}
