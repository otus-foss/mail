package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

/** A visit read by the shape of its sentence, with words that stand in no list of the finder's. */
class ShapedVisitDatesTest {
    @Test
    fun anyWordsMayStandAroundTheVisit() =
        check(
            tuesday(
                "earmarked",
                "I earmarked your vaccination appointment: Tuesday 26 January 2027 at 9:20.",
                "Event 2027-01-26 09:20",
            ),
            tuesday(
                "pencilled",
                "Good news, Ms Ferri pencilled your boiler appointment for 26 January 2027 at 14:00.",
                "Event 2027-01-26 14:00",
            ),
            tuesday(
                "chimney",
                "Mr Oddie from the guild squeezes your chimney inspection in on 26 January 2027 around 8:00 am.",
                "Event 2027-01-26 08:00",
            ),
            tuesday(
                "Schnupperstunde",
                "Deine Schnupperstunde steigt am Dienstag, 26. Januar 2027 um 17:00 Uhr im Atelier.",
                "Event 2027-01-26 17:00",
            ),
            tuesday(
                "Beratungsgespräch",
                "Ihr Beratungsgespräch bei Frau Amsel: 26. Januar 2027, 10:30 Uhr, Zimmer 4.",
                "Event 2027-01-26 10:30",
            ),
            tuesday(
                "Elternabend",
                "Euer Elternabend geht am 26. Januar 2027 um 19:30 Uhr in der Aula über die Bühne.",
                "Event 2027-01-26 19:30",
            ),
            tuesday(
                "atelier",
                "Votre essayage chez nous tombe le mardi 26 janvier 2027 à 11h15 ; votre rendez-vous dure peu.",
                "Event 2027-01-26 11:15",
            ),
            tuesday(
                "visite",
                "La visite de votre futur appartement est calée le 26 janvier 2027 à 18h.",
                "Event 2027-01-26 18:00",
            ),
            tuesday(
                "lezione",
                "La tua lezione di ceramica con Ivo cade martedì 26 gennaio 2027 alle 18:30.",
                "Event 2027-01-26 18:30",
            ),
            tuesday(
                "controllo",
                "Il suo appuntamento per la caldaia capita il 26 gennaio 2027 alle 9:00.",
                "Event 2027-01-26 09:00",
            ),
        )

    @Test
    fun aVerbThatTakesTheReaderInNamesAVisit() =
        check(
            tuesday(
                "welcoming",
                "We are thrilled to be welcoming you on 26 January 2027 at 3pm.",
                "Event 2027-01-26 15:00",
            ),
            tuesday(
                "begrüssen",
                "Gern dürfen wir Sie am 26. Januar 2027 um 15:00 Uhr bei uns begrüssen.",
                "Event 2027-01-26 15:00",
            ),
            tuesday(
                "Monteur",
                "Am 26. Januar 2027 kommt unser Aufzugmonteur um 07:30 Uhr in Ihr Treppenhaus.",
                "Event 2027-01-26 07:30",
            ),
            tuesday(
                "part of a day",
                "Am Dienstagvormittag, 26. Januar 2027, kommt der Kaminmonteur auch in Ihre Wohnung.",
                "Event 2027-01-26",
            ),
        )

    @Test
    fun aLineThatIsOnlyADayAndTimeBelongsToTheSentenceAbove() =
        check(
            tuesday(
                "English",
                "Your fitting is all arranged.\nTuesday 26 January 2027, 10:40 am.",
                "Event 2027-01-26 10:40",
            ),
            tuesday("German", "Ihr Termin steht!\nam 26. Januar 2027 um 11:00 Uhr", "Event 2027-01-26 11:00"),
            tuesday(
                "French",
                "Votre rendez-vous est fixé.\nle mardi 26 janvier 2027 à 11h30",
                "Event 2027-01-26 11:30",
            ),
            tuesday(
                "Italian",
                "Il tuo appuntamento è fissato.\nil 26 gennaio 2027 alle 16:00",
                "Event 2027-01-26 16:00",
            ),
        )

    @Test
    fun whatSpeaksAgainstItBlocksIt() =
        check(
            tuesday("question", "Would your appointment on 26 January 2027 at 9:00 work?"),
            tuesday("condition", "If the roads allow, your visit is on 26 January 2027 at 9:00."),
            tuesday("called off", "Your class on 26 January 2027 at 9:00 is cancelled."),
            tuesday("offer", "Book your appointment from 26 January 2027 at 9:00."),
            tuesday("limit", "Your table must be claimed by 26 January 2027 at 9:00."),
            tuesday("past", "Your appointment on 26 January 2027 at 9:00 was lovely."),
            tuesday("other purpose", "About your appointment: we will call you on 26 January 2027 at 9:00."),
            tuesday("somebody else", "Mr Brown's interview is on 26 January 2027 at 9:00, not yours."),
            tuesday("mine", "My appointment is on 26 January 2027 at 9:00, so feed your cat."),
            tuesday("parcel", "Your parcel visit is on 26 January 2027 at 9:00."),
            tuesday("angeboten", "Buchen Sie Ihren Termin: freie Plätze am 26. Januar 2027 um 9:00 Uhr."),
            tuesday("salon", "Vos soldes privées : votre visite le 26 janvier 2027 à 9h."),
            tuesday("lista", "Sei in lista d'attesa per la lezione del 26 gennaio 2027 alle 9:00."),
        )

    @Test
    fun aMidiIsAPartOfTheDay() =
        check(tuesday("midi", "Votre visite tombe le jeudi 4 février 2027 à midi.", "Event 2027-02-04"))
}
