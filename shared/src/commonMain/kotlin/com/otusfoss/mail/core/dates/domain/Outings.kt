package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.folded
import com.otusfoss.mail.core.text.foldedRegex

/*
 * An outing of a class, a club or a group: "Maple class goes to the museum on Friday", "Nous partons
 * le mardi 22 juin". The mail has to tell the reader where to be, what to bring or when they are
 * back; without that it is news.
 */

/** The one day of an outing that the mail prepares its reader for, at its hour of setting off. */
internal fun outingDates(
    lines: List<DateLine>,
    context: SourceContext,
): List<Mention> {
    if (context.words.advert || !preparesItsGroup(lines, context)) return emptyList()
    val stated = lines.flatMap { it.outings(context) }
    val first = stated.firstOrNull()?.takeIf { stated.map { mention -> mention.days }.distinct().size == 1 }
    val leaving =
        lines.firstNotNullOfOrNull { it.settingOff() }
            ?: stated.mapNotNull { it.time }.distinctBy { it.start }.singleOrNull()
    return listOfNotNull(first?.let { Mention(DateKind.Event, it.days, leaving, it.words) })
}

/** Whether the mail names who goes, and tells them where to be, what to bring or when they are back. */
private fun preparesItsGroup(
    lines: List<DateLine>,
    context: SourceContext,
): Boolean =
    lines.any { READER_PREPARES.containsMatchIn(it.folded) } &&
        (A_GROUP.containsMatchIn(context.subject.folded()) || lines.any { A_GROUP.containsMatchIn(it.folded) })

/** The days that the outings stated on this line have, unless something speaks against one. */
private fun DateLine.outings(context: SourceContext): List<Mention> =
    dates.indices.filterNot(::crowded).mapNotNull { index ->
        val date = dates[index]
        val around = sentence(date.range)
        val goes = GROUP_GOES.find(folded.substring(around)) ?: return@mapNotNull null
        val time = timeBeside(date, around)?.takeUnless { isOfComingBack(it, around) }
        val cut = around(date, time, around)
        val said = around.first + goes.range.first..around.first + goes.range.last
        val cue = Cue(DateKind.Event, said, time = time?.value)
        mention(date, cue, cue.range.first > date.range.first, context)?.takeUnless {
            speaksAgainst(cut) || isSomebodyElses(cut.all, text.substring(around))
        }
    }

/** "…and returns at 15:30", "ist um 16 Uhr zurück": the hour of coming back, which is no start. */
private fun DateLine.isOfComingBack(
    time: VisitTime,
    around: IntRange,
): Boolean =
    COMING_BACK.containsMatchIn(folded.substring(minOf(around.first, time.from), time.from)) ||
        BACK_BEHIND.matchesAt(folded, time.value.end)

private val COMING_BACK =
    foldedRegex(
        """(?<![\p{L}])(?:back|return(?:s|ing)?|zurück\p{L}{0,8}|rückkehr|retour|rentr\p{L}{0,4}|""" +
            """revien\p{L}{0,4}|rientr\p{L}{0,4}|ritorn\p{L}{0,4}|torn(?:a|ano|iamo|eremo))(?![\p{L}])""",
    )

private val BACK_BEHIND = foldedRegex("""(?: uhr)?(?: wieder)? (?:zurück|back)(?![\p{L}])""")

/** "Besammlung ist um 08.05 Uhr", "We leave at 9": the hour to be there, in a sentence of its own. */
private fun DateLine.settingOff(): EventTime? = SETS_OFF.find(folded)?.let { timeAfter(it.range.last, labelled = true) }

private val SETS_OFF =
    foldedRegex(
        """(?<![\p{L}])(?:we (?:leave|set off|depart)|leaving|départ|partenza|si parte|ritrovo|treffpunkt|""" +
            """besammlung|abfahrt|rendez-vous|meet(?:ing)? at|(?:be|are|is) (?:at|in) [^.!?\d]{0,30}?by)""" +
            """(?![\p{L}])[^.!?\d]{0,40}?(?<![\p{L}])(?:at|um|à|a|alle|by|um etwa)? ?(?=\d)""",
    )

/** Who goes out together, or what such a day is called. */
private val A_GROUP =
    foldedRegex(
        """(?<![\p{L}])(?:class|\p{L}{0,10}klasse|classe|year \d{1,2}|under-?\d{1,2}s?|pfadi|scouts?|cubs|""" +
            """brownies|\p{L}{0,10}gruppe|gruppo|groupe|club|verein|team|squad|équipe|squadra|kinder|children|""" +
            """enfants|bambini|ragazzi|cp|ce[12]|cm[12]|\d[a-e]|\p{L}{0,10}lager|\p{L}{0,10}ausflug|trip|""" +
            """outing|excursion|sortie|gita|uscita|schulreise|camp)(?![\p{L}])""",
    )

/** A group that goes, plays or meets, or a trip that takes place. */
private val GROUP_GOES =
    foldedRegex(
        """(?<![\p{L}])(?:(?:class|klasse|classe|year \d{1,2}|under-?\d{1,2}s?|pfadi|scouts?|cubs|brownies|""" +
            """hortgruppe|gruppo scout|quarta|terza|seconda|prima [a-d]|(?:unsere|our|notre|la nostra|il nostro) """ +
            """(?:\p{L}{0,10}gruppe|\p{L}{0,10}riege|mannschaft|group|team|squad|groupe|équipe|gruppo|squadra))""" +
            """(?![\p{L}])[^.!?]{0,40}?(?<![\p{L}])""" +
            """(?:goes|go|visits?|plays? away|(?:is|are) off to|fährt|geht|gehen|trifft sich|va|vanno|part|""" +
            """partent|parte)|(?:fährt|fahren|geht|gehen) (?:die|unsere) """ +
            """(?:\p{L}{0,8}klasse|\p{L}{0,8}gruppe|pfadi)|""" +
            """(?:we(?:'re| are) going|wir fahren|wir gehen|nous partons|nous allons|on part|""" +
            """andiamo|partiamo)|(?:\p{L}{0,8}trip|outing|excursion|\p{L}{0,8}ausflug|\p{L}{0,8}lager|""" +
            """schulreise|sortie(?: \p{L}{1,14})?|gita|uscita)(?![\p{L}])[^.!?]{0,30}?(?<![\p{L}])""" +
            """(?:is|are|on|ist|findet|am|a lieu|est|le|è|sarà|si terrà))(?![\p{L}])""",
    )

/** What a mail says to whoever goes: where to be, what to bring, or when they are back. */
private val READER_PREPARES =
    foldedRegex(
        """(?<![\p{L}])(?:please (?:bring|pack|be|make sure|wear|send)|(?:should|need to) be (?:at|in)|""" +
            """packed lunch|meet (?:at|in|outside)|(?:will be |be )?back (?:at|by|in time)|children (?:need|""" +
            """should)|in wellies|bring (?:a|your|shin|wellies)|treffpunkt|besammlung|mitnehmen|mitgeben|""" +
            """mitbringen|einpacken|zieht [^.!?]{0,30}?an|(?:sind|seid) [^.!?]{0,30}?zurück|denken sie an|""" +
            """bitte denken|merci de (?:prévoir|apporter)|prévoyez|n'oubliez pas|habillez|rendez-vous à|""" +
            """retour (?:vers|à|prévu)|de retour (?:pour|vers|à)|il faut (?:un|une|des)|départ de|ritrovo|""" +
            """portare|portate|servono|serve (?:il|un|la)|rientro)""" +
            """(?![\p{L}])""",
    )
