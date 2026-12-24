package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex

/*
 * "You're all up to date", "lei è in regola": the bill before is paid, when the mail speaks of money or
 * says no more than that. "The minutes are attached, so now you are up to date" is of no bill.
 */

/** Whether the folded [sentence] says so, in a mail that [namesMoney] or not. */
internal fun saysTheReaderIsUpToDate(
    sentence: String,
    namesMoney: Boolean,
): Boolean = sentence.statesAny(if (namesMoney) UP_TO_DATE else ONLY_UP_TO_DATE)

private const val IS_UP_TO_DATE =
    """(?:(?:lei è|sei|siete) (?:ora |quindi |così )?in regola|(?:you're|you are) (?:now |all ){0,2}up to date|""" +
        """(?:vous êtes|tu es) (?:donc |désormais |maintenant )?à jour)(?![\p{L}])"""

/** "With your vaccinations" and "avec le projet" are of no bill. */
private const val WITH_PAYING =
    """(?: (?:with (?:me|us|everything|(?:(?:your|the|all) )?(?:payments?|rent|fees|instal?lments))|""" +
        """(?:de|dans|avec) (?:(?:vos|tes|les) )?(?:paiements|loyers|cotisations|moi|nous)|""" +
        """con (?:me|noi|tutto|(?:[ei] |il |l'|le )?(?:pagament[io]|affitto|rate|quote))))"""

private const val UNTIL =
    """(?: (?:for|until|till|up to|to|fino|per|jusqu'(?:au?|en|à)|pour) ?[^.,;!?]{1,30})"""

private val UP_TO_DATE = foldedRegex("""(?<![\p{L}])$IS_UP_TO_DATE""")

private val ONLY_UP_TO_DATE =
    foldedRegex("""^(?:\p{L}{1,8},? ){0,2}$IS_UP_TO_DATE$WITH_PAYING?$UNTIL?[.! ]*$""")
