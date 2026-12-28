package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex
import kotlinx.datetime.LocalDate
import kotlinx.datetime.number

/*
 * Which visit a call-off speaks of. The mail that states a visit and a later mail that takes it back
 * both ask here: a visit stays when every call-off names another day.
 */

/** What the call-offs of a mail speak of: the [days] they name, or a visit they give no day. */
internal class Taken(
    val days: List<LocalDate>,
    /** One of them names no day, so it is about whatever the mail is about. */
    val undated: Boolean,
    /** The months named with no day, as in "the July day was called off". */
    val months: List<Int> = emptyList(),
    /** As [undated], and not about one leg of a trip, which leaves the other standing. */
    val all: Boolean = undated,
) {
    /** Whether a visit that the calling-off mail names itself, on one of [visit], is off. */
    fun takes(visit: Set<LocalDate>): Boolean = undated || visit.any { it in days || it.month.number in months }

    companion object {
        val ALL = Taken(emptyList(), undated = true)

        fun of(
            said: List<Said>,
            arrived: LocalDate,
        ): Taken {
            val each = said.map { it.takenDays(arrived) }
            return Taken(
                each.flatMap { it.days }.distinct(),
                undated = each.any { it.undated },
                months = each.flatMap { it.months }.distinct(),
                all = each.any { it.all },
            )
        }
    }
}

/**
 * The day taken back stands in the clause that calls it off, where one does. A day that the sentence
 * says stays, moves to, or was cancelled on is not it. A day in doubt, such as 05/03 in an English
 * mail, counts as none when the sentence names no other, and a day gone by is another day.
 */
private fun Said.takenDays(arrived: LocalDate): Taken {
    val calling = days.filter { CALLS_OFF.containsMatchIn(it.clause) }.ifEmpty { days }
    val putOff = putsItOff(words)
    val (stays, others) = calling.partition { STAYS.containsMatchIn(it.clause) || (putOff && senderComes(it.clause)) }
    val off = others.filterNot { NEW_DAY.containsMatchIn(it.lead) || SAID_ON.containsMatchIn(it.lead) }
    val read = off.map { daysNamed(it.date, arrived) }
    val named = read.filterNotNull().flatten()
    val undated = named.isEmpty() && stays.isEmpty() && read.none { it == null }
    val months = if (undated) monthsCalledOff(words) else emptyList()
    val any = undated && months.isEmpty()
    return Taken(named, any, months, all = any && !ONE_WAY.containsMatchIn(words))
}

/** A month named as a time: "in June", "the May session", and not "we may have to". */
private fun monthsCalledOff(words: String): List<Int> =
    AS_A_TIME
        .findAll(words)
        .map { it.groupValues[1] }
        .filter { it.length > SEA || it == "mai" || it == "may" }
        .mapNotNull { MONTH_NUMBERS[it] }
        .toList()

/** "Al mar" is by the sea, so a month of three letters counts only as May. */
private const val SEA = 3

private val AS_A_TIME =
    foldedRegex(
        """(?<![\p{L}])(?:(?:in|im|en|the|den|der|die|das|of|de|di|a|für|zum|mois de|mese di) |d')(\p{L}{3,12})""",
    )

private val CALLS_OFF =
    foldedRegex(
        """cancel|called off|absag|abgesagt|storn|annul|disdett|verschieb|verschob|verlegt|reschedul|""" +
            """postpon|reporte|deplac|rinvi|spost|gestrichen|streich|supprim|soppress|sospes|entfäll|entfall|""" +
            """released|salta|(?<![\p{L}])(?:not|cannot|nicht|pas|plus|non|off|aus|closed|geschlossen|""" +
            """fermée?s?|chius[oiae])(?![\p{L}])|n't""",
    )

/** The words between a day and a new one or the one it was said on, at the end of what leads to it. */
internal val NEW_DAY =
    Regex(
        """(?<![\p{L}])(?:to|a|à|auf|au|al|all'|instead|stattdessen|new date|new time|neuer termin|neu|""" +
            """nouvelle date|nuova data|put you (?:down )?for|je vous ai mis|je t'ai mis|""" +
            """(?:vi|ti) ho messo)(?: the| den| dem| le| il)?(?: [\p{L}]{1,12},?)? ?:? ?$""",
    )
private val SAID_ON =
    Regex(
        """(?<![\p{L}])(?:cancell?ed|received|storniert|abgesagt|annulee?|annullat[oa]|""" +
            """erhalten|recue?|ricevut[oa])(?: on| am| le| il| as of)(?: the)? $""",
    )
private val STAYS =
    foldedRegex(
        // "Your stay" is a noun, so "stay" counts only as a verb.
        """(?<![\p{L}])(?:stays|(?:will|'ll|shall|does|do|still|they|lessons|classes|sessions) stay|""" +
            """stay (?:as|the same|unchanged|booked|confirmed)|""" +
            """remains?|unchanged|still on|goes ahead|(?:i|we)(?:'ll| will) still|""" +
            """bleibt|findet statt|besteht|trotzdem|reste|maintenue?|quand même|resta|rimane|si fa|lo stesso)""" +
            """(?![\p{L}])""",
    )
