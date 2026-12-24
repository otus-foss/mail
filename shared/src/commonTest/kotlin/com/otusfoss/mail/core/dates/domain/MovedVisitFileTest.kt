package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MessageFolder
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals

/** Whether a mail that takes a visit back keeps the date that its own calendar file gives. */
class MovedVisitFileTest {
    private val filed =
        MailDate(
            DateKind.Event,
            LocalDate(2027, 3, 12),
            LocalTime(20, 0),
            booking = fileBooking("t-1"),
            source = DateSource.Booking,
            uid = "t-1",
        )

    private fun read(
        text: String,
        subject: String = "Hello",
    ) = FoundDates(withdrawals = withdrawals(subject, listOf(text), LocalDate(2027, 1, 12)))
        .with(FoundDates(listOf(filed)))

    private fun keeps(vararg texts: String) = texts.forEach { assertEquals(listOf(filed), read(it).dates, it) }

    private fun drops(vararg texts: String) = texts.forEach { assertEquals(emptyList(), read(it).dates, it) }

    @Test
    fun aMovedVisitKeepsTheDateOfItsFile() =
        keeps(
            "Your appointment has been moved. The new time is in the attached calendar file.",
            "Ihr Termin wurde verschoben. Neuer Termin im Anhang.",
            "Votre rendez-vous a été déplacé. La nouvelle date est en pièce jointe.",
            "Il tuo appuntamento è stato spostato. Il nuovo orario è nel file allegato.",
            "Your appointment was moved to 12 March 2027. See the attached file.",
            "Your appointment has been rescheduled.",
            "We have moved your appointment. See the attachment.",
        )

    @Test
    fun aPostponedVisitKeepsItWhenTheMailSaysWhereTheNewTimeIs() =
        keeps(
            "The concert is postponed. Your new ticket is attached.",
            "The concert has been postponed to 12 March 2027.",
            "Votre rendez-vous a été reporté. Nouveau rendez-vous en pièce jointe.",
            "Il tuo appuntamento è stato rinviato. Nuovo appuntamento in allegato.",
        )

    @Test
    fun whatIsAttachedReplacesTheCancelledBooking() =
        keeps(
            "Your previous booking has been cancelled and replaced by the attached one.",
            "Ihr Termin wurde abgesagt und durch den Termin im Anhang ersetzt.",
            "Votre réservation a été annulée et remplacée par celle en pièce jointe.",
            "La tua prenotazione è stata annullata e sostituita da quella in allegato.",
        )

    @Test
    fun anEarlierBookingThatIsCancelledBesideAMoveChangesNothing() =
        keeps("Your appointment has been rescheduled. Your previous appointment has been cancelled.")

    @Test
    fun aMoveToAnotherHourOfTheDayItNamesKeepsIt() =
        keeps(
            "Your appointment on 12 March has been moved. The new time is attached.",
            "Ihr Termin am 12. März wurde verschoben. Die neue Uhrzeit finden Sie im Anhang.",
        )

    @Test
    fun aVisitThatIsCancelledAndMovedKeepsIt() =
        keeps(
            "Your appointment has been cancelled and rescheduled. See the attached file.",
            "Ihr Termin wurde abgesagt und auf den 12. März verlegt.",
            "Votre rendez-vous a été annulé et déplacé au 12 mars.",
            "Il tuo appuntamento è stato annullato e spostato al 12 marzo.",
        )

    @Test
    fun aCancelledVisitLosesIt() =
        drops(
            "Your appointment has been cancelled and will be rescheduled.",
            "Your appointment has been cancelled and cannot be moved.",
            "Ihr Termin wurde abgesagt und wird verschoben.",
            "Your appointment has been cancelled.",
            "Your appointment on 12 March has been cancelled.",
            "Ihr Termin wurde abgesagt. Die Details finden Sie im Anhang.",
            "Your rescheduled appointment has been cancelled.",
            "Your appointment has been cancelled. See the attached file.",
        )

    @Test
    fun aVisitWhoseNewTimeIsStillOpenLosesIt() =
        drops(
            "The concert is postponed. A new date will be announced.",
            "The concert is postponed.",
            "Ihr Termin wurde verschoben, wir melden uns mit einem neuen Termin.",
            "Votre rendez-vous a été déplacé. La nouvelle date sera communiquée.",
            "Il tuo appuntamento è stato spostato. Vi comunicheremo la nuova data.",
            "Il concerto è stato spostato. La nuova data sarà comunicata.",
            "Ihr Termin wurde verschoben. Der Ersatztermin wird in Kürze bekannt gegeben.",
            "Your appointment has been rescheduled. New date TBC.",
            "Unfortunately we had to reschedule your appointment. Please call us to arrange another day.",
        )

    @Test
    fun aVisitThatStillHasToMoveLosesTheFileOfItsDay() =
        drops("Your appointment on 12 March 2027 has to be rescheduled. Please call us to arrange another day.")

    @Test
    fun aMoveThatNamesTheOldDayLosesTheFileOfThatDay() =
        drops("Ihr Termin am 12. März wurde verschoben, wir melden uns mit einem neuen Termin.")

    @Test
    fun theOlderMailsDayStillGoesWhenTheFilesDateStays() {
        val older = MailDate(DateKind.Event, LocalDate(2027, 3, 5), source = DateSource.Words("5 March", 0, 7))
        val moved = read("Your appointment has been moved. The new time is in the attached calendar file.")
        val mails = listOf(MessageKey("ada", "moved") to moved, MessageKey("ada", "older") to FoundDates(listOf(older)))
        val byKey = mails.toMap()
        val folders = MailboxRole.entries.associate { it.wire to MessageFolder(it.wire, listOf(it.title), it) }

        val named =
            conversationDate(
                mails.map { it.first to setOf(MailboxRole.Inbox.wire) },
                folders,
                LocalDate(2027, 3, 4),
                speaksFor = { byKey.getValue(it).run { MailStatement(dates, withdrawals = withdrawals) } },
            ) { byKey.getValue(it).dates }

        assertEquals(DatedMail(MessageKey("ada", "moved"), filed), named)
    }
}
