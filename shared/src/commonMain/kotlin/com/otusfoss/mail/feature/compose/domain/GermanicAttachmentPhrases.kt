package com.otusfoss.mail.feature.compose.domain

internal val englishAttachments =
    AttachmentPhrases(
        promises =
            listOf(
                "(see|find|check|review|view|read|open) (\\S+ ){0,3}(attached|attachments?|enclosed)",
                "(i|we) ((ve|have|am|m|are|re|just|also|already|now|hereby) )*(attached|attaching|enclosed?|enclosing)",
                "(i|we) ((ll|will|shall|d|would|want|wanted|like|meant|am|m|going|to|also|just|now) )*(attach|enclose)",
                "(forgot|forgotten) (\\S+ )?to attach",
                "let me attach",
                "attached|attaching|pfa",
                "enclosed (is|are|please|you|the|my|our|a|an)",
                "(is|are) enclosed",
                "(in|as) (the |an |a |this |my |our )?(attachments?|enclosure)",
                "attachments? (contains?|includes?|shows?|below)",
            ),
        lookalikes =
            listOf(
                "(you|he|she|they) ((ve|have|had|d|ll|will|just|already|also) )*(attach|attached|attaching|enclosed)",
                "you (\\S+ )?(forgot|forgotten) to attach",
                "(your|his|her|their) ((email|mail|last|latest|previous|pdf) )?(attached|enclosed|attachments?)",
                "attachments? ((that|which) )?(you|he|she|they) ((ve|have|had|just) )*(sent|shared|forwarded|added)",
                "(the|that) (attached|enclosed) (\\S+ ){1,2}(you|he|she|they) ((ve|have|had|just) )*(sent|shared)",
                "(no|any|without|nothing|never) ((files?|documents?|new|other|an|the|is|was|were|got|been) )*" +
                    "(attached|attachments?|enclosed)",
                "(not|t|cannot|unable) ((yet|be|been|actually|get|properly|able|to|open|see|find|read|view" +
                    "|the|an|any|files?|documents?) )*(attached|attachments?|attaching|enclosed)",
                "(thanks|thank you|thx) for (\\S+ ){0,3}(attached|attaching|attachments?|enclosed)",
                "(i|we) ((ve|have|had|just|already) )*(got|received|opened|checked|reviewed|read|saw|seen)" +
                    " ((the|your|all|both|this|that|these|those) )*(attached|attachments?|enclosed)",
                "(for|you|re|without|before|mind) attaching",
                "attached to (?!(this|the|my|our|that) (e mail|email|mail|message|reply))\\S+",
                "(strings?|emotionally|very|too|deeply|grown|become|getting) attached",
            ),
    )

private const val GERMAN_NOUN = "(anh(a|ae)ng(e|en|s)?|anlagen?|beilagen?)"
private const val GERMAN_PARTICIPLE = "(angeh(a|ae)ngt|beigef(u|ue)gt|beigelegt)"

/** Where the split-off "an" of "ich hänge die Datei an" can stand. */
private const val GERMAN_AN = "an(?=( )?(\\n|$)| und )"
private const val GERMAN_ATTACH = "(anzuh(a|ae)ngen|beizuf(u|ue)gen|beizulegen)"
private const val GERMAN_SEND = "(finde|erhalt|erhaelt|send|schick|ubersend|uebersend)\\S*"

internal val germanAttachments =
    AttachmentPhrases(
        promises =
            listOf(
                "anbei|beiliegend\\S*",
                "$GERMAN_PARTICIPLE\\S*",
                "anliegend (\\S+ ){0,3}$GERMAN_SEND",
                "(im|in|als|siehe|s\\n) (\\S+ )?anh(a|ae)ng(e|en)?",
                "anhang (enthalt|enthaelt|zeigt|beachten)",
                "(in der|siehe|s\\n) beilagen?",
                "(als|siehe|s\\n) anlagen?",
                "in (der|den) anlagen? (\\S+ ){0,3}$GERMAN_SEND",
                "$GERMAN_SEND (\\S+ ){0,8}in (der|den) anlagen?",
                "(ich|wir) (\\S+ ){0,2}h(a|ae)ng(e|en)? (\\S+ ){1,8}$GERMAN_AN",
                "h(a|ae)ng(e|en)? (ich|wir) (\\S+ ){0,8}$GERMAN_AN",
                "h(a|ae)ng(t|en) $GERMAN_AN",
                "(ich|wir) (\\S+ ){0,2}(fuge|fuege|fugen|fuegen|lege|legen) (\\S+ ){1,8}bei$CLAUSE_END",
                "(fuge|fuege|fugen|fuegen|lege|legen) (ich|wir) (\\S+ ){0,8}bei$CLAUSE_END",
                "(ich|wir) (\\S+ ){0,2}(schicke|schicken|sende|senden) (\\S+ ){1,8}mit$CLAUSE_END",
                "(ich|wir) (werden?|will|wollten?|wollen|mochten?|moechten?) (\\S+ ){0,8}" +
                    "(anh(a|ae)ngen|beif(u|ue)gen|beilegen)",
                GERMAN_ATTACH,
            ),
        lookalikes =
            listOf(
                "(dein|euer|eur|ihr)\\S* ($GERMAN_NOUN|$GERMAN_PARTICIPLE\\S*)",
                "(du|ihr|sie) (\\S+ ){0,3}$GERMAN_PARTICIPLE (hast|habt|haben|hattest|hattet|hatten)",
                "(hast|habt) (\\S+ ){1,6}$GERMAN_PARTICIPLE",
                // Only a clause that starts so is a question to the reader; "wir haben sie angehängt" is not.
                "(?<![^\\n]\\s)haben sie (\\S+ ){0,6}$GERMAN_PARTICIPLE",
                "(kein\\S*|ohne|nichts?|nie) ((der|die|das|den|dem|im|in|als|mehr|noch|\\S*datei\\S*) )*" +
                    "($GERMAN_NOUN|$GERMAN_PARTICIPLE\\S*|anbei)",
                "(danke?|dank|bedanke) (\\S+ )?(fur|fuer) ((den|die|das|deine?n?|ihren?) )?" +
                    "($GERMAN_NOUN|$GERMAN_PARTICIPLE\\S*)",
                "(im|in den) anh(a|ae)ng(en)? (deiner|eurer|ihrer|von dir|von ihnen)",
                "bitte (\\S+ ){0,6}$GERMAN_ATTACH",
                "bitte (sende|send|senden|schicke|schick|schicken) (\\S+ ){0,6}(als|im) anh(a|ae)ng",
                "(kannst|konntest|konnt|konnen|koennen|konnten|koennten) (du|ihr|sie) (\\S+ ){0,6}(als|im) anh(a|ae)ng",
                "(hast|habt|haben sie) (\\S+ ){0,3}vergessen(\\n)? (\\S+ ){0,6}$GERMAN_ATTACH",
            ),
    )

private const val DUTCH_PARTICIPLE = "(bijgevoegde?|bijgesloten)"

internal val dutchAttachments =
    AttachmentPhrases(
        promises =
            listOf(
                "$DUTCH_PARTICIPLE|bijgaande?",
                "(in|zie|als) ((de|deze|een|mijn|onze) )?bijlagen?",
                "bijlagen? (vind|vindt|vinden|bevat|bevatten)",
                "(ik|we|wij) (\\S+ )?voeg(en)? (\\S+ ){1,8}bij$CLAUSE_END",
                "voeg(en)? (ik|we|wij) (\\S+ ){0,8}bij$CLAUSE_END",
                "bij te voegen",
            ),
        lookalikes =
            listOf(
                "(je|jouw|uw|jullie) (laatste )?bijlagen?",
                "(geen|zonder|niet|niets) ((de|een|als|in|bestand|document|meer) )*(bijlagen?|$DUTCH_PARTICIPLE)",
                "(bedankt|dank|dankjewel) (\\S+ )?voor ((de|het|je|uw) )?(bijlagen?|$DUTCH_PARTICIPLE)",
                "(je|jij|u|jullie) (\\S+ ){0,3}$DUTCH_PARTICIPLE (hebt|heb|heeft|hebben)",
                "(heb je|hebt u|heeft u|hebben jullie) (\\S+ ){0,6}$DUTCH_PARTICIPLE",
                "(in )?(de )?bijlagen? (die|van) (je|jij|jou|u|jullie)",
            ),
    )
