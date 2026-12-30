package com.otusfoss.mail.core.dates.data

import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.dates.domain.DateMail
import com.otusfoss.mail.core.dates.domain.findWrittenDates
import com.otusfoss.mail.core.messages.data.ServerSites
import com.otusfoss.mail.testing.ADA_LOGIN
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

/** A mail from an unverified sender gives only how long its code works, so nothing else of it is read. */
class UnverifiedSenderReadTest {
    private val cache = InMemoryMailCache()

    @Test
    fun onlyAVerifiedSendersMailIsSearchedForDates() =
        runTest {
            val searched = mutableListOf<String>()
            val finder = { mail: DateMail -> findWrittenDates(mail).also { searched += mail.subject } }
            val reader = MailDateReader({ TimeZone.UTC }, written = finder)
            val counting = DateRecords(cache, reader, ServerSites(testSuffixes()), { ADA_LOGIN })
            val emails =
                listOf(
                    shopMail("due", verified = false, subject = "Unverified invoice"),
                    shopMail("code", CODE, verified = false, subject = "Unverified sign in"),
                    shopMail("shop", subject = "Verified invoice"),
                )

            val read = counting.read(cache, "ada", emails)

            assertEquals(listOf("Verified invoice"), searched)
            assertEquals(10.minutes, read.getValue("code").found.codeLifetime)
        }

    @Test
    fun anUnverifiedSendersCodeKeepsTheLifetimeAFullReadFinds() {
        val codes =
            listOf(
                "Your sign-in code is 482913. It expires in 1 hour.",
                "Dein Code lautet 482913. Er ist 15 Minuten gültig.",
                "Votre code de vérification est 482913. Ce code expire dans 15 minutes.",
                "Il tuo codice di accesso è 482913. Il codice scade tra un'ora.",
                "Your code is 482913. Your new code is 771204. It is valid for 10 minutes.",
                "The bill is payable by 29 January 2027.",
            )
        val mails =
            codes.flatMap { text ->
                listOf("Sign in", "Re: Sign in", "Fwd: Sign in").flatMap { subject ->
                    val plain = dateMail(plain = text, subject = subject)
                    listOf(plain, dateMail(html = "<p>$text</p>", subject = subject), plain.copy(listId = "<news>"))
                }
            }
        val readers = listOf(false, true).map { MailDateReader({ TimeZone.UTC }, trackForwards = it) }

        readers.forEach { reader ->
            val lifetimes = mails.map { reader.codeLifetime(it) }

            assertEquals(mails.map { reader.read(it).codeLifetime }, lifetimes)
            assertEquals(setOf(null, 15.minutes, 1.hours), lifetimes.toSet())
        }
    }
}
