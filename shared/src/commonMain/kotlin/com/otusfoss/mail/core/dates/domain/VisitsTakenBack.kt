package com.otusfoss.mail.core.dates.domain

import kotlinx.datetime.LocalDate

// The visits that a later mail of a conversation takes back, gathered from every way of saying so.

/** Whether [text] holds a word of any of the ways in which a visit goes. */
internal fun maySpeakOfAVisit(text: String): Boolean =
    mayCallOff(text) || mayTakeAServiceOff(text) || mayFailADay(text) || mayGiveUp(text) ||
        mayGiveAnotherDay(text) || mayTellOfTrouble(text) || mayLeaveOpen(text)

/**
 * The visits and bookings that do not happen as they stood: cancelled, moved or "fällt aus". Unlike
 * [saysCancelled] a move counts, since the old day is wrong either way. One part of several says
 * nothing, and one leg of a trip only when its day is named. [written] are the body's sentences.
 */
internal fun visitsOff(
    title: String,
    written: List<Said>,
    arrived: LocalDate,
    endsAPlan: Boolean,
): List<Withdrawal> {
    val subject = datedSentences(title)
    val apart = cancelsAPart(written + subject)
    val body = if (apart) written.ofTheWhole() else written
    val heading = if (apart) emptyList() else subject
    val onTheWay = tellsTheWayThere(body.map { it.words })
    val all =
        (body.withTheDayPointedAt(arrived) + heading).filterNot {
            isNoNewsOfAVisit(it.words) || isOffForAnother(it.words) || (onTheWay && isOfTheWayThere(it.words))
        }
    // Each sentence is judged once. Only asking for another day looks at what stands before it.
    val once = all.distinctBy { it.wordsAndDays }
    val booked = once.any { namesAVisit(it.words) }
    // "Subscription cancelled" and "we received your cancellation" may be news of a plan, which is no visit.
    val ofAVisit = booked || !endsAPlan
    val calling =
        once.filter { callsAVisitOff(it.words, booked) || (ofAVisit && saysItIsGivenUp(it.words)) } +
            heading.filter { ofAVisit && isOffInTheSubject(it.words) }
    val said = calledOffForTheReader(calling, all)
    val taken = Taken.of(said, arrived)
    val moved = movesIt(said, all)
    val named =
        daysGivenUp(once, arrived).map { Withdrawal(DateKind.Event, it, moved = true) } +
            (taken.days + closedDays(once, arrived)).distinct().map { Withdrawal(DateKind.Event, it, moved) } +
            taken.months.map { Withdrawal(DateKind.Event, moved = moved, month = it) } +
            daysReplaced(once, arrived)
    // Asking for another day or telling of trouble speaks of the visit, unless a sentence says that it stands.
    val any =
        named.isEmpty() &&
            (taken.all || (said.size == calling.size && (asksForAnotherDay(all, body) || isInTrouble(once))))
    return named + listOfNotNull(Withdrawal(DateKind.Event, moved = moved).takeIf { any })
}

private fun isOffInTheSubject(words: String): Boolean =
    !isOffForAnother(words) && !isOfAnOrderOrBill(words) && (saysInASubject(words) || movesAVisit(words))

/** "Order cancelled" and "Invoice cancelled" take no visit with them. */
private fun isOfAnOrderOrBill(words: String): Boolean =
    (ORDER_WORDS.containsMatchIn(words) || OWED_MONEY.containsMatchIn(words)) &&
        !namesABooking(ORDER_WORDS.replace(words, " "))

private fun callsAVisitOff(
    sentence: String,
    booked: Boolean,
): Boolean {
    val words = asDone(sentence)
    val known = saysCalledOff(words) && (namesAVisit(words) || (booked && saysItsStateIsOff(words)))
    return known || mayBeOff(sentence) || leavesTheVisitOpen(sentence)
}

private fun isInTrouble(mail: List<Said>): Boolean =
    tellsOfTrouble(mail.map { it.words }) &&
        !saysTheReadersStands(mail) &&
        mail.none { saysTheRestStands(it.words) }

/** A sender who is ill names no visit, so only an order's mail is about something else. */
private fun asksForAnotherDay(
    all: List<Said>,
    body: List<Said>,
): Boolean = saysNeedsNewDay(body.map { it.words }) && all.none { ORDER_WORDS.containsMatchIn(it.words) }

/**
 * An order of goods is no visit. A sender who cannot host the reader, has to cancel without saying
 * what, or took it out of the diary names one without the word.
 */
private fun namesAVisit(sentence: String): Boolean =
    namesWhatIsBooked(ORDER_WORDS.replace(sentence, " ")) ||
        MEANS_A_VISIT.containsMatchIn(sentence) ||
        VISIT_WORDS.containsMatchIn(sentence) ||
        namesOurs(sentence) ||
        // "The clinic on 11 March will not take place": what has a day and does not happen is one.
        (saysDoesNotHappen(sentence) && writtenDates(sentence, sentence).isNotEmpty())

/** "We have to cancel your appointment" reads as what anyone may do, and here it is done. */
private fun asDone(sentence: String): String = sentence.replace(WE_MUST_CANCEL, "we have cancelled your")

private val MEANS_A_VISIT =
    Regex(
        """(?<![\p{L}])(?:(?:host|seat|accommodate) you(?![\p{L}])|(?:have|had) to cancel[.!]?$|""" +
            """absagen[.!]?$|(?:out of|from) (?:the|our) diary(?![\p{L}]))""",
    )
private val WE_MUST_CANCEL = Regex("""(?<![\p{L}])we (?:have|had) to cancel your(?![\p{L}])""")
