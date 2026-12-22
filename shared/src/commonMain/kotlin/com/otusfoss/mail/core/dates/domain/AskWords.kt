package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.wholeWords

/** What a request or an obligation asks for: paying or handing in, as a verb or a noun. */
internal val ACTS =
    wholeWords(
        listOf("pay", "payment", "settle", "transfer", "submit", "return", "send", "hand in", "reply", "respond") +
            listOf("register", "rsvp", "sign", "confirm", "upload", "complete", "let us know") +
            listOf("\\p{L}{0,12}zahlen", "zahle", "zahlt", "überweisen", "überweise", "begleichen", "begleiche") +
            listOf("einreichen", "retournieren", "zurücksenden", "einsenden", "abgeben", "anmelden", "antworten") +
            listOf("bestätigen", "ausfüllen", "senden sie", "schicken sie", "reichen sie", "geben sie") +
            listOf("melden sie", "um (?:die )?(?:begleichung|überweisung|zahlung|bezahlung|rückmeldung|antwort)") +
            listOf("payer", "payez", "paiement", "régler", "réglez", "règlement", "verser", "versez", "virer") +
            listOf("virez", "virement", "acquitter", "renvoyer", "retourner", "répondre", "répondez") +
            listOf("inscrire", "inscrivez", "confirmer", "confirmez", "envoyer", "envoyez", "transmettre") +
            listOf("transmettez", "procéder", "procédez", "effectuer", "faire parvenir", "nous parvenir") +
            listOf("pagare", "paga", "pagate", "pagamento", "versare", "saldare", "restituire", "inviare", "invii") +
            listOf("provvedere", "provvedi", "provveda") +
            listOf("inviate", "rispondere", "rispondi", "iscriversi", "confermare", "conferma", "effettuare") +
            listOf("fare pervenire"),
    )

/** German parts a verb around its date: "geben Sie es bis 29.01. ab", within one sentence. */
internal val SPLIT_VERB =
    Regex(
        """(?<![\p{L}])(?:(?:geben|gib|gebt)(?![\p{L}])[^!?]{0,120} ab|""" +
            """(?:reichen|reiche|reicht)(?![\p{L}])[^!?]{0,120} ein|""" +
            """(?:senden|sende|schicken|schicke|schickt)(?![\p{L}])[^!?]{0,120} zuruck)(?![\p{L}])""",
    )

/** Asks the reader, or says what the reader must do; the act follows in the same clause. */
internal val REQUESTS =
    wholeWords(
        listOf("please", "kindly", "we ask you to", "we kindly ask you to", "you are asked to") +
            listOf("bitte", "wir bitten", "wir bitten sie", "wir bitten dich", "wir ersuchen sie") +
            listOf("merci de", "merci d", "veuillez", "prière de", "s'il vous plaît", "nous vous prions de") +
            listOf("si prega di", "la preghiamo di", "ti preghiamo di", "vi preghiamo di", "la invitiamo a") +
            listOf("le chiediamo di", "ti chiediamo di", "vi chiediamo di", "nous vous demandons de") +
            listOf("you must", "you need to", "you have to", "make sure", "remember to", "don't forget") +
            listOf("do not forget", "sie müssen", "müssen sie", "du musst", "musst du", "denken sie daran") +
            listOf("vergessen sie nicht", "vous devez", "tu dois", "n'oubliez pas", "non dimenticare") +
            listOf("non dimentichi", "denk daran", "denk dran", "denkt daran", "pensez à", "pense à") +
            listOf("ricordati di", "ricordatevi di", "ricordate di", "si ricordi di"),
    )

/** Asks when its sentence ends in a question mark, and grants otherwise: "Puoi pagare entro il". */
internal val COULD_YOU =
    Regex(
        """(?<![\p{L}])(?:(?:can|could|would) you|(?:kannst|konntest) du|(?:konnen|konnten) sie|""" +
            """(?:pouvez|pourriez)[- ]vous|(?:peux|pourrais)[- ]tu|""" +
            """puoi|puo|potete|potresti|potrebbe|potreste)(?![\p{L}])""",
    )

/** "Überweise ich dir" is the sender's own act, though the verb comes first. */
private const val NOT_THE_SENDER = """(?! (?:ich|wir|io|noi|nous)(?![\p{L}]))"""

/** German puts the reader after the verb, wherever it stands: "den Betrag begleichen Sie bitte". */
internal val VERB_THEN_READER =
    Regex(
        """(?<![\p{L}])(?:zahlen|bezahlen|uberweisen|begleichen|reichen|senden|schicken|geben|retournieren)""" +
            """ sie (?:bitte|uns)(?![\p{L}])""",
    )

/** A verb that opens a clause asks the reader: "Pay by", "Zahlen Sie", "Réglez", "Paga entro". */
internal val IMPERATIVE =
    Regex(
        """[-*•|>· ]{0,4}(?:(?:then|also|and|und|dann|puis|poi) )?(?:""" +
            """pay|settle|transfer|submit|return|send|reply|respond|register|rsvp|confirm|complete|sign|upload|""" +
            """hand in|(?:make|arrange)(?: your| a)? payment|payable|zahlbar|pagabile|""" +
            """(?:zahlen|bezahlen|uberweisen|begleichen|reichen|senden|schicken|geben|melden) sie|""" +
            """zahle|bezahle|uberweise|begleiche|payez|reglez|versez|virez|renvoyez|retournez|repondez|""" +
            """inscrivez|envoyez|transmettez|confirmez|procedez|effectuez|""" +
            """paga|pagate|versa|versate|salda|saldate|invia|inviate|restituisci|restituite|rispondi|conferma|""" +
            """iscriviti|effettua|effettuate|pagare|versare|saldare|payer|regler|a payer|a regler|""" +
            """(?:lei |tu )?dev[ei])(?![\p{L}'])$NOT_THE_SENDER""",
    )

/** What a bill itself must have done to it, which asks its reader all the same. */
internal val BILL_MUST =
    Regex(
        """(?<![\p{L}])(?:(?:must|has to|needs to|should|is to) be (?:paid|settled|made|received)|""" +
            """(?:must|has to|needs to|should|is to) be (?:filed|submitted|returned|handed in)|""" +
            """(?:must|has to) reach us|""" +
            """(?:muss|mussen)(?![\p{L}])[^!?]{0,80}(?:bezahlt|uberwiesen|beglichen) (?:werden|sein)|""" +
            """(?:muss|mussen)(?![\p{L}])[^!?]{0,80}(?:eingehen|eintreffen|erfolgen)|""" +
            """(?:ist|sind)(?![\p{L}])[^!?]{0,80}zu (?:bezahlen|zahlen|begleichen|uberweisen)|""" +
            """doit (?:etre (?:reglee?|payee?|versee?|effectuee?)|nous parvenir)|""" +
            """va (?:pagat|saldat|versat)[oa]|deve essere (?:pagat|effettuat|saldat|versat)[oa])(?![\p{L}])""",
    )

/** Paying as a noun that opens its clause: "Payment is required by", "Zahlung bis". */
internal val PAYING_NOUN =
    Regex(
        """[-*•|>· ]{0,4}(?:(?:your|full|final|the|ihre|die|votre|le|il|la) )?""" +
            """(?:payment|zahlung|uberweisung|paiement|reglement|pagamento|versement)(?: in full)?""" +
            """(?: (?:is required|is requested|is expected|must be made|must reach us))?(?: no later than)? ?""",
    )

/** Reminders that are worded with "not", and polite words that look like a condition. */
internal val NO_CONDITION =
    wholeWords(
        listOf("don't forget", "do not forget", "no later than", "not later than", "nicht später als") +
            listOf("vergessen sie nicht", "nicht vergessen", "n'oubliez pas", "pas plus tard que") +
            listOf("entro e non oltre", "non dimenticare", "non dimentichi", "si prega", "s'il vous plaît") +
            listOf("s'il te plaît"),
    )
