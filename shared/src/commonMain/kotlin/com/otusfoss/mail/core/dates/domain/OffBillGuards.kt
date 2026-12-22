package com.otusfoss.mail.core.dates.domain

/**
 * Whether the mail takes its bill back: a sentence or the subject [title] says it was cancelled or
 * that nothing is to be paid, or the mail is a credit note, by its subject or a heading among its
 * folded [lines].
 */
internal fun saysBillOff(
    title: String,
    sentences: List<String>,
    lines: List<String>,
): Boolean =
    sentences.any(::takesTheBillBack) ||
        (BILL_OFF_TITLE.containsMatchIn(title) && !isHypothetical(title)) ||
        CREDIT_NOTE.containsMatchIn(title) ||
        lines.any { CREDIT_HEADING.matches(it.trim()) }

private fun takesTheBillBack(sentence: String): Boolean =
    speaksOfABill(sentence) &&
        !isHypothetical(sentence) &&
        (
            (OWED_STEMS.any { it in sentence } && NOTHING_TO_PAY.containsMatchIn(sentence)) ||
                (
                    CANCELLED_STEMS.any { it in sentence } &&
                        BILL_WAS_CANCELLED.findAll(sentence).any { isAboutTheBill(sentence, it) }
                )
        )

/** "The payment for your invoice was cancelled" leaves the invoice as it was. */
private fun isAboutTheBill(
    sentence: String,
    found: MatchResult,
): Boolean =
    !FOR_THE.containsMatchIn(
        sentence.substring(maxOf(0, found.range.first - LEAD), found.range.first),
    )

private const val LEAD = 20

/** Parts of the words the two patterns below need, which most sentences do not hold. */
private val CANCELLED_STEMS = listOf("cancel", "void", "withdrawn", "storn", "aufgehoben", "annul")
private val OWED_STEMS = listOf("need", "zahlt", "a payer", "a regler", "pagat")

private const val BILL = """(?:invoice|bill|\p{L}{0,20}rechnung|facture|fattura|bolletta)"""

private const val CANCELLED =
    """(?:cancell?ed|voided|void|withdrawn|storniert|aufgehoben|annulee?|annullat[oa]|stornat[oa])"""

/** A number or a few words between a bill and what happened to it. */
private const val NAMED = """(?: [^ .,;:!?]{1,20}){0,4}?"""

private val BILL_WAS_CANCELLED =
    Regex(
        """(?<![\p{L}])(?:""" +
            // "Invoice INV-0042 has been cancelled", "die Rechnung wurde storniert".
            """$BILL$NAMED (?:has been|have been|was|is|is now|wurde|ist|a ete|est|e stata|e)""" +
            """(?: [^ .,;:!?]{1,14}){0,2}? $CANCELLED|""" +
            // "We've cancelled invoice INV-0042", "has voided your invoice".
            """(?:we(?:'ve| have)?|has|have|nous avons|abbiamo)(?: \p{L}{1,14})? """ +
            """(?:cancell?ed|voided|withdrawn|annule|annullato|stornato)(?: (?:your|the|this|la|votre))? $BILL|""" +
            // "Wir haben die Rechnung storniert".
            """(?:haben|hat)(?: [^ .,;:!?]{1,20}){0,4}? $BILL$NAMED (?:storniert|aufgehoben)""" +
            """)(?![\p{L}])""",
    )

private val FOR_THE = Regex("""(?<![\p{L}])(?:for|of|on|against|fur|zu|zur|pour|per|sur)(?: \p{L}{1,8})? $""")

private val NOTHING_TO_PAY =
    Regex(
        """(?<![\p{L}])(?:no longer needs? to be paid|""" +
            """(?:you )?(?:don't|do not) need to pay(?!(?: anything)? (?:until|before|yet|now|today))|""" +
            """(?:muss|braucht) nicht (?:mehr )?(?:be)?zahlt(?: werden)?|""" +
            """(?:muss|braucht) nicht mehr bezahlt werden|""" +
            """n'est plus a (?:payer|regler)|non va piu pagat[ao])(?![\p{L}])""",
    )

private val BILL_OFF_TITLE =
    Regex(
        """(?<![\p{L}])(?:$BILL$NAMED $CANCELLED|(?:cancell?ed|voided) $BILL|""" +
            """(?:annulation|annullamento|stornierung) (?:de |di |der |ihrer )?(?:votre |la |l')?$BILL)""" +
            """(?![\p{L}])""",
    )

private const val CREDIT = """(?:credit note|gutschrift|stornorechnung|note de credit|nota di credito)"""

/** "Avoir" is also the French for "to have", so it counts only as a thing. */
private val CREDIT_NOTE =
    Regex(
        """(?<![\p{L}])(?:$CREDIT|(?:votre|un|facture d') ?avoir|avoir (?:n[o°]\.? ?|#)?[a-z]{0,5}-?\d)(?![\p{L}])""",
    )

/** A line that is nothing but the name of a credit note and its number. */
private val CREDIT_HEADING =
    Regex("""(?:ihre |your |votre )?(?:$CREDIT|avoir)(?: (?:n[or°]\.? ?|#)?[a-z]{0,5}-?\d[\w/-]{0,30})?""")
