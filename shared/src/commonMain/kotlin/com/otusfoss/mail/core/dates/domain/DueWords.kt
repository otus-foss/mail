package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.wholeWords

/** Papers an Italian school, club or office wants handed in, which "va consegnato" speaks of. */
private val ITALIAN_PAPERS =
    wholeWords(
        listOf("certificat[oi]", "autorizzazion[ei]", "domand[ae]", "sched[ae]", "questionario", "dichiarazion[ei]") +
            listOf("attestat[oi]", "delega", "liberatoria", "consenso", "documentazione", "ricevut[ae]") +
            // "Quote" alone is an English offer.
            listOf("iscrizion[ei]", "copi[ae]", "(?:le|delle) quote"),
    )

/** Whether folded [words] name something that can be due. */
internal fun namesWhatIsOwed(words: String): Boolean =
    OWED.containsMatchIn(words) || ITALIAN_PAPERS.containsMatchIn(words)

/** What can be due: a bill, something on it, or a form or a piece of work to hand in. */
internal val OWED =
    wholeWords(
        listOf("invoices?", "bills?", "payments?", "rent", "fees?", "premiums?", "instal?lments?", "balance") +
            listOf("amount", "total", "tax(?:es)?", "tuition", "deposit", "loan", "dues", "charges?", "subscription") +
            listOf("forms?", "assignments?", "homework", "essay", "report", "return", "application", "library") +
            listOf("books?", "rental", "renewal", "membership", "statement", "contribution", "fine", "money") +
            listOf("\\p{L}{0,20}rechnung(?:en)?", "\\p{L}{0,20}betrag", "\\p{L}{0,20}miete", "\\p{L}{0,20}prämie") +
            listOf("\\p{L}{0,20}rate", "\\p{L}{0,20}raten", "\\p{L}{0,20}gebühr(?:en)?", "\\p{L}{0,20}beitrag") +
            listOf("\\p{L}{0,20}beiträge", "\\p{L}{0,20}zahlung(?:en)?", "\\p{L}{0,20}steuern?", "anzahlung") +
            listOf("\\p{L}{0,20}formular", "\\p{L}{0,20}antrag", "hausaufgaben?", "darlehen", "kredit", "saldo") +
            listOf("\\p{L}{0,12}erklärung", "unterlagen", "bücher", "ausleihe", "abonnement", "mitgliedschaft") +
            listOf(
                "factures?",
                "montant",
                "loyer",
                "cotisation",
                "prime",
                "acompte",
                "solde",
                "paiements?",
                "déclaration",
                "dossiers?",
                "attestations?",
                "justificatifs?",
            ) +
            listOf("échéance", "impôts?", "taxe", "redevance", "mensualité", "formulaire", "devoirs?", "frais") +
            listOf("fattur[ae]", "importo", "affitto", "rat[ae]", "premio", "quota", "acconto", "bollett[ae]") +
            listOf(
                "pagament[oi]",
                "documenti",
                "versamento",
                "canone",
                "tass[ae]",
                "imposta",
                "modulo",
                "compito",
                "spese",
                "contributo",
            ),
    )
