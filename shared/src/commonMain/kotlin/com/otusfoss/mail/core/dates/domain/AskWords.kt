package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.SAME_SENTENCE
import com.otusfoss.mail.core.text.foldedRegex
import com.otusfoss.mail.core.text.wholeWords

/** What a request or an obligation asks for: paying or handing in, as a verb or a noun. */
internal val ACTS =
    wholeWords(
        listOf(
            "überweis",
            "bezahl",
            "pay",
            "payment",
            "settle",
            "transfer",
            "submit",
            "return",
            "send",
            "hand in",
            "reply",
            "respond",
        ) +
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
            listOf("provvedere", "provvedi", "provveda", "inviarci", "consegnare", "compilare") +
            listOf("let me know", "get back to", "fill in", "fill out", "enrol", "enroll", "provide", "renew") +
            listOf("melde", "meldet", "bescheid", "überweist", "schickt", "sendet", "zukommen", "eintragen") +
            listOf("inviate", "rispondere", "rispondi", "iscriversi", "confermare", "conferma", "effettuare") +
            listOf("riconsegnare", "riconsegnate", "riconsegni", "comunicare", "comunicateci", "comunicarci") +
            listOf("mitteilen", "communiquer", "communiquez", "indiquer", "indiquez", "notify us") +
            listOf("fare pervenire", "reach us", "reaches us"),
    )

/** "Please note that" tells the reader something and asks for nothing. */
internal val NOTE =
    wholeWords(
        listOf("please note(?: that)?", "bitte beachten sie,?(?: dass)?", "veuillez noter que", "si prega di notare"),
    )

/** "It must be paid": what the sentence before names, or a verb with no subject of its own. */
internal val STANDS_FOR_IT =
    Regex("""\s*(?:it|this|das|dies|er|sie|es|il|elle|cela|lo|la|deve|va)(?![\p{L}'])""")

/** What a bill or a form must have done to it, when the sentence has to show that it is the reader's. */
internal val FILING =
    Regex(
        """(?<![\p{L}])(?:(?:must|has to|needs to|should|is to) be (?:filed|submitted|returned|handed in)|""" +
            """doit etre (?:deposee?|remise?|retournee?|renvoyee?)|est a (?:deposer|remettre|retourner|renvoyer))""" +
            """(?![\p{L}])""",
    )

/** "The annual report" is nobody's in particular; "your report" and "the form" are the reader's. */
internal val THEIRS =
    wholeWords(
        listOf("your", "this", "ihre?[mnrs]?", "dein\\p{L}{0,2}", "votre", "vos", "tuo", "tua", "suo", "forms?") +
            listOf("slip", "formular", "formulaire", "modulo", "dossier"),
    )

/** Not "I need your luck: the results are out by …". */
private const val THEN_BY = """(?=[^.!?:]{0,80}?(?<![\p{L}])(?:by|before|bis|avant|entro)(?![\p{L}]))"""

/** Asks the reader, or says what the reader must do; the act follows in the same clause. */
internal val REQUESTS =
    wholeWords(
        listOf(
            "per favore",
            "per piacere",
            "please",
            "kindly",
            "we ask you to",
            "we kindly ask you to",
            "you are asked to",
        ) +
            listOf("bitte", "wir bitten", "wir bitten sie", "wir bitten dich") +
            listOf("(?:wir ersuchen|ich ersuche)(?: sie)?") +
            listOf(
                "merci de(?! (?:votre|ta|ton|vos|tes) )",
                "merci d",
                "veuillez",
                "prière de",
                "s'il vous plaît",
                "nous vous prions de",
            ) +
            // Who asks, whom, and "to", with an adverb between: "le chiedo gentilmente di".
            listOf(
                "(?:le|la|vi|ti) (?:chiedo|chiediamo|prego|preghiamo|invito|invitiamo)(?: \\p{L}{3,14}mente)? (?:di|a)",
                "vous (?:invitons|invite|prions|prie|demandons|demande)(?: \\p{L}{3,14}ment)? (?:à|de)",
                "(?:ich|wir) (?:bitte|bitten|ersuche|ersuchen) (?:sie|dich|euch)",
                "(?:we|i) (?:kindly )?(?:ask|invite) (?:kindly )?you to",
            ) +
            listOf("si prega di") +
            listOf("you must", "you need to", "you have to", "make sure", "remember to", "don't forget") +
            listOf("do not forget", "sie müssen", "müssen sie", "du musst", "musst du", "denken sie daran") +
            listOf("vergessen sie nicht", "vous devez", "tu dois", "n'oubliez pas", "non dimenticare") +
            listOf("non dimentichi", "denk daran", "denk dran", "denkt daran", "pensez à", "pense à") +
            listOf("ricordati di", "ricordatevi di", "ricordate di", "si ricordi di") +
            listOf("we need your", "we would appreciate", "we'd appreciate", "we remind you to") +
            listOf("(?:vi|ti|le) ricordiamo di", "nous vous rappelons de", "wir erinnern (?:sie|euch|dich) daran") +
            listOf(
                "(?:la|ti|vi|le) prego di",
                "remercions (?:par avance )?de bien vouloir",
                "nous vous saurions gré de",
            ) +
            listOf("we(?: would|'d| should)? be grateful (?:if you (?:could|would)|for your)", "we require your") +
            listOf(
                "(?:le|ti|vi) chiederei di",
                "i would ask you to",
                "je vous demanderais de",
                "nous vous remercions de",
                "resta(?:no)? da (?:pagare|versare|saldare)",
                "il (?:vous|te) reste à",
            ) +
            listOf(
                "(?:conferma|dim|fam|manda|invia|scrivi)(?:mi|ci)",
                "(?:conferma|di|fa|manda|invia|scriva)te(?:mi|ci)",
            ) +
            listOf("we need you to", "we(?:'d| would) like you to", "be sure to", "è gradit[oa]") +
            // "I need your choices", "mi serve il modulo": a holiday one needs is nobody's duty.
            listOf("i need your$THEN_BY", "ich brauche (?:deine|eure|ihre)[nrs]?$THEN_BY") +
            listOf("il me faut (?:ta|ton|tes|votre|vos)$THEN_BY", "mi serv(?:e|ono) (?:il|la|lo|i|gli|le)$THEN_BY") +
            listOf(
                "si prega",
                "(?:sono|siete) pregat[io] di",
                "vous êtes priée?s? de",
                "bitten wir (?:sie|dich|euch)",
            ) +
            listOf(
                "wir wären (?:ihnen )?(?:dankbar|froh),? wenn (?:sie|du)",
                "vi saremmo grati se",
                "le saremmo grati se",
            ),
    )

/** Asks when its sentence ends in a question mark, and grants otherwise: "Puoi pagare entro il". */
internal val COULD_YOU =
    foldedRegex(
        """(?<![\p{L}])(?:(?:can|could|would) you|(?:kannst|könntest) du|(?:können|könnten) sie|""" +
            """(?:pouvez|pourriez)[- ]vous|(?:peux|pourrais)[- ]tu|""" +
            """könnt ihr|puoi|puo|potete|potresti|potrebbe|potreste)(?![\p{L}])""",
    )

/** A request put as a question in the present: "Me li mandi entro …?", "Schickst du mir … bis …?" */
internal val DO_YOU =
    Regex(
        """(?<![\p{L}])(?:(?:me|mi|ce|ci) (?:(?:lo|li|la|le) )?\p{L}{2,12}[ia](?: \p{L}{1,12}){0,4}(?= entro)|""" +
            """(?:schickst|sendest|gibst|sagst|bringst|meldest) du|tu (?:me|m'|nous) \p{L}{2,12}s)(?![\p{L}])""",
    )

/** "Überweise ich dir" is the sender's own act, though the verb comes first. */
private const val NOT_THE_SENDER = """(?! (?:ich|wir|io|noi|nous)(?![\p{L}]))"""

/** German puts the reader after the verb, wherever it stands: "den Betrag begleichen Sie bitte". */
internal val VERB_THEN_READER =
    foldedRegex(
        """(?<![\p{L}])(?:zahlen|bezahlen|überweisen|begleichen|reichen|senden|schicken|geben|retournieren)""" +
            """ sie (?:bitte|uns)(?![\p{L}])|(?<![\p{L}])(?:tragt|tragen) (?:sich|euch) bitte(?![\p{L}])|""" +
            // "Compilate il modulo e consegnatelo": the clitic names the reader's paper.
            """(?<![\p{L}])(?:consegnate|riconsegnate|restituite|rimandate|rispedite|inviate|compilate|firmate)""" +
            """(?:lo|la|li|le)(?![\p{L}])""",
    )

/** A verb that opens a clause asks the reader: "Pay by", "Zahlen Sie", "Réglez", "Paga entro". */
internal val IMPERATIVE =
    foldedRegex(
        """[-*•|>· ]{0,4}(?:(?:then|also|and|und|dann|puis|poi) )?(?:""" +
            """pay|settle|transfer|submit|return|send|reply|respond|register|rsvp|confirm|complete|sign|upload|""" +
            """hand in|(?:make|arrange)(?: your| a)? payment|payable|zahlbar|pagabile|""" +
            """(?:gib|gebt|geben sie) (?:mir|uns)|sagt? (?:mir|uns)|""" +
            """tell (?:me|us)|drop (?:me|us) a line|let (?:me|us) know|""" +
            """dites-(?:moi|nous)|dis-(?:moi|nous)|(?:faites|fais)[- ](?:moi|nous) savoir|""" +
            """fatemi sapere|fateci sapere|fammi sapere|""" +
            """zahle|bezahle|überweise|begleiche|überweis|bezahl|""" +
            """(?:envoie|verse|vire|paie|paye|règle|renvoie)(?:-(?:moi|nous|les?|la))?|""" +
            """paga|pagate|versa|versate|salda|saldate|invia|inviate|restituisci|restituite|rispondi|conferma|""" +
            """iscriviti|effettua|effettuate|pagare|versare|saldare|payer|regler|a payer|a regler|""" +
            """(?:rispedisci|rimanda|restituisci|consegna|riconsegna|rinvia|invia|spedisci|manda|riporta|compila|""" +
            """firma|salda|paga|versa|trasmetti)(?:me|ce|ve)?(?:lo|la|li|le)|""" +
            """carica|caricate|carichi|allega|allegate|alleghi|compila|compilate|compili|consegnate|consegni|""" +
            """restituisca|trasmetta|paghi|rispedisca|inserisca|""" +
            """(?:lei |tu )?dev[ei])(?![\p{L}'])$NOT_THE_SENDER""",
    )

/** A sender that waits for a filled-in paper asks for it. */
internal val NEEDED =
    foldedRegex(
        """(?<![\p{L}])(?:we need (?:both|all)?(?: of)? ?(?:them|these|it|this|the \p{L}{2,12})""" +
            """$SAME_SENTENCE{0,30}?back|""" +
            """wir brauchen (?:beide|alle|es|sie)$SAME_SENTENCE{0,50}?zurück|""" +
            """(?:nous avons besoin|il nous faut) (?:des|les) deux$SAME_SENTENCE{0,30}?en retour|""" +
            """ci servono entrambi$SAME_SENTENCE{0,30}?(?:firmati|indietro)|""" +
            """(?:il (?:vous |te )?reste|there (?:is|remains)|you (?:still )?have|""" +
            """es (?:sind|bleiben) noch|restano?|mancano?)""" +
            """(?![\p{L}])$SAME_SENTENCE{0,60}?(?<![\p{L}])(?:à (?:payer|régler|verser)|(?:left|still) to pay|""" +
            """zu (?:zahlen|bezahlen|begleichen)|da (?:pagare|versare|saldare))|""" +
            """(?:(?:we (?:still )?(?:need|require)|wir benötigen(?: noch)?|""" +
            """il nous faut|nous avons besoin d[eu]|ci serve|ci occorre)""" +
            """ (?:the|your|das|die|ihr[e]?|le|votre|il|la)? ?""" +
            """(?:completed|signed|filled|ausgefüllte?[ns]?|unterschriebene?[ns]?|""" +
            """(?=[^.!?]{0,30}(?:rempli|signe|compilat|firmat)))))(?![\p{L}])""",
    )

/** What an Italian bill or paper has done to it: "va consegnato", "vanno presentate". */
private const val DONE_WITH_IT =
    """(?:pagat|effettuat|saldat|versat|restituit|consegnat|riconsegnat|rispedit|compilat|inviat|presentat|""" +
        """inoltrat)"""

/** What a bill itself must have done to it, which asks its reader all the same. */
internal val BILL_MUST =
    foldedRegex(
        """(?<![\p{L}])(?:(?:must|has to|needs to|should|is to) be (?:paid|settled|made|received)|""" +
            """(?:must|has to|should|needs to) reach us|""" +
            """(?:muss|müssen)(?![\p{L}])[^!?]{0,80}""" +
            """(?:bezahlt|überwiesen|beglichen|eingegangen|gutgeschrieben) (?:werden|sein)|""" +
            """(?:muss|müssen)(?![\p{L}])[^!?]{0,80}(?:eingehen|eintreffen|erfolgen)|""" +
            """(?:ist|sind)(?![\p{L}])[^!?]{0,80}zu (?:bezahlen|zahlen|begleichen|überweisen)|""" +
            """doit (?:etre (?:reglee?|payee?|versee?|effectuee?)|nous parvenir)|""" +
            """(?:est|sont) à (?:payer|régler|verser|renvoyer|retourner|remettre|envoyer|transmettre|déposer)|""" +
            """(?:è|sono) da (?:effettuare|pagare|versare|saldare|consegnare|inviare|restituire)|""" +
            """(?:vanno|(?:devono|dovranno) essere) $DONE_WITH_IT[aeio]|""" +
            """(?:va|(?:deve|dovrà) essere) $DONE_WITH_IT[oa])(?![\p{L}])""",
    )

/** Paying as a noun that opens its clause: "Payment is required by", "Zahlung bis". */
internal val PAYING_NOUN =
    foldedRegex(
        """[-*•|>· ]{0,4}(?:(?:your|full|final|the|ihre|die|votre|le|il|la) )?""" +
            """(?:payment|zahlung|überweisung|paiement|reglement|pagamento|versement)(?: in full)?""" +
            """(?: (?:is required|is requested|is expected|must be made|must reach us))?(?: no later than)? ?|""" +
            // "Saldo: € 120,00 entro il": what is left, with its sum, is asked for.
            """[-*•|>· ]{0,4}(?:(?:il|le|the) )?(?:saldo|solde|balance|restbetrag)(?: (?:di|de|of|von))?(?: ?:)? ?""" +
            """(?:${MONEY.pattern})?,? ?""",
    )

/** "Let us know by Friday if you are coming" asks whether, which is no condition. */
internal val WHETHER =
    Regex(
        """(?<![\p{L}])(?:(?:let|tell) (?:me|us)(?: know)?|me dire|dis-(?:moi|nous)|dites-(?:moi|nous)|""" +
            """(?:faites|fais)[- ](?:moi|nous) savoir|fatemi sapere|fateci sapere|fammi sapere|""" +
            """confermami|confermatemi|dimmi|ditemi|mi (?:dici|conferm[ia])|""" +
            """sag(?:t|en sie)? (?:mir|uns)|gebt? (?:mir|uns) bescheid)""" +
            """[^.!?,;]{0,40}(?<![\p{L}])(?:if|si|se)(?![\p{L}])(?! (?:we|i|nous|je|noi|io)(?![\p{L}]))|""" +
            """(?<![\p{L}])whether(?![\p{L}])[^.!?;]{0,60}?(?<![\p{L}])(?:and|or) if(?![\p{L}])""",
    )

/** "If you could get it to me by Friday that would be grand" is a request, however it is put. */
internal val POLITELY_IF =
    foldedRegex(
        """(?<![\p{L}])(?:if you (?:could|would|can)(?=[^.!?]{0,120}(?:that|it)(?:'d| would) be(?![\p{L}]))|""" +
            """(?:wäre|fände ich) (?:super|toll|nett|schön|lieb|klasse),? wenn(?= (?:du|ihr|sie)(?![\p{L}]))|""" +
            """ce serait (?:gentil|super|parfait) si (?:vous pouviez|tu pouvais)|""" +
            """(?:grateful|appreciate it) if you could|(?:dankbar|froh),? wenn (?=(?:sie|du|ihr)(?![\p{L}]))|""" +
            """reconnaissante?s? si (?:vous pouviez|tu pouvais)|grat[ie] se (?:potesse|potessi|poteste)|""" +
            """sarebbe (?:gentile|bello|ottimo|perfetto) se (?:potesse|potessi|poteste)(?![\p{L}]))""",
    )

/** What a reader is given for acting early, which makes the day an offer's. */
internal val REWARD =
    wholeWords(
        listOf(
            "nous vous offrons",
            "vous est offerte?",
            "frais offerts",
            "we(?:'ll| will) waive",
            "we(?:'ll| will) give you",
        ) +
            listOf("schenken wir", "wir schenken", "in omaggio", "in regalo", "ti regaliamo", "le regaliamo"),
    )

/** Reminders that are worded with "not", and polite words that look like a condition. */
internal val NO_CONDITION =
    wholeWords(
        listOf("don't forget", "do not forget", "no later than", "not later than", "nicht später als") +
            listOf("vergessen sie nicht", "nicht vergessen", "n'oubliez pas", "pas plus tard que") +
            listOf(
                "entro e non oltre",
                "non oltre",
                "non dimenticare",
                "non dimentichi",
                "si prega",
                "s'il vous plaît",
            ) +
            listOf("grateful if you (?:could|would)", "(?:dankbar|froh),? wenn (?:sie|du)", "saremmo grati se") +
            // Italian "si" before these is no "if", as French "si" is.
            listOf("si (?:ricorda|comunica|informa|precisa|rammenta)(?: che)?") +
            listOf("s'il te plaît", "if (?:at all )?possible", "wenn (?:es )?möglich", "si possible", "se possibile") +
            listOf("even (?:if|though|when)", "auch wenn", "selbst wenn", "même si", "anche se"),
    )
