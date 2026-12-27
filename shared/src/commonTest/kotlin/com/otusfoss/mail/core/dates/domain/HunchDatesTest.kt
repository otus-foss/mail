package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MessageFolder
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * A date shows when something says what it is for, its day reads one way and nothing leaves open
 * whether it still holds. Every mail arrives on Wednesday 20 January 2027.
 */
class HunchDatesTest {
    @Test
    fun aBillThatSaysWhatItsDayIsFor() {
        verify(
            shows(
                "Due 2027-01-29",
                "Your electricity bill is attached. Please pay CHF 84.20 by 29 January 2027. We redesigned our bills.",
                "Could you send me the signed form by Friday 29 January? The printer is acting up again on our end.",
                "Please pay by 29 January 2027. We may change our logo next year.",
            ),
            shows("Due 2027-02-04", "Invoice 2041\nAmount: £120.00\nDue date: 4 February 2027\nThe dog says hello."),
            shows("Due 2027-02-10", "Die Rechnung über CHF 230.00 ist zahlbar bis 10.02.2027. Ein gutes neues Jahr!"),
            shows("Due 2027-02-12", "Bitte reichen Sie das unterschriebene Formular bis zum 12. Februar 2027 ein."),
            shows("Due 2027-02-08", "Merci de régler la facture de 45 € avant le 8 février 2027. Belle semaine !"),
            shows("Due 2027-02-15", "Facture n° 88\nDate limite de paiement : 15/02/2027"),
            shows(
                "Due 2027-02-10",
                "La fattura di 60 euro va pagata entro il 10 febbraio 2027. Grazie per la fiducia.",
            ),
        )
    }

    @Test
    fun aVisitThatSaysWhatItsDayIsFor() {
        verify(
            shows(
                "Event 2027-01-28 14:30",
                "Your appointment is on Thursday 28 January at 14:30. The car park is being repainted this spring.",
                "Your appointment is on 28 January at 14:30. We might move our reception desk this week.",
                "Your appointment is on 28 January at 14:30. If you might be late, please call us.",
                "Your appointment is on 28 January at 14:30. You may need to reschedule if you have a fever.",
            ),
            shows("Event 2027-01-26 09:00", "See you on Tuesday 26 January at 9am for your check-up."),
            shows(
                "Event 2027-01-29 19:00",
                "Come for dinner at ours on Friday 29 January at 7pm. I am trying a risotto.",
            ),
            shows("Event 2027-02-05 19:30", "Your table for two is booked for 5 February at 19:30. Our menu is new."),
            shows("Event 2027-02-05 07:05", "Your flight is on 5 February 2027 at 07:05. Security may be busy."),
            shows(
                "Event 2027-02-12",
                "Your booking is confirmed. Check-in: 12 February 2027. The sauna may be closed.",
            ),
            shows(
                "Event 2027-01-25 08:15",
                "Ihr Zahnarzttermin ist am Montag, 25. Januar um 8:15 Uhr. Der Lift streikt.",
            ),
            shows("Event 2027-01-29 18:00", "Wir sehen uns am Freitag, 29. Januar um 18 Uhr zum Elternabend."),
            shows(
                "Event 2027-01-28 10:30",
                "Votre rendez-vous est fixé au jeudi 28 janvier à 10h30. La salle a changé.",
            ),
            shows("Event 2027-01-30 19:00", "On vous attend samedi 30 janvier à 19h pour le dîner, venez comme ça."),
            shows("Event 2027-01-28 15:00", "Il suo appuntamento è fissato per giovedì 28 gennaio alle 15:00."),
            shows("Event 2027-01-30 20:00", "Vi aspettiamo a cena sabato 30 gennaio alle 20."),
        )
    }

    @Test
    fun aPlanThatSaysWhatItsDayIsFor() {
        verify(
            shows("Renewal 2027-02-04", "Your Premium plan renews on 4 February 2027 for $9.99. We added dark mode."),
            shows("Renewal 2027-02-12", "Your subscription will automatically renew on 12 February 2027."),
            shows("Renewal 2027-02-05", "Dein Abo verlängert sich am 5. Februar 2027 automatisch."),
            shows("Renewal 2027-02-03", "Votre abonnement sera renouvelé le 3 février 2027."),
            shows("Renewal 2027-02-06", "Il tuo abbonamento si rinnova il 6 febbraio 2027."),
            shows("TrialEnd 2027-01-29", "Your free trial ends on 29 January. We hope you like the new editor."),
            shows("TrialEnd 2027-02-03", "Your 14-day trial expires on 3 February 2027."),
            shows("TrialEnd 2027-01-31", "Deine Testphase endet am 31. Januar 2027. Viel Spass beim Ausprobieren!"),
            shows("TrialEnd 2027-01-30", "Votre essai gratuit se termine le 30 janvier 2027."),
            shows("TrialEnd 2027-01-27", "La tua prova gratuita termina il 27 gennaio 2027."),
        )
    }

    @Test
    fun aDayNothingSpeaksFor() =
        verify(
            none(
                "The new wing of the museum opens on 29 January.",
                "Prices go up on 1 February 2027.",
                "Our office moves to Kramgasse 5 on 1 February.",
                "The photos from the weekend are up. The elections are on 14 February 2027.",
                "Ab dem 1. Februar 2027 gelten unsere neuen Geschäftsbedingungen.",
                "La nouvelle piscine municipale ouvre le 6 février 2027.",
                "Il 14 febbraio 2027 ricorre l'anniversario della fondazione del club.",
                "Statement date: 29 January 2027",
            ),
        )

    @Test
    fun aDayThatReadsTwoWays() =
        verify(
            none(
                "Please pay the invoice by 10/12/2027.",
                "Your subscription renews on 3/4/2027.",
                "Zahlbar bis 29.01.2027. Bitte überweisen Sie den Betrag bis spätestens 5. Februar 2027.",
                "Your appointment is on 28 January at 3pm. Your appointment is on 29 January at 3pm.",
                "Votre rendez-vous est le 28 janvier à 10h. Votre rendez-vous est le 29 janvier à 10h.",
                "La fattura scade il 10 febbraio. Si prega di pagare entro il 20 febbraio.",
                "Please pay by Thursday 29 January.",
            ),
        )

    @Test
    fun aDayTheSameMailLeavesOpen() =
        verify(
            none(
                "Your appointment is on Thursday 28 January at 14:30, but we might have to move it.",
                "We have you down for Thursday 28 January at 10. I'm not sure that still works, the roof leaks.",
                "Your booking is for 5 February at 19:30. There may be a delay with your booking, we will tell you.",
                "Ihr Termin ist am 28. Januar um 14 Uhr. Eventuell müssen wir ihn verschieben.",
                "Votre rendez-vous est le 28 janvier à 10h. Nous devrons peut-être le reporter.",
                "Il suo appuntamento è il 28 gennaio alle 15. Forse dovremo spostarlo.",
                "Please pay by 29 January. We are checking this invoice, the amount may be wrong, so please wait.",
                "Your plan renews on 4 February. You cancelled your subscription yesterday.",
                "Your free trial ends on 29 January. We are extending all trials and will send the new date.",
                "Your payment is due on 29 January. The due date is being changed, a corrected invoice follows.",
                "Die Rechnung ist am 5. Februar 2027 fällig. Sie ist fehlerhaft, Sie erhalten eine neue.",
            ),
        )

    @Test
    fun aVisitANewerMailKeeps() {
        verify(
            stays(
                "Event 2027-01-28 14:30",
                "Your appointment is on Thursday 28 January at 14:30.",
                "Yes, Thursday still works for us.",
                "Our new opening hours start in March. The front desk is now on the second floor.",
                "Just to say the time stays the same, nothing changes for Thursday.",
                "There may be a delay with your parcel.",
                "If you need to move Thursday, just give us a ring.",
                "You can reschedule online up to 24 hours before.",
                "We might move our reception desk this week.",
                "I'm not sure the car park will be open, so allow a few minutes.",
                "You could also reschedule your appointment online.",
                "Occasionally we might have to move appointments at short notice.",
                "We may record calls for training purposes.",
                "We might be running a few minutes late on busy days.",
                "We may ask you to move your car during the session.",
                "We might be out of coffee on Thursday, bring your own.",
                "We may move to a new building next year.",
                "Events may be cancelled in bad weather.",
            ),
            stays(
                "Event 2027-01-28 14:00",
                "Ihr Termin ist am 28. Januar um 14 Uhr.",
                "Donnerstag passt weiterhin, wir freuen uns auf Sie.",
                "Unsere Praxis hat eine neue Telefonnummer.",
                "Falls Sie den Termin verschieben müssen, rufen Sie uns an.",
            ),
            stays(
                "Event 2027-01-28 10:30",
                "Votre rendez-vous est fixé au jeudi 28 janvier à 10h30.",
                "Jeudi me convient toujours, à bientôt.",
                "Si vous devez déplacer votre rendez-vous, appelez-nous.",
            ),
            stays(
                "Event 2027-01-28 15:00",
                "Il suo appuntamento è fissato per giovedì 28 gennaio alle 15:00.",
                "Confermo, giovedì va benissimo.",
                "Se deve spostare l'appuntamento, ci chiami.",
            ),
        )
    }

    @Test
    fun aBillOrPlanANewerMailKeeps() {
        verify(
            stays(
                "Due 2027-01-29",
                "Please pay CHF 84.20 by 29 January.",
                "We might move to paperless invoices next year.",
                "Nel frattempo abbiamo aggiornato il nostro sito.",
            ),
            stays(
                "Renewal 2027-02-04",
                "Your plan renews on 4 February.",
                "We may add a family plan later this year.",
                "Our terms may change from time to time.",
            ),
            shows(
                "Due 2027-01-29",
                "Please pay by 29 January. If any amount on the invoice is wrong, tell us.",
                "Please pay by 29 January. Your new bill is on its way.",
            ),
        )
    }

    @Test
    fun aVisitANewerMailLeavesOpen() {
        verify(
            goes(
                "Your appointment is on Thursday 28 January at 14:30.",
                "We might have to move Thursday, I'll let you know.",
                "I'm not sure Thursday still works.",
                "I may not make it on Thursday.",
                "Something has come up, can we find another time?",
                "Thursday is looking doubtful on our side.",
                "We may need to reschedule your appointment.",
                "Our dentist might be away on Thursday, we will confirm tomorrow.",
                "Unfortunately the clinic has to cancel Thursday.",
            ),
            goes("Your table is booked for 5 February at 19:30.", "There may be a delay with your booking."),
            goes(
                "Ihr Termin ist am 28. Januar um 14 Uhr.",
                "Ich weiss noch nicht, ob es am Donnerstag klappt.",
                "Möglicherweise müssen wir den Termin verschieben.",
            ),
            goes(
                "Votre rendez-vous est fixé au jeudi 28 janvier à 10h30.",
                "Il se peut que nous devions reporter votre rendez-vous.",
                "Je ne suis pas sûr que jeudi soit encore possible.",
            ),
            goes(
                "Il suo appuntamento è fissato per giovedì 28 gennaio alle 15:00.",
                "Forse dobbiamo spostare l'appuntamento di giovedì.",
                "Non sono sicuro che giovedì vada ancora bene.",
            ),
        )
    }

    @Test
    fun aBillOrPlanANewerMailLeavesOpen() {
        verify(
            goes("Please pay CHF 84.20 by 29 January.", "Please don't pay yet, we are checking the invoice."),
            goes("Your plan renews on 4 February.", "We are reviewing your renewal, the date may change."),
            goes("Your free trial ends on 29 January.", "Your trial has been cancelled."),
        )
    }

    private class Conversation(
        val mails: List<String>,
        val expected: String,
    )

    private fun shows(
        expected: String,
        vararg mails: String,
    ) = mails.map { Conversation(listOf(it), expected) }

    private fun none(vararg mails: String) = shows("", *mails)

    /** Each of [later] answers the mail [first] on its own. */
    private fun stays(
        expected: String,
        first: String,
        vararg later: String,
    ) = later.map { Conversation(listOf(first, it), expected) }

    private fun goes(
        first: String,
        vararg later: String,
    ) = stays("", first, *later)

    /** Reports every conversation that reads wrongly at once. */
    private fun verify(vararg groups: List<Conversation>) {
        val wrong =
            groups.flatMap { it }.mapNotNull {
                val found = read(listOfNotNull(shown(it.mails)))
                "${it.mails.last()} | expected '${it.expected}', read '$found'".takeIf { _ -> found != it.expected }
            }
        assertEquals("", wrong.joinToString("\n"))
    }

    /** The date the conversation of [mails], oldest first, names on the day they arrive. */
    private fun shown(mails: List<String>): MailDate? {
        val arrived = LocalDate.parse(ARRIVED)
        val read = mails.map { DateMail("", listOf(it), arrived) }.asReversed()
        val byKey = read.indices.associateBy { MessageKey("ada", "$it") }
        val inbox = MessageFolder("inbox", listOf("Inbox"), MailboxRole.Inbox)
        return conversationDate(
            byKey.keys.map { it to setOf("inbox") },
            mapOf("inbox" to inbox),
            arrived,
            speaksFor = { key ->
                val mail = read[byKey.getValue(key)]
                MailStatement(findWrittenDates(mail), withdrawals = withdrawals(mail))
            },
        ) { findWrittenDates(read[byKey.getValue(it)]) }?.date
    }
}
