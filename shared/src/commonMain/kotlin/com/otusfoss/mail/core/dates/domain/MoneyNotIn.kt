package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.SAME_SENTENCE
import com.otusfoss.mail.core.text.foldedRegex

// What shows that the money a sentence speaks of is not in, or not all of it.

/** "I've seen your payment, but it is 20 short." */
internal fun saysThePaymentIsWrong(sentence: String): Boolean = BUT_NOT_RIGHT.containsMatchIn(sentence)

private val BUT_NOT_RIGHT =
    foldedRegex(
        """(?<![\p{L}])(?:but|aber|jedoch|allerdings|mais|ma|però)(?![\p{L}])$SAME_SENTENCE{0,60}?(?<![\p{L}])""" +
            """(?:short|wrong|too little|less|returned|bounced|falsch|zu wenig|fehl\p{L}{1,3}|zurück|""" +
            """manqu\p{L}{1,4}|faux|erroné|revenu|refusé|sbagliat[oa]|manca(?:no)?|tornat[oa]|rifiutat[oa])""" +
            """(?![\p{L}])""",
    )

/** "Not yet received", or an arrival still to come. */
internal val NOT_IN =
    foldedRegex(
        """(?<![\p{L}])(?:not|never|nicht|nie|kein\p{L}{0,2}|pas|aucune?|non|nessun\p{L}?|yet|by|until|before|bis|""" +
            """avant|entro|will|wird|sera|sarà|dès|appena|details|daten|(?:noch|bisher|bislang) nichts|rien reçu)""" +
            """(?![\p{L}])|n't(?![\p{L}])""",
    )

/** "We received your question about the payment", "Ihre Anfrage zur Zahlung": the message came, not the money. */
internal val MESSAGE_ABOUT_PAYING =
    foldedRegex(
        """(?<![\p{L}])(?:question|e?-?mail|message|request|enquiry|inquiry|query|letter|frage|anfrage|nachricht|""" +
            """demande|courriel|domanda|richiesta) (?:about|regarding|concerning|on|to|for|zur|zum|wegen|über|""" +
            """bezüglich|sur|concernant|pour|au sujet|à propos|sul|sulla|riguardo|per)(?![\p{L}])""" +
            """(?: \p{L}{1,14}){0,3}? $PAYMENT_NOUN""",
    )

/** As [statesAny], for money that came: "payment must be received" and "might have arrived" say it has not. */
internal fun String.statesArrived(arrival: Regex): Boolean =
    arrival.findAll(this).any { !OWED_OR_SUPPOSED.containsMatchIn(it.value) && states(it.range) }

private val OWED_OR_SUPPOSED =
    foldedRegex(
        """(?<![\p{L}])(?:must|should|might|needs? to|has to|have to|muss|müssen|sollten?|doit|doivent|devrait|""" +
            """deve|devono|dovrebbe)(?![\p{L}])""",
    )
