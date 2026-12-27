package com.otusfoss.mail.core.dates.data

import com.otusfoss.mail.core.codes.domain.CodeMail
import com.otusfoss.mail.core.codes.domain.findSignInCode
import com.otusfoss.mail.core.dates.domain.DateJudge
import com.otusfoss.mail.core.dates.domain.DateKind
import com.otusfoss.mail.core.dates.domain.DateMail
import com.otusfoss.mail.core.dates.domain.FoundDates
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.dates.domain.Passage
import com.otusfoss.mail.core.dates.domain.UNJUDGED
import com.otusfoss.mail.core.dates.domain.datesIn
import com.otusfoss.mail.core.dates.domain.findWrittenDates
import com.otusfoss.mail.core.dates.domain.passages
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
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Instant

/**
 * Reads the dates in a mail from its body, as the device keeps it. [written] finds those the mail
 * puts in words; booking data is read here, and how long a one-time code works. Who sent the mail
 * is for the caller to check. A forward gives nothing unless [trackForwards] is on, as with parcels.
 */
class MailDateReader(
    private val zone: () -> TimeZone = { TimeZone.currentSystemDefault() },
    private val trackForwards: Boolean = false,
    private val clock: Clock = Clock.System,
    private val written: (DateMail) -> List<MailDate> = ::findWrittenDates,
) {
    /** The dates the finder alone reads in [email]. */
    fun read(email: EmailObject): FoundDates = read(email, judge = null).found

    /**
     * The dates in [email], soonest first. The days of a mail the finder reads none in go to [judge].
     * It never throws: a body that cannot be read gives none, and an error in the booking data, the
     * words, the code or the judge loses only what that one gives.
     */
    internal fun read(
        email: EmailObject,
        judge: DateJudge?,
    ): MailReading {
        if (skips(email)) return MailReading(FoundDates())
        return runCatching { datesIn(email, judge) }.getOrDefault(MailReading(FoundDates()))
    }

    /**
     * How long a one-time code in [email] works, without looking for dates, for a sender who gives
     * none. Reading the dates of a long crafted text takes seconds.
     */
    internal fun codeLifetime(email: EmailObject): Duration? =
        if (skips(email)) {
            null
        } else {
            attempt { signInCode(email, email.writtenBody(forwarding = email.quotesItsOwn))?.lifetime }
        }

    private fun skips(email: EmailObject): Boolean = !trackForwards && email.subject.orEmpty().isForward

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

    private fun datesIn(
        email: EmailObject,
        judge: DateJudge?,
    ): MailReading {
        val zone = zone()
        val arrived = Instant.parse(email.receivedAt).toLocalDateTime(zone).date
        val body = email.writtenBody(forwarding = email.quotesItsOwn)
        val subject = email.subject.orEmpty()
        // The dates are read by the sentence, a code by the line it stands on.
        // The subject is quoted to the user like the body, so no direction mark may stay to reorder it.
        val mail = DateMail(subject.displayLine(), body.paragraphs(), arrived, email.fromList, joined = true)
        val booked = attempt { body.markup?.let { bookingDates(schemaItems(it, body.cut), mail, zone) } }
        // The invite card and a reservation, also a cancelled or pending one, speak better than a phrase does.
        val eventsSpokenFor = email.hasInvite || booked?.reserved == true
        val found = booked?.found ?: FoundDates()
        val phrased =
            attempt { written(mail) }
                .orEmpty()
                .filter { !eventsSpokenFor || it.kind != DateKind.Event }
        // Asked here, where the subject of a reply still has its words and the day of arrival is known.
        val asksNothing =
            attempt { saysMinutes(mail) || saysPaidOn(mail) } == true
        val code = attempt { signInCode(email, body) }
        val read =
            found.copy(
                dates = (found.dates + phrased.filterNot { asksNothing && it.kind == DateKind.Due }).soonestFirst(),
                codeLifetime = code?.lifetime,
                withdrawals = attempt { withdrawals(mail) }.orEmpty(),
            )
        val settled = eventsSpokenFor || code != null || read.dates.isNotEmpty() || read.calledOff.isNotEmpty()
        // A newsletter is full of days that are nobody's in particular.
        return if (settled || mail.fromList) MailReading(read) else read.judged(mail, judge, zone)
    }

    /** Reading a forward at all means forwards count, so what it quotes is what it is read for. */
    private val EmailObject.quotesItsOwn: Boolean get() = subject.orEmpty().startsAsForward

    private fun signInCode(
        email: EmailObject,
        body: WrittenBody,
    ) = findSignInCode(CodeMail(email.subject.orEmpty(), body.texts, email.fromList))

    /** What the finder read in [mail], which is no date, with what [judge] makes of the mail's days. */
    private fun FoundDates.judged(
        mail: DateMail,
        judge: DateJudge?,
        zone: TimeZone,
    ): MailReading {
        val open = attempt { passages(mail).ahead(zone) }
        return when {
            open.isNullOrEmpty() -> MailReading(this)
            judge == null -> MailReading(this, UNJUDGED)
            else -> MailReading(copy(dates = attempt { judge.datesIn(mail, open) }.orEmpty()), judge.version)
        }
    }

    /** The passages that name a day to come. The days of older mail are over, and judging them costs time. */
    private fun List<Passage>.ahead(zone: TimeZone): List<Passage> {
        val today = clock.now().toLocalDateTime(zone).date
        return filter { passage -> passage.days.any { it.day >= today } }
    }

    private fun <T> attempt(read: () -> T): T? = runCatching(read).getOrNull()

    private companion object {
        /** A ticket's file holds a few kilobytes; one far larger is not worth the server's work. */
        const val MAX_FILE_BYTES = 128_000L
    }
}

/** What was [found] in a mail, and by which [judge], as [com.otusfoss.mail.core.dates.domain.DateRecord] keeps it. */
internal class MailReading(
    val found: FoundDates,
    val judge: Int? = null,
)
