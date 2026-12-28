package com.otusfoss.mail.core.dates.domain

import kotlinx.datetime.LocalDate

/**
 * Whether a line such as "Paid on: 10 January" or "Paid with TWINT on 11.01." gives a day that is not
 * ahead of [arrived]. The day alone gives way to any amount called due, since it may be last month's.
 * Named with the way it was paid, it is this mail's unless more is owed further down. The finder is
 * not told the day of arrival, so the reader of a mail asks this.
 */
internal fun saysPaidOn(mail: DateMail): Boolean {
    if (mail.foldedTexts.none(PAID_LABEL_STEMS::containsMatchIn)) return false
    // Every part is read for money: a request may stand only in the part that names no payment.
    val lines = mail.bodies.flatten().ofThisBill()
    val money = Money(lines)
    val billed = lines.billedOn(mail.arrived)
    var end = -1
    // The page is searched for money only once a line gives a day something was paid.
    return lines.any { line ->
        end += line.folded.length + 1
        val counts = line.paidDay(mail.arrived)?.let { paid -> billed == null || paid >= billed } == true
        counts && !money.owedAfter(end) && (PAID_WITH.containsMatchIn(line.folded) || !money.owesAnAmount)
    } && !money.asksToPay
}

/** The day a "Paid on" or "Paid with" line gives, when it is not ahead of [arrived]. */
private fun DateLine.paidDay(arrived: LocalDate): LocalDate? {
    val label =
        (PAID_LABEL.find(folded) ?: PAID_WITH.find(folded))?.takeUnless { EARLIER_PAYMENT.containsMatchIn(folded) }
    // "Paid on 3 January?" states no payment.
    val date =
        label
            ?.let { found -> dates.firstOrNull { it.range.first > found.range.last } }
            ?.takeUnless { wholeSentence(it.range).endsWith('?') }
            ?: return null
    val days = date.readings.map { it.near(arrived) }
    return days.firstOrNull()?.takeIf { days.all { day -> day != null && day <= arrived } }
}

/** The day the bill itself is dated, when a line labels it. */
private fun List<DateLine>.billedOn(arrived: LocalDate): LocalDate? =
    firstOrNull { BILL_DATE.containsMatchIn(it.folded) }
        ?.dates
        ?.firstOrNull()
        ?.readings
        ?.firstNotNullOfOrNull { it.near(arrived) }

private val BILL_DATE =
    Regex(
        """^(?:invoice date|bill date|date of (?:this )?invoice|statement date|rechnungsdatum|""" +
            """date (?:de (?:la )?facture|d'emission|de facturation)|data (?:della )?fattura|data di emissione)""",
    )

private val PAID_LABEL_STEMS = Regex("""paid|bezahlt|paye|regle|pagat""")
private val PAID_LABEL =
    Regex("""^(?:paid on|date paid|paid date|bezahlt am|payee? le|reglee? le|pagat[oa] il)""")
private val PAID_WITH =
    Regex("""^(?:paid|bezahlt|payee?|reglee?|pagat[oa]) (?:with|by|via|using|mit|per|par|con|tramite) """)
private val EARLIER_PAYMENT =
    Regex("""(?<![\p{L}])(?:last|previous|earlier|letzte\p{L}?|vorige\p{L}?|derniere?|precedente?|scors[oa])""")
