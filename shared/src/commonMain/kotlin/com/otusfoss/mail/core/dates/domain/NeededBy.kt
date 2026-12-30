package com.otusfoss.mail.core.dates.domain

/*
 * "I need your choices by Friday" asks for something the reader has to hand over or decide. "I need your
 * luck", "your landlord to fix the damp" and "mi serve la macchina" ask for nothing by then.
 */

private const val ANSWER =
    """(?:(?:answer|choice|decision|number|name|size|confirmation|signature|order|payment|detail|address|photo|""" +
        """vote|preference|sheet|copy|draft|text|essay|report|repl)(?:s|es|y|ies)?|money|copies|""" +
        """antwort|rückmeldung|entscheidung|auswahl|bestätigung|unterschrift|bestellung|zahlung|antworten|namen?|""" +
        """grössen?|angaben|adressen?|fotos?|blatt|kopien?|text|entwurf|geld|""" +
        """(?:réponse|choix|décision|nombre|nom|taille|signature|commande|coordonnée|adresse|feuille|copie|texte|""" +
        """paiement)s?|argent|""" +
        """rispost[ae]|scelt[ae]|decision[ei]|numer[oi]|nom[ei]|tagli[ae]|conferm[ae]|firm[ae]|ordin[ei]|dati|""" +
        """indirizz[oi]|fogli[oi]?|copi[ae]|test[oi]|soldi|pagamento)"""

/** Such a thing, right behind the words for needing it, and the day after it. */
internal const val GIVES_BY =
    """(?= (?:[\p{L}\d'-]{1,14} ){0,3}?(?:$PAPER|$ANSWER)(?![\p{L}])[^.!?:]{0,80}?""" +
        """(?<![\p{L}])(?:by|before|bis|avant|entro)(?![\p{L}]))"""
