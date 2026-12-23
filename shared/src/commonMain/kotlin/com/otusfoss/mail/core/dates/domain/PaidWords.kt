package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex
import com.otusfoss.mail.core.text.wholeWords

/*
 * How a mail says that a bill is paid, by what each form speaks of: this bill, its state, or a
 * payment. Whether a sentence states it is for Statement.kt.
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
        foldedRegex("""$month (?:$BILL_NOUN|$receipt)|$BILL_NOUN $from$month|$receipt (?:$from)?$month""")
    }

/** A number or a name between a bill and what happened to it: "INV-0042", "n. 42", "2027-0042". */
private const val A_NAME = """(?: [^ ,;:!?]{1,24}){0,3}?"""

/** Words for a payment of this bill, whoever says it: the bill, the reader or the sender. */
internal val A_BILL_PAID =
    Regex(
        """(?<![\p{L}])(?:""" +
            """$BILL_NOUN$A_NAME (?:has(?: already| now)? been|have been|was|is now)""" +
            """(?: \p{L}{1,12})? (?:paid|settled)|""" +
            """$BILL_NOUN$A_NAME (?:wurde|ist)(?: [^ ,;:!?]{1,20}){0,3}? (?:bezahlt|beglichen)|""" +
            """$BILL_NOUN$A_NAME (?:a(?: bien)? ete|est(?: bien)?)""" +
            """(?: \p{L}{1,14})? (?:payee|reglee|acquittee|soldee)|""" +
            """$BILL_NOUN$A_NAME (?:e(?: stata)?|e gia stata|risulta)(?: \p{L}{1,12})? (?:pagata|saldata)|""" +
            """(?:damit|somit) ist (?:die|ihre|deine) $BILL_NOUN$A_NAME (?:bezahlt|beglichen)|""" +
            """(?:money|payment) for (?:your |the |this )?$BILL_NOUN$A_NAME""" +
            """ (?:has )?(?:arrived|(?:been|was) received)|""" +
            """you(?: have|'ve)? (?:paid|settled) (?:your |the |this |our )?$BILL_NOUN|""" +
            """(?:sie haben|du hast) (?:die|ihre|unsere|deine) $BILL_NOUN$A_NAME (?:bezahlt|beglichen)|""" +
            """(?:vous avez|tu as) (?:regle|paye) (?:la|votre|ta|notre) facture|""" +
            """(?:hai|ha|avete) (?:pagato|saldato) (?:la |la tua |la sua )?(?:fattura|bolletta)""" +
            """)(?![\p{L}])""",
    )

private const val PAID_FR = "(?:payée|réglée|acquittée|soldée)"

/** "This invoice", "your bill": no other can be meant. */
internal val THIS_BILL_PAID =
    wholeWords(
        listOf("(?:this|your) (?:invoice|bill)(?: of [^ ]{1,12})? (?:has(?: already| now)? been|is|was) paid") +
            listOf("(?:this|your) (?:invoice|bill) (?:has(?: now)? been|is|was) \\p{L}{1,12} paid") +
            listOf("(?:this|your) (?:invoice|bill) (?:has(?: now)? been|is|was)(?: \\p{L}{1,12})? settled") +
            listOf("invoice paid(?! on| after| late| by| within)") +
            listOf("you(?:'re| are) all (?:settled|paid up)(?: up)? (?:for|on) (?:this|your) (?:bill|invoice)") +
            listOf(
                "nothing (?:for you )?to pay(?!(?: [^ .]{1,12}){0,2} (?:until|before|yet|now|today))" +
                    "(?!(?: [^ .]{1,12}){0,3}? \\d)",
            ) +
            listOf("(?:haben sie|sie haben) bereits(?: (?:per|mit) \\p{L}{1,12})? bezahlt") +
            listOf("(?:ihre|diese) rechnung (?:wurde|ist)(?: \\p{L}{1,12}){0,2} (?:bezahlt|beglichen)") +
            listOf("(?:cette|votre) facture (?:a(?: bien)? été|est)(?: \\p{L}{1,12})? $PAID_FR") +
            // "La facture de mars est donc réglée", named by its month.
            listOf("la facture (?:de |d')\\p{L}{3,12} (?:a(?: bien)? été|est)(?: \\p{L}{1,12})? $PAID_FR") +
            listOf("facture (?:payée|acquittée|soldée)", "fattura (?:pagata|saldata)") +
            listOf("betrag dankend erhalten", "la (?:bolletta|fattura) è(?: stata)? (?:già )?(?:pagata|saldata)") +
            listOf(
                "(?:questa|la tua|la sua|la vostra) fattura (?:(?:è(?: stata)?|risulta) )?(?:già )?(?:pagata|saldata)",
            ),
    )

private const val PAYMENT_WORD = """(?:payment|zahlung|zahlungsstatus|paiement|pagamento)"""

private const val DONE_STATE =
    """(?:paid|completed|complete|successful|processed|confirmed|received|bezahlt|erfolgt|abgeschlossen|""" +
        """erfolgreich|effectue|accepte|regle|paye|completato|effettuato|pagato)"""

/** A label for a state with such a value, or a line that says nothing but "paid". */
internal val STATE_OF_PAYMENT =
    Regex(
        """(?<![\p{L}])(?:status|stato|statut|zahlungsstatus)(?: (?:del |du )?(?:payment|pagamento|paiement))?""" +
            """ ?:? ?(?:paid|bezahlt|payee?|pagat[oa])(?![\p{L}])""" +
            """|^(?:$PAYMENT_WORD(?: status)?|statut du paiement|stato del pagamento) ?: ?$DONE_STATE(?![\p{L}])""" +
            """|^(?:paid|bezahlt|payee?|pagat[oa])(?: in full)?[.!]?$""" +
            """|^(?:paid|bezahlt|payee?|reglee?|pagat[oa]) (?:with|by|via|using|mit|per|par|con|tramite) """ +
            """(?![^.]{0,60}\d[./-]\d)""",
    )

/** That nothing has to be paid. The "no" is the news itself, so no negation is looked for. */
internal val NO_PAYMENT =
    foldedRegex(
        """(?<![\p{L}])(?:no (?:further )?payment (?:is )?(?:needed|required|necessary|due)""" +
            """|keine (?:weitere )?zahlung (?:ist )?(?:erforderlich|nötig|notwendig)""" +
            """|aucun paiement(?: n'est)? (?:requis|necessaire)""" +
            """|nessun pagamento (?:e )?(?:richiesto|necessario|dovuto))(?![\p{L}])(?!(?: [^ .]{1,12}){0,2} """ +
            """(?:until|before|yet|bis|avant|fino))""",
    )

/**
 * A sum that did move. Only forms of the past count: "is taken from your account each month" says how
 * a bill is paid, not that it was.
 */
internal val PAYMENT_MADE =
    Regex(
        """(?<![\p{L}])(?:went through|has gone through|""" +
            """(?:was|has been|have been)(?: \p{L}{1,12})? """ +
            """(?:processed|successful|completed|received|accepted|taken|debited|charged)|""" +
            """we(?: have|'ve)? (?:took|taken|charged|debited|received|collected)|""" +
            """(?:wurde|wurden|haben wir|wir haben)(?![\p{L}])[^!?]{0,60}?(?<![\p{L}])""" +
            """(?:belastet|abgebucht|eingezogen|erhalten)|""" +
            """a(?: bien)? ete(?: \p{L}{1,14})? (?:effectue|prelevee?|debitee?|recue?|accepte)|""" +
            """nous avons(?: bien)? (?:preleve|debite|recu)|""" +
            """e andato a buon fine|e stat[oa](?: \p{L}{1,12})? (?:addebitat|effettuat|ricevut|prelevat)[oa]|""" +
            """abbiamo(?: \p{L}{1,12})? (?:addebitato|ricevuto|prelevato)""" +
            """)(?![\p{L}])""",
    )

/** Money for something else, or money that went back: the same sum pays no bill then. */
internal val OTHER_OR_BACK =
    wholeWords(
        listOf("other", "another", "refund\\p{L}{0,3}", "returned", "deposit", "andere[mnrs]?", "zurück\\p{L}{0,12}") +
            listOf("\\p{L}{0,6}erstattet", "anzahlung", "autre", "ancienne?", "rembours\\p{L}{0,3}", "acompte") +
            listOf("altr[oa]", "rimbors\\p{L}{0,4}", "acconto"),
    )

/** The reader's payment, set up to go out: "your payment is scheduled". */
internal val PAYMENT_SCHEDULED =
    foldedRegex(
        """(?<![\p{L}])(?:your (?:bank )?(?:payment|transfer)(?: of [^ ]{1,14})? (?:is|has been)(?: now)? """ +
            """(?:scheduled|set up)(?! to be)|""" +
            """(?:deine|ihre) (?:zahlung|überweisung)(?: \p{L}{1,12})? (?:ist|wurde)(?: \p{L}{1,12})? """ +
            """(?:vorgemerkt|eingeplant|terminiert)|""" +
            """votre (?:paiement|virement) (?:est|a ete) programme|""" +
            """(?:il )?(?:tuo|suo) (?:pagamento|bonifico) (?:e|e stato) programmato)(?![\p{L}])""",
    )

/** A payment that names this very bill. */
internal val PAYMENT_FOR_THIS_BILL =
    wholeWords(
        listOf("received (?:your |the )?payment(?: of [^ ]{1,14})? for (?:this |your )(?:invoice|bill)") +
            listOf("zahlung für (?:diese|ihre) rechnung(?: ist)? (?:erhalten|eingegangen)") +
            listOf("reçu votre paiement pour (?:cette|votre) facture") +
            listOf("ricevuto il (?:tuo |suo )?pagamento (?:di questa|della tua|della sua) fattura"),
    )

/** News of a payment for this bill, which an earlier payment can be told in too. */
internal val THIS_PAYMENT_ARRIVED =
    wholeWords(
        listOf("received (?:your |the )?payment(?: of [^ ]{1,14})? for (?:this |your |the )?(?:invoice|bill)") +
            listOf(
                "zahlung (?:für|zur|zu) (?:die |der |ihre )?rechnung(?: [^ ]{1,20})? (?:ist )?" +
                    "(?:bei uns )?(?:erhalten|eingegangen)",
            ) +
            listOf("reçu votre paiement (?:pour|de) (?:la |votre )?facture") +
            listOf("ricevuto il (?:tuo |suo )?pagamento (?:della|per la) fattura") +
            listOf("ihre zahlung ist (?:bei uns )?eingegangen", "abbiamo ricevuto il (?:tuo |suo )?pagamento") +
            listOf("votre paiement a (?:bien )?été reçu"),
    )

internal val AMOUNT_ARRIVED =
    foldedRegex(
        """(?<![\p{L}])(?:received your payment of|ihre zahlung (?:von|über)|""" +
            """recu votre (?:paiement|reglement) de|ricevuto il (?:tuo |suo )?pagamento di)""" +
            """ (?:(?:[$€£]|chf|eur|usd|gbp|fr\.) ?)?\d""",
    )

private const val SUM = """(?:(?:[$€£]|chf|eur|usd|gbp|fr\.) ?\d[\d.,']{0,14}|\d[\d.,']{0,14} ?(?:[$€£]|chf|eur))"""

/** A payment or a sum of money with a verb for done. */
internal val DONE_PAYMENT =
    foldedRegex(
        """(?<![\p{L}])(?:""" +
            """(?:payment|direct debit)(?: of $SUM)?(?: (?:to|for) [^ ]{1,20}){0,2}""" +
            """(?: has| have)?(?: been| was| is)?""" +
            """(?: now| successfully)? """ +
            """(?:processed|successful|completed|gone through|went through|accepted|taken)|""" +
            """(?:charged|debited|taken) (?:$SUM )?(?:to|from|on) your (?:[^ ]{1,14} )?""" +
            """(?:card|account|visa|mastercard|paypal)|""" +
            """(?:card|account) (?:has been|was) (?:charged|debited)|""" +
            """you(?: have|'ve)? paid $SUM|""" +
            """(?:confirm|acknowledge) receipt of your payment|""" +
            """(?:rechnungs)?betrag (?:ist|wurde) (?:bei uns )?(?:eingegangen|verbucht)|""" +
            """(?:votre|ton) (?:paiement|reglement)(?: \p{L}{1,14}){0,3}? enregistre|""" +
            """abbiamo registrato il (?:tuo |suo )?pagamento|""" +
            """we(?: have|'ve)? (?:charged|debited) (?:$SUM|your)|""" +
            """(?:wurde|wurden|haben wir)(?: [^ .]{1,20}){0,5}? (?:belastet|abgebucht|eingezogen)|""" +
            """zahlung(?: [^ .]{1,20}){0,3}? """ +
            """(?:erfolgreich|durchgeführt|verarbeitet|abgeschlossen|erfolgt|verbucht)|""" +
            """paiement(?: [^ .]{1,20}){0,3}? (?:accepte|effectue|traite|reussi|valide)|""" +
            """(?:a ete|est) debitee?|""" +
            """pagamento(?: [^ .]{1,20}){0,3}? (?:andato a buon fine|riuscito|effettuato|completato|elaborato)|""" +
            """(?:e stato|abbiamo) addebitat[oa]""" +
            """)(?![\p{L}])""",
    )

private const val PAYMENT = """(?:\p{L}{0,12}zahlung|payment|paiement|reglement|pagamento)"""

/** The words that may stand between a payment and the word for its arrival. */
private const val SINCE =
    """(?:(?:of|to|for|von) [^ ]{1,20} )?""" +
        """(?:(?:has|have|was|is|been|now|successfully|wurde|ist|a|bien|ete|est|e|stato) ){0,3}"""

/** A word for a payment as its own noun beside the word for received. */
internal val PAYMENT_ARRIVED =
    foldedRegex(
        """(?<![\p{L}-])(?:$PAYMENT $SINCE(?:received|successful|confirmed|completed|went through|eingegangen|""" +
            """erhalten|erfolgreich|abgeschlossen|bestätigt|recu|effectue|confirme|accepte|reussi|ricevuto|""" +
            """effettuato|confermato|riuscito)|""" +
            """(?:received|got) your (?:[^ ]{1,20} )?payment|successful payment|zahlungseingang|""" +
            """dankend erhalten|abbiamo ricevuto il (?:tuo |suo )?pagamento|""" +
            """nous avons (?:bien )?recu votre (?:paiement|reglement))(?![\p{L}])""",
    )

internal val THANKS_FOR_PAYMENT =
    foldedRegex(
        """(?<![\p{L}])(?:(?:thanks|thank you) for (?:your |the )?(?:[^ ]{1,20} )?payment|""" +
            """(?:danke|vielen dank) für (?:ihre |deine |die )?\p{L}{0,12}zahlung|""" +
            """merci pour (?:votre |ton )(?:paiement|reglement)|""" +
            """grazie per (?:il )?(?:tuo |suo )?pagamento)(?![\p{L}])""",
    )

/** Not "to be paid in full", which asks for the money. */
internal val PAID_IN_FULL =
    foldedRegex(
        """(?<![\p{L}])(?:paid in full|vollständig bezahlt|vollumfänglich beglichen|""" +
            """(?:payee|reglee) en totalite|integralement (?:payee|reglee)|""" +
            """(?:interamente|completamente) (?:pagata|saldata))(?! by| bis| werden| sein| avant| entro)(?![\p{L}])""",
    )

internal val PAID_ALONE =
    Regex("""(?<![\p{L}])(?:paid|bezahlt|payee?|pagat[ao])(?![\p{L}])""")

/** A library's "checkout receipt" lists what was borrowed, and nothing was paid. */
internal val RECEIPT =
    foldedRegex(
        """(?<![\p{L}])(?<!checkout )(?:receipt|payment confirmation|zahlungsbestätigung|quittung|""" +
            """confirmation de paiement|recu de (?:votre |ton )?(?:paiement|reglement)|conferma di pagamento|""" +
            """ricevuta di pagamento)(?![\p{L}])""",
    )

/** A subject with one of these still wants something. */
internal val ASKS_STILL =
    wholeWords(
        listOf("due", "reminder", "overdue", "outstanding", "required", "needed", "failed", "declined", "get paid") +
            listOf("mahnung", "\\p{L}{0,12}erinnerung", "fällig", "offene?", "rappel", "scadenza", "sollecito"),
    )

internal val PAID_WORDS =
    wholeWords(
        listOf("has been paid", "was paid", "paid on", "paid in full", "payment received") +
            listOf("we received your payment", "we have received your payment", "thank you for your payment") +
            listOf("wurde bezahlt", "ist bezahlt", "bezahlt am", "zahlung erhalten", "zahlungseingang") +
            listOf("zahlungsbestätigung", "vielen dank für ihre zahlung", "quittung", "dankend erhalten") +
            listOf("a(?: bien)? été payée?", "paiement reçu", "confirmation de paiement", "merci pour votre paiement") +
            listOf("è stat[ao] pagat[ao]", "pagamento ricevuto", "conferma di pagamento", "ricevuta di pagamento"),
    )

/**
 * Whether [text], folded, holds a part of any word that pays or takes back a bill, which most
 * sentences do not, so the longer patterns are left alone.
 */
internal fun speaksOfABill(text: String): Boolean = BILL_STEMS.any { it in text }

private val BILL_STEMS =
    listOf("pay", "paid", "paie", "paga", "zahl", "regl", "receipt", "quittung", "dankend", "balance", "due") +
        listOf("betrag", "saldo", "saldat", "solde", "beglich", "settle", "acquitt", "cancel", "void") +
        listOf("account", "konto", "compte", "conto", "bin ", "throw", "weg", "jete", "cestin", "buttar") +
        listOf("our side", "our end", "action", "erledigt", "zu tun", "a faire", "en ordre", "a posto") +
        listOf("fare nulla", "up to date", "a jour", "in regola") +
        listOf("fare niente", "versicher", "kasse", "mutuelle", "assur", "assicur", "insur", "e through") +
        listOf("waived", "mistake", "in error", "accident", "versehen", "irrtum", "falschlich") +
        listOf("erreur", "errore", "sbaglio") +
        listOf("offen", "owe", "outstanding", "nothing", "nichts", "rien", "nulla", "niente", "geld", "cheque") +
        listOf("versament", "withdrawn", "storn", "aufgehoben", "annul", "credit", "gutschrift", "avoir", "money") +
        listOf("virement", "bonifico", "transfer", "uberweis", "ueberweis") +
        listOf(
            "charge",
            "debit",
            "belast",
            "abgebucht",
            "eingezogen",
            "addebit",
            "buon fine",
            "took",
            "taken",
            "prelev",
        )
