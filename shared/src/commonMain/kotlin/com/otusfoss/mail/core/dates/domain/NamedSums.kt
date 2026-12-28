package com.otusfoss.mail.core.dates.domain

// A sum of money inside a sentence, for the patterns that read who paid.

private const val CURRENCY = """(?:£|€|\$|chf|fr\.|eur|gbp)"""

/** "184,30" and "184.30" with no currency are sums too, and "14.30" may be an hour. */
internal const val PAID_SUM =
    """(?:$CURRENCY ?\d[\d.,']{0,11}|\d[\d.,']{0,11} ?(?:$CURRENCY|euros?|franken|francs|franchi|pounds)|""" +
        """(?:\d[\d.']{0,9},|\d['\d]{2,9}\.)\d\d(?![\d.]))"""

/** What a sum before it only prices: "your £200 invoice" names a document and no money sent. */
private const val PRICED =
    """(?:invoices?|bills?|quotes?|quotation|estimates?|orders?|claim|\p{L}{0,14}rechnung|angebot|offerte|""" +
        """kostenvoranschlag|bestellung|auftrag|facture|devis|commande|fattura|preventivo|ordine)"""

/** "Your £185.70", "Deine 85,50 €": the reader's sum stands for the payment. */
internal const val THEIR_SUM =
    """(?:your|the|deine?|ihre?|eure?|vos|votre|tes|ton|i (?:suoi|tuoi|vostri)|il (?:suo|tuo|vostro)|""" +
        """die|den|der|les|le|i|il) $PAID_SUM(?![.,']?\d)(?![ -]$PRICED(?![\p{L}]))"""
