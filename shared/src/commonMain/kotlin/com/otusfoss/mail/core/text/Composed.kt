package com.otusfoss.mail.core.text

/**
 * This text with each Latin letter and the accent typed after it as the one letter, as "a" and U+0308
 * are "ä", so a word or a host name reads however a sender's device wrote it. The letters are the ones
 * European languages use.
 */
internal fun String.composed(): String =
    if (none { it in COMBINING }) {
        this
    } else {
        ACCENTED_PAIR.replace(this) { match ->
            val (letter, mark) = match.destructured
            val (plain, accented) = ACCENTS.getValue(mark.single())
            val at = plain.indexOf(letter.single())
            if (at < 0) match.value else accented[at].toString()
        }
    }

/** By combining mark, the letters it goes on and what each then is. */
private val ACCENTS =
    mapOf(
        '\u0300' to ("aeiouAEIOU" to "àèìòùÀÈÌÒÙ"),
        '\u0301' to ("aeiouyclnrszAEIOUYCLNRSZ" to "áéíóúýćĺńŕśźÁÉÍÓÚÝĆĹŃŔŚŹ"),
        '\u0302' to ("aeiouAEIOU" to "âêîôûÂÊÎÔÛ"),
        '\u0303' to ("anoANO" to "ãñõÃÑÕ"),
        '\u0307' to ("zZ" to "żŻ"),
        '\u0308' to ("aeiouyAEIOUY" to "äëïöüÿÄËÏÖÜŸ"),
        '\u030A' to ("auAU" to "åůÅŮ"),
        '\u030B' to ("ouOU" to "őűŐŰ"),
        '\u030C' to ("cdelnrstzCDELNRSTZ" to "čďěľňřšťžČĎĚĽŇŘŠŤŽ"),
        '\u0327' to ("cstCST" to "çşţÇŞŢ"),
        '\u0328' to ("aeAE" to "ąęĄĘ"),
    )

private val ACCENTED_PAIR = Regex("([A-Za-z])([${ACCENTS.keys.joinToString("")}])")
private val COMBINING = '\u0300'..'\u036F'
