package com.otusfoss.mail.core.codes.domain

/** Phrases before a time that say how long something works. */
internal val RUNS_FOR =
    listOf(
        "valid for",
        "only valid for",
        "good for",
        "active for",
        "expires in",
        "will expire in",
        "expires after",
        "expire after",
        "gültig für",
        "läuft in",
        "verfällt in",
        "verfällt nach",
        "valable",
        "valable pendant",
        "valide pendant",
        "expire dans",
        "expirera dans",
        "valido per",
        "scade tra",
        "scade fra",
        "scadrà tra",
        "geldig gedurende",
        "verloopt over",
        "verloopt na",
        "válido durante",
        "válido por",
        "caduca en",
        "expira en",
        "vence en",
        "expira em",
    )

/** Phrases before a time that may as well say when to act, so the sentence has to be about using a code. */
internal val WITHIN =
    listOf("within", "innerhalb von", "in den nächsten", "dans les", "entro", "binnen")

/** Words that may stand between such a phrase and its time: "within the next 10 minutes". */
internal val FILLERS =
    listOf("the", "next", "only", "nur", "noch", "maximal", "another", "pendant", "de", "les", "der", "die")

/** Words that show a sentence says how long something works, which "within" alone does not. */
internal val SAYS_IT_WORKS =
    listOf("valid", "expires?", "expired", "expiry", "works", "gültig", "gilt", "läuft", "verfällt", "valable") +
        listOf("valide", "scade", "scadrà", "valido", "vale", "geldig", "verloopt", "válido", "caduca", "expira")

/** With one of these, "within" speaks of a code that has not come, a wrong one or a new one. */
internal val TROUBLE_WORDS =
    listOf("not", "no", "never", "if", "unless", "new", "request\\p{L}{0,4}", "sent", "arrives?", "wrong") +
        listOf("more than", "receive[ds]?", "get", "nicht", "kein\\p{L}{0,2}", "falls", "wenn", "sofern") +
        listOf("neue[nrsm]?", "anfordern", "angefordert", "gesendet", "ankommt", "eintrifft", "falsche?") +
        listOf("mehr als", "erhalten", "erhältst", "bekommen", "pas", "si", "nouveau", "nouvelle", "demander") +
        listOf("demandé", "envoyé", "arrive", "incorrect", "plus de", "recevez", "reçu", "non", "se") +
        listOf("nuov[oa]", "richiedere", "richiesto", "inviat[oa]", "arriva", "errat[oa]", "più di", "ricevi") +
        listOf("ricevuto", "niet", "geen", "als", "indien", "ontvangt", "ontvangen", "recibes", "receber", "recebe")

/** What has a lifetime of its own, even in a sentence that names a code. */
internal val OWN_LIFETIMES =
    listOf("temporary password", "password reset", "reset", "login", "log-in", "session", "invitation", "invite") +
        listOf("trial", "download", "temporäre[sn]? passwort", "vorläufige[sn]? passwort", "zurücksetzen") +
        listOf("anmeldung", "sitzung", "einladung", "testphase", "herunterladen", "mot de passe temporaire") +
        listOf("mot de passe provisoire", "réinitialisation", "connexion", "essai", "téléchargement") +
        listOf("password temporanea", "password provvisoria", "reimpostazione", "accesso", "sessione") +
        listOf("invito", "prova", "tijdelijk wachtwoord", "sessie", "uitnodiging", "proefperiode") +
        listOf("contraseña temporal", "sesión", "invitación", "prueba", "senha temporária", "sessão", "convite")

/** Names for a code that hold one of those words: "your login code". */
internal val CODE_NAMES =
    listOf("login code", "log-in code", "sign-in code", "reset code", "password reset code", "session code") +
        listOf("invitation code", "invite code", "code de connexion", "code de réinitialisation") +
        listOf("codice di accesso", "codice d'accesso", "codice accesso", "code d'invitation")

/** Words for what has a time of its own in sign-in mail, when the sentence names no code. */
internal val OTHER_THINGS =
    listOf(
        "link",
        "session",
        "sitzung",
        "locked",
        "blocked",
        "gesperrt",
        "bloqué",
        "bloccato",
        "reply",
        "respond",
        "antworten",
        "répondre",
        "risponderemo",
        "delivery",
        "lieferung",
        "livraison",
        "consegna",
        "refund",
        "erstattung",
        "voucher",
        "coupon",
        "gutschein",
        "offer",
        "angebot",
        "offre",
        "offerta",
    )

internal val MINUTE_WORDS = listOf("minutes", "minute", "mins", "min", "minuten", "minuti", "minuto", "minutos")

private val EUROPEAN_HOURS = listOf("heures", "heure", "ora", "ore", "uur", "uren", "horas", "hora")

internal val HOUR_WORDS = listOf("hours", "hour", "hrs", "hr", "h", "stunden", "stunde", "std") + EUROPEAN_HOURS

internal val DAY_WORDS =
    listOf("days", "day", "tage", "tagen", "tag", "jours", "jour", "giorni", "giorno", "dagen", "dag", "dias", "dia")

/** Numbers written as words, as [com.otusfoss.mail.core.text.folded] leaves them, after their value. */
internal val NUMBER_WORDS: Map<String, Int> =
    listOf(
        "1 a an one ein eine einer einem einen eins un une uno una um uma een",
        "2 two zwei deux due dos dois duas twee",
        "3 three drei trois tre tres drie",
        "4 four vier quatre quattro cuatro quatro",
        "5 five funf fuenf cinq cinque cinco vijf",
        "6 six sechs sei seis zes",
        "7 seven sieben sept sette siete sete zeven",
        "8 eight acht huit otto ocho oito",
        "9 nine neun neuf nove nueve negen",
        "10 ten zehn dix dieci diez dez tien",
        "12 twelve zwolf zwoelf douze dodici",
        "15 fifteen funfzehn fuenfzehn quinze quindici quince vijftien",
        "20 twenty zwanzig vingt venti veinte vinte twintig",
        "24 twenty-four vierundzwanzig vingt-quatre ventiquattro",
        "30 thirty dreißig dreissig trente trenta treinta trinta dertig",
        "45 forty-five funfundvierzig quarante-cinq quarantacinque",
        "48 forty-eight achtundvierzig quarante-huit quarantotto",
        "60 sixty sechzig soixante sessanta zestig",
    ).flatMap { row -> row.split(' ').let { words -> words.drop(1).map { it to words.first().toInt() } } }
        .toMap()
