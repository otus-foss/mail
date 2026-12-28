package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.SAME_SENTENCE
import com.otusfoss.mail.core.text.foldedRegex

/*
 * Somebody of the sender's comes to the reader, read by its parts: who comes, the coming, and where
 * to. Or the sender comes to do a job, which the job's "it" shows.
 */

/** "Our contractor Safehaven", "Unser Kollege Herr Sahin", "il nostro tecnico Samuele". */
private const val PERSON =
    """(?:our|unser\p{L}{0,2}|notre|il nostro|la nostra) \p{L}{2,20}""" +
        """(?:,? (?:(?:la|il) )?(?:herr|frau|mr|mrs|ms|monsieur|madame|mme|sig|signor[ae]?)\.? \p{L}{2,20}""" +
        """(?: \p{L}{2,20})?,?""" +
        """| \p{L}{2,20})?"""

private const val COMES =
    """(?:(?:will|'ll) (?:be )?\p{L}{2,12}|is coming|kommt|(?:re)?passera|viendra|interviendra|verra|sara)"""

/** "Vengo a sapere" is news and no visit. */
internal const val IT_SENDER_COMES =
    """(?:vengo(?! a sapere)|veniamo(?! a sapere)|verrò|verremo|passo|passiamo|passerò|passeremo)"""

/** "Wir kommen", "we'll come": the sender, who needs no name. "We'll come back to you" is an answer. */
private const val SENDER_COMES =
    """(?:(?:wir|ich) kommen?|(?:komme|kommen) (?:wir|ich)|(?:i|we)(?:'ll| will) (?:come|be coming)(?! back)|""" +
        """(?:i'm|we're|i am|we are) coming(?! back)|""" +
        """nous venons(?! d(?:e(?![\p{L}])|'))|$IT_SENDER_COMES)"""

/**
 * "Wir kommen zu euch: am 12. Februar in Bern" and "zu euch nach Fahrdorf" call the whole town, "to you for
 * advice" asks, and "i documenti da lei firmati" are what the reader signed.
 */
private const val TO_THE_READER =
    """(?:(?:round )?to you(?![\p{L}]| ?:| for (?:some |your )?(?:advice|help|support|ideas|feedback))|""" +
        """zu (?:ihnen|dir|euch)(?! zurück| ?:| nach (?!hause))|bei (?:ihnen|dir|euch)|""" +
        """chez (?:vous|toi)|""" +
        """da (?:lei|te|voi)(?! (?!sabato|subito)\p{L}{2,12}(?:[aiu]t|[eo]ss|ett|st|rt)[oaie](?![\p{L}]))|""" +
        """in your (?:flat|apartment|home|house)|(?:at|to) your (?:flat|home|house|property|address|premises)|""" +
        """in (?:ihrer|deiner) wohnung|dans votre (?:appartement|logement|maison)|à votre domicile|""" +
        """nel suo appartamento|a casa (?:sua|tua|vostra))"""

/** Work that only somebody at the reader's place can do. */
private const val HANDS_ON_VERBS = "fit|install|mount|repair|fix|replace|service|tune"

/** What somebody comes to do to the reader's things. Checking them alone may be done anywhere. */
internal const val JOB_VERBS = "$HANDS_ON_VERBS|check"

private val SENT_TO_THE_READER =
    foldedRegex(
        """(?<![\p{L}])(?:$PERSON $COMES|$SENDER_COMES)(?![\p{L}])$SAME_SENTENCE{0,140}?(?<![\p{L}])$TO_THE_READER""",
    )

/** "Vengo io a montarla", "je viendrai l'installer", "I'll come and fit it". */
private val COMING_TO_DO_IT =
    foldedRegex(
        """(?<![\p{L}])(?:(?:vengo|veniamo|passo|passiamo|passeremo)(?: io| noi)? a \p{L}{3,12}""" +
            """(?:arla|arlo|arli|arle|erla|erlo|irla|irlo)|""" +
            """$IT_SENDER_COMES a (?:montare|installare|""" +
            """riparare|sostituire|controllare|consegnare|fare) (?:il|la|le|i|gli|lo|l'\p{L}{2,20})|""" +
            """(?:i|we)(?:'ll| will) come (?:round|over|by)(?![\p{L}])|""" +
            """(?:(?:wir|ich) kommen?|(?:komme|kommen) (?:wir|ich))$SAME_SENTENCE{0,70}?,? um """ +
            """$SAME_SENTENCE{0,40}? zu (?:montieren|installieren|reparieren|ersetzen|prüfen|warten)|""" +
            """(?:je passe|nous passons|nous passerons|je passerai) (?:poser|installer|monter|réparer|remplacer) """ +
            """(?:le|la|les|vos|votre)|""" +
            """(?:je viendrai|je passerai|je viens|nous viendrons|nous passerons) (?:l'|le |la |les )""" +
            """(?:installer|monter|poser|réparer|changer|remplacer|vérifier|régler)|""" +
            """(?:i|we)(?:'ll| will) come (?:and|to) (?:$JOB_VERBS) """ +
            """(?:it|them|the)|""" +
            """(?:wir|ich) (?:montiere|installiere|repariere|tausche|ersetze|warte)n? """ +
            """(?:ihre?n?|deine?n?|eure?n?)|""" +
            """we(?:'ll| will) (?:$HANDS_ON_VERBS) your|""" +
            """nous (?:installerons|poserons|remplacerons|réparerons|monterons) (?:votre|vos)|""" +
            """(?:montiamo|installiamo|sostituiamo|ripariamo) (?:il suo|la sua|il tuo|la tua|il vostro|la vostra)|""" +
            """(?:ich komme|wir kommen)$SAME_SENTENCE{0,60}? und """ +
            """(?:montiere|repariere|installiere|tausche|wechsle|prüfe)\p{L}{0,2}""" +
            """)(?![\p{L}])""",
    )

/** Where [said] sends somebody of the sender's to the reader. */
internal fun sentToTheReader(said: String): IntRange? = SENT_TO_THE_READER.find(said)?.range

/** Where [said] has the sender come to do a job. */
internal fun comingToDoIt(said: String): IntRange? = COMING_TO_DO_IT.find(said)?.range

/** Whether [said] has somebody on the way to the reader, so "the new pane" sells nothing. */
internal fun isOnTheWayToTheReader(said: String): Boolean = sentToTheReader(said) != null || comingToDoIt(said) != null
