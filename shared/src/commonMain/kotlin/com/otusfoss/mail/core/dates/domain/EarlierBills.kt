package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex
import com.otusfoss.mail.core.text.wholeWords

/*
 * How a mail names the bill or the payment of another month.
 */

private val BEFORE_THIS =
    listOf("last", "previous", "earlier", "letzte[mnrs]?", "vorige[mnrs]?", "vorherige[mnrs]?", "dernier") +
        listOf("dernière", "précédente?", "ultim[oa]", "scors[oa]", "precedente")

private val MONTHS =
    listOf("january", "february", "march", "april", "june", "july", "august", "september", "october", "november") +
        listOf("december", "januar", "februar", "märz", "mai", "juni", "juli", "oktober", "dezember", "janvier") +
        listOf("février", "mars", "avril", "juin", "juillet", "août", "septembre", "octobre", "novembre", "décembre") +
        listOf("gennaio", "febbraio", "marzo", "aprile", "maggio", "giugno", "luglio", "agosto", "settembre") +
        listOf("ottobre", "dicembre")

internal val EARLIER = wholeWords(BEFORE_THIS + MONTHS)

internal val EARLIER_BILL = wholeWords(BEFORE_THIS)

/** "Your December invoice", "Quittung Dezember": another bill than this one. */
internal val MONTHS_BILL =
    wholeWords(MONTHS).pattern.let { month ->
        val receipt = """(?:receipt|quittung|recu|ricevuta)"""
        val from = """(?:for|of|from|vom|für|de|d'|di|del mese di) ?"""
        // "May" is also a verb: "we may invoice you", "your receipt may take a day".
        val may = """(?<![\p{L}])(?<!(?:we|you|it|they) )may(?![\p{L}])"""
        foldedRegex(
            """$month (?:$BILL_NOUN|$receipt)|$BILL_NOUN $from$month|$receipt (?:$from)?$month|""" +
                """$may (?:$BILL_NOUN|$receipt)|(?:$BILL_NOUN|$receipt) (?:for|of|from) $may""",
        )
    }
