package com.otusfoss.mail.core.dates.data

import com.otusfoss.mail.core.codes.domain.CodeMail
import com.otusfoss.mail.core.codes.domain.findSignInCode
import com.otusfoss.mail.core.dates.domain.DateKind
import com.otusfoss.mail.core.dates.domain.DateMail
import com.otusfoss.mail.core.dates.domain.FoundDates
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.dates.domain.findWrittenDates
import com.otusfoss.mail.core.dates.domain.saysMinutes
import com.otusfoss.mail.core.dates.domain.saysPaidOn
import com.otusfoss.mail.core.dates.domain.soonestFirst
import com.otusfoss.mail.core.dates.domain.withdrawals
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.messages.data.hasInvite
import com.otusfoss.mail.core.messages.data.isInvite
import com.otusfoss.mail.core.messages.data.schemaItems
import com.otusfoss.mail.core.messages.domain.displayLine
import com.otusfoss.mail.core.messages.domain.isForward
import com.otusfoss.mail.core.messages.domain.startsAsForward
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/**
 * Reads the dates in a mail from its body, as the device keeps it. [written] finds those the mail
 * puts in words; booking data is read here, and how long a one-time code works. Who sent the mail
 * is for the caller to check. A forward gives nothing unless [trackForwards] is on, as with parcels.
 */
class MailDateReader(
    private val zone: () -> TimeZone = { TimeZone.currentSystemDefault() },
    private val trackForwards: Boolean = false,
    private val written: (DateMail) -> List<MailDate> = ::findWrittenDates,
) {
    /**
     * The dates in [email], soonest first. It never throws: a body that cannot be read gives none, and
     * an error in the booking data, the words or the code loses only what that one gives.
     */
    fun read(email: EmailObject): FoundDates {
        if (!trackForwards && email.subject.orEmpty().isForward) return FoundDates()
        return runCatching { datesIn(email) }.getOrDefault(FoundDates())
    }

    /**
     * The blob of [email]'s calendar file, the first one as the invite card takes it, when it is
     * small enough to ask the server about. A forward gives none unless [trackForwards] is on.
     */
    fun calendarFile(email: EmailObject): String? =
        email
            .takeIf { trackForwards || !it.subject.orEmpty().isForward }
            ?.attachments
            ?.firstOrNull { it.isInvite() }
            ?.takeIf { it.size in 1..MAX_FILE_BYTES }
            ?.blobId

    private fun datesIn(email: EmailObject): FoundDates {
        val zone = zone()
        val arrived = Instant.parse(email.receivedAt).toLocalDateTime(zone).date
        // Reading a forward at all means forwards count, so what it quotes is what it is read for.
        val body = email.writtenBody(forwarding = email.subject.orEmpty().startsAsForward)
        val subject = email.subject.orEmpty()
        // The dates are read by the sentence, a code by the line it stands on.
        val texts = body.paragraphs()
        val booked =
            attempt { body.markup?.let { bookingDates(schemaItems(it), texts, arrived, zone, subject) } }
        // The invite card and a reservation, also a cancelled or pending one, speak better than a phrase does.
        val eventsSpokenFor = email.hasInvite || booked?.reserved == true
        val found = booked?.found ?: FoundDates()
        // The subject is quoted to the user like the body, so no direction mark may stay to reorder it.
        val phrased =
            attempt { written(DateMail(subject.displayLine(), texts, arrived, email.fromList, joined = true)) }
                .orEmpty()
                .filter { !eventsSpokenFor || it.kind != DateKind.Event }
        // Asked here, where the subject of a reply still has its words and the day of arrival is known.
        val asksNothing =
            attempt { saysMinutes(subject, texts) || saysPaidOn(texts, arrived) } == true
        val code = attempt { findSignInCode(CodeMail(subject, body.texts, email.fromList)) }
        return found.copy(
            dates = (found.dates + phrased.filterNot { asksNothing && it.kind == DateKind.Due }).soonestFirst(),
            codeLifetime = code?.lifetime,
            withdrawals = attempt { withdrawals(subject, texts, arrived) }.orEmpty(),
        )
    }

    private fun <T> attempt(read: () -> T): T? = runCatching(read).getOrNull()

    private companion object {
        /** A ticket's file holds a few kilobytes; one far larger is not worth the server's work. */
        const val MAX_FILE_BYTES = 128_000L
    }
}
