package com.otusfoss.mail.feature.read.domain

import com.otusfoss.mail.core.text.folded
import kotlinx.coroutines.yield

internal suspend fun HighlightBody.phrases(input: HighlightText): List<Phrase> {
    val values = input.sentences.map { text.substring(it.start, it.endExclusive).folded() }
    if (values.any { WITHDRAWAL.containsMatchIn(it) }) return emptyList()
    val lastRevision = values.indexOfLast { REVISES.containsMatchIn(it) }
    return input.sentences.mapIndexedNotNull { index, range ->
        if (index % 16 == 0) yield()
        val value = values[index]
        if (index < lastRevision || !value.usable()) return@mapIndexedNotNull null
        val words = text.substring(range.start, range.endExclusive).wordCount()
        if (words !in 2..40) return@mapIndexedNotNull null
        val before = values.getOrNull(index - 1)
        val after = values.getOrNull(index + 1)
        if (before != null && before.incomplete()) return@mapIndexedNotNull null
        if (after != null && QUALIFIES.containsMatchIn(after)) return@mapIndexedNotNull null
        if (BOILERPLATE.containsMatchIn(value) || value.incomplete()) return@mapIndexedNotNull null
        val standalone = text.isOwnLine(range)
        val signals = value.signals(words, emphasis.any(range::overlaps), standalone)
        text.detail(Phrase(range, words, signals))
    }
}

private fun String.isOwnLine(range: HighlightRange): Boolean {
    for (index in range.endExclusive until length) {
        if (this[index] == '\n') break
        if (!this[index].isWhitespace()) return false
    }
    // A bullet or leading emoji belongs to the line even when it is outside the highlight.
    for (index in range.start - 1 downTo 0) {
        if (this[index] == '\n') break
        if (this[index].isLetterOrDigit()) return false
    }
    return true
}

private fun String.incomplete(): Boolean = CONTINUES.containsMatchIn(this) && !GREETING.matches(this)

private fun String.usable(): Boolean =
    length <= 380 && none { it == '@' || it in '\u202A'..'\u202E' || it in '\u2066'..'\u2069' } &&
        !contains("://") && !contains("www.", ignoreCase = true) &&
        first().category !in ATTACHED && first() != '\u200D' && last() != '\u200D' &&
        first().code !in 0xFE00..0xFE0F && last() !in ",:;-/"

internal fun String.signals(
    words: Int,
    emphasized: Boolean,
    standalone: Boolean,
): IntArray {
    val actionAt = ACTION.find(this)?.range?.first
    val action = actionAt != null
    val date = DEADLINE.containsMatchIn(this)
    val change = CHANGE.containsMatchIn(this)
    val condition = CONDITION.containsMatchIn(this)
    val negated = NEGATED.containsMatchIn(this)
    val number = any { it.isDigit() }
    val request = REQUEST.containsMatchIn(this)
    val schedule = SCHEDULE.containsMatchIn(this) || bookingTime() != null
    val clock = CLOCK.containsMatchIn(this)
    val payment = MONEY.containsMatchIn(this) || any { it in "£$€" }
    val command = IMPERATIVE.containsMatchIn(this)
    val startsCondition = CONDITION.matchesAt(this, 0)
    val obligation = MUST.containsMatchIn(this)
    return intArrayOf(
        action.bit(),
        date.bit(),
        change.bit(),
        condition.bit(),
        negated.bit(),
        number.bit(),
        request.bit(),
        endsWith('?').bit(),
        emphasized.bit(),
        (words <= 4).bit(),
        (words >= 18).bit(),
        (action && date).bit(),
        (change && (date || number)).bit(),
        (negated && action).bit(),
        (condition && action).bit(),
        (request && action).bit(),
        STATUS.containsMatchIn(this).bit(),
        (actionAt == 0).bit(),
        (request && date).bit(),
        (request && endsWith('?')).bit(),
        (number && date && !action && !change).bit(),
        (action && words <= 12).bit(),
        clock.bit(),
        (clock && schedule).bit(),
        (payment && number).bit(),
        (payment && STATUS.containsMatchIn(this)).bit(),
        (change && schedule).bit(),
        (condition && (action || request)).bit(),
        (negated && (action || request)).bit(),
        REQUEST.matchesAt(this, 0).bit(),
        (schedule && date).bit(),
        (schedule && number).bit(),
        (DIRECT.containsMatchIn(this) && action).bit(),
        (action && words <= 12 && actionAt == 0).bit(),
        (obligation && (action || date)).bit(),
        (change && words <= 15).bit(),
        (request && words in 18..30).bit(),
        (condition && words in 18..30).bit(),
        standalone.bit(),
        (standalone && words in 4..16).bit(),
        (standalone && (request || change || date || action)).bit(),
        command.bit(),
        (command && words <= 14).bit(),
        (request && words <= 14).bit(),
        startsCondition.bit(),
        (startsCondition && contains(',')).bit(),
        (negated && NEGATED.matchesAt(this, 0)).bit(),
        obligation.bit(),
        (endsWith('?') && words in 3..14).bit(),
        (number && words in 4..12).bit(),
    )
}

private fun Boolean.bit(): Int = if (this) 1 else 0

private val ATTACHED =
    setOf(CharCategory.NON_SPACING_MARK, CharCategory.COMBINING_SPACING_MARK, CharCategory.ENCLOSING_MARK)

// Group by initial once. A pipe separates complete alternatives, never branches inside a cue.
private fun cue(vararg groups: String): Regex {
    val terms = groups.flatMap { it.split('|') }
    val branches =
        terms.groupBy { it.first() }.map { (letter, words) ->
            when {
                words.size == 1 || letter !in 'a'..'z' -> words.joinToString("|")
                else -> letter + "(?:" + words.joinToString("|") { it.drop(1) } + ")"
            }
        }
    return Regex("""\b(?:""" + branches.joinToString("|") + """)\b""")
}

private val REQUEST =
    cue(
        "please|kindly|can you|could you|would you|you must|you need to|we need you to|i need|we need|could i ask you|do not|don't",
        "bitte|kannst du|konntest du|konnen sie|mussen sie|du musst|schickst du|wurdest du|durfte ich|wir bitten",
        "merci de|veuillez|pourriez-vous|peux-tu|pouvez-vous|tu dois|il faut|tu peux",
        "per favore|potresti|ti chiedo|devi|ti prego|puoi|mi serve|si prega",
    )

private val SCHEDULE =
    cue(
        "starts?|begins?|meet(?:ing)?|appointment|departure|arrival|flight|train|boarding|pickup|check-in|delivery",
        "treffen|termin|beginn(?:t)?|start(?:et)?|abflug|abfahrt|ankunft|abholung|lieferung|fahrt|flug|zug",
        "commence|debut|rendez-vous|depart|arrivee|livraison|vol|embarquement|seance|reunion|horaire",
        "inizia|inizio|incontro|appuntamento|partenza|arrivo|imbarco|consegna|ritiro|volo|treno|riunione",
    )
private val MONEY =
    cue(
        "eur|gbp|usd|chf|dollars?|euros?|paid|refund(?:ed)?|payment|balance|betrag|erstatt\\w*|solde|paiement|rembours\\w*|rimborso|saldo|pagamento",
    )
private val CLOCK = Regex("""\b(?:[01]?\d|2[0-3])(?:[.:h][0-5]\d|\s*(?:uhr|h|am|pm))\b""")
private val DIRECT = cue("you|your|dir|dich|dein|sie|ihnen|du|ihr|vous|votre|tu|ton|toi|ti|tuo|vostro")
private val MUST =
    cue(
        "must|need to|required|has to|due by|muss|musst|mussen|sollst|sollen|faut|dois|doit|devez|obligatoire|devi|deve|devono|obbligatorio",
    )

private val IMPERATIVE =
    Regex(
        """^(?:(?:ne|non|bitte|merci de|please) )?(?:[a-z]{3,18}(?:ez|ate|ete|ite)|""" +
            """fais|faites|prends|prenez|mets|garde|gib|nimm|ruf|lass|hol|geh|komm|halt|""" +
            """tieni|lascia|metti|fammi|porta|vai|fai|take|ask|keep|let|make|give|set)\b""",
    )

private val ACTION =
    cue(
        "send|return|submit|confirm|accept|approve|upload|pay|sign|publish|reply|call|bring|renew|cancel|book|collect|deliver|present|provide|print|respond|report|file",
        "transfer|pick up|drop off|reserve|contact|fill|enter|notify|take|save|check|review|share|forward|attach|complete|keep|register|choose|use|wait|remove|release|leave|avoid",
        "schick|schicke|schicken|schickst|senden|bestatigen|zahlen|bezahlen|unterschreiben|uberweisen|anrufen|prufen|teilen",
        "hol|hole|holt|bring|bringt|gebt|stell|lege|legt|fahr|tragt|ruf|lasst|entferne|bringen|mitbringen|mitnehmen|abgeben|gib|nimm|abholen|ausfullen|tragt|tragen|geben|anmelden|antworten|einreichen|absagen|schliessen|zuruckschicken",
        "envoyer|envoyez|envoye|renvoyez|retournez|confirmer|confirmez|signer|signez|payer|payez|regler|repondre",
        "reservez|deposez|garde|gardez|appelez|appelle|reponds|presente|publiez|apporter|apportez|appelez|presentez|evitez|mets|remplir|joindre|valider|transmettre|renvoyer|publie|doit|devez|veiller|pensez",
        "invia(?:re)?|manda(?:re)?|conferma(?:re)?|firma(?:re)?|paga(?:re)?|porta(?:re)?|rispondi|consegna",
        "ritira|lascia|mandami|inviami|porta|contatta|scegli|prenota|carica|verifica|compila|restituisci|presenta|annulla|chiama|ricorda|avvisami|chiudi|restituire",
    )

private val DEADLINE =
    cue(
        "before|until|deadline|due|expires?|tomorrow|today|tonight|noon|monday|tuesday|wednesday|thursday|friday|saturday|sunday",
        "bis|spatestens|frist|fallig|heute|morgen|montag|dienstag|mittwoch|donnerstag|freitag|samstag|sonntag|uhr",
        "avant|jusqu'a|echeance|au plus tard|demain|lundi|mardi|mercredi|jeudi|vendredi|samedi|dimanche",
        "entro|scadenza|domani|oggi|stasera|lunedi|martedi|mercoledi|giovedi|venerdi|sabato|domenica",
        "by [0-9]|by the end|by next|by noon|by midnight|[0-9]{1,2}[:h][0-9]{2}|[0-9]{1,2} [a-z]{3,9} [0-9]{4}",
    )

private val CHANGE =
    cue(
        "cancelled|canceled|moved|rescheduled|revised|postponed|correction|instead|no longer|changed|delayed|now|replaced",
        "verschoben|abgesagt|fallt aus|storniert|geandert|verlegt|statt|gilt neu|korrigiert|entfallt|verspatung",
        "annulee?s?|reporte[es]*|decale[es]*|remplace[es]*|au lieu de|desormais|modifie[es]*|rectificatif",
        "annullat[oaie]|cancellat[oaie]|spostat[oaie]|rinviat[oaie]|invece|posticipat[oaie]|cambiat[oaie]|ritardo",
    )

private val STATUS =
    cue(
        "approved|declined|rejected|confirmed|closed|opens|closes|refund|ready|cancelled|failed|refunded|will take place",
        "bestatigt|abgelehnt|genehmigt|geschlossen|geoffnet|bereit|stattfinden|findet|reserviert|erstattet",
        "confirmee?|refusee?|acceptee?|aura lieu|fermee?|ouvert|remboursement|valable",
        "confermat[oa]|approvat[oa]|respint[oa]|chius[oa]|apert[oa]|si terra|si tiene|rimborso|pront[oa]|si chiudono|e previsto",
    )

private val CONDITION =
    cue("if|unless|except|provided|only when|wenn|falls|sofern|erst wenn|sauf|si|a condition|se|solo se|a meno che")

private val NEGATED = cue("not|never|don't|no|nicht|nie|kein[e]?|pas|jamais|ne|non|mai|senza")

private val CONTINUES = Regex("""(?:\b(?:if|unless|except|wenn|falls|sauf|si|se|but|aber|mais|ma)|[,;:])\s*$""")
private val GREETING =
    Regex("""(?:hi|hello|dear|hallo|guten tag|liebe[r]?|bonjour|salut|ciao|buongiorno|gentile)\b[^,.!?]{0,48},""")
private val WITHDRAWAL =
    cue(
        "ignore my|ignore the|ignore that|ignore this|disregard|no need to|no longer needed|never mind|already handled|saves you",
        "cancel that|wrong date|not confirmed|still unclear|no action (?:is )?needed|i took care of|not yet final",
        "ignorieren|vergiss|hat sich erledigt|nicht mehr notig|noch unklar|bisherige|veraltet|keine aktion erforderlich",
        "ne tiens pas compte|ne tenez pas compte|pas besoin|je ne sais (?:toujours )?pas|sans suite|deja regle",
        "non serve piu|non occorre|ignora|non e necessario|gia risolto|data da confermare|ancora incerto",
    )

private val QUALIFIES =
    Regex(
        """^(?:only |except|unless|but |however|provided |if |otherwise|not |nur |ausser|außer|falls |wenn |""" +
            """aber |sofern |sauf|mais |si |uniquement |solo |se |tranne |ma |a meno che|sinon )""",
    )

private val REVISES =
    Regex(
        """^(?:actually|correction|instead|unless|except|but |however|only if|ignore|disregard|that was|""" +
            """korrektur|stattdessen|aber |nur wenn|sauf|rectificatif|mais |invece|rettifica|ma |solo se)""",
    )

private val BOILERPLATE =
    cue(
        "please allow|please keep a copy|replies to this|antworten auf diese|unsubscribe|discount|shop now|offer ends|sale ends|promo code|limited time|no action required|privacy policy",
        "as an example|for example|sample timetable|sample itinerary|for illustration|illustrative purposes",
        "zum beispiel|beispielhaft|aus dem kopf streichen|als beispiel|par exemple|a titre d.exemple|ad esempio|per esempio",
        "abmelden|rabatt|jetzt kaufen|impressum|desabonner|offre speciale|se desinscrire|sconto|acquista ora",
    )
