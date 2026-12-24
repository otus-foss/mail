package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

/** Italian mails that an outside check read wrongly or missed. */
class ItalianCheckMailsTest {
    @Test
    fun mailsThatWereMissed() =
        check(
            tuesday(
                "trial",
                """
                Ciao Sara,

                la tua prova gratuita di Planwise termina il 19 gennaio 2027.

                Dopo questa data ti verranno addebitati 9,00 € al mese. Puoi annullare in qualsiasi momento.

                Il team Planwise
                """.trimIndent(),
                "TrialEnd 2027-01-19",
                subject = "La tua prova gratuita sta per finire",
            ),
            tuesday(
                "appointment",
                """
                Gentile signora Bianchi,

                le ricordiamo il suo appuntamento con la dott.ssa Esempio giovedì 21 gennaio 2027 alle ore 10:40.

                Centro medico del Lago, via Modello 3

                In caso di impedimento la preghiamo di avvisarci con almeno 24 ore di anticipo.

                La segreteria
                """.trimIndent(),
                "Event 2027-01-21 10:40",
                subject = "Promemoria appuntamento",
            ),
            tuesday(
                "concert",
                """
                Ciao Giulia,

                ecco i tuoi biglietti!

                Le Lanterne - Tour 2027
                Sabato 20 marzo 2027, ore 21:00
                Teatro Esempio, Bologna
                2 x Platea

                Li trovi in allegato. Mostrali all'ingresso dal telefono.

                Biglietteria Esempio
                """.trimIndent(),
                "Event 2027-03-20 21:00",
                subject = "I tuoi biglietti per Le Lanterne",
            ),
            tuesday(
                "form",
                """
                Cari genitori,

                la settimana bianca si terrà dal 15 al 19 marzo 2027.

                Vi preghiamo di consegnare il modulo di iscrizione firmato entro venerdì 29 gennaio 2027.

                La quota è di 180 euro.

                La segreteria della Scuola Modello
                """.trimIndent(),
                "Due 2027-01-29",
                subject = "Iscrizione alla settimana bianca",
            ),
            tuesday(
                "documents",
                """
                Gentile signor Rossi,

                per completare la sua pratica ci mancano ancora:
                - copia del documento d'identità
                - ultima busta paga

                La preghiamo di inviarci i documenti entro il 5 febbraio 2027.

                Cordiali saluti
                Agenzia Modello
                """.trimIndent(),
                "Due 2027-02-05",
                subject = "Documenti mancanti",
            ),
            tuesday(
                "technician",
                """
                Gentile Giulia,

                il nostro tecnico verrà da te martedì 26 gennaio 2027 tra le 8:00 e le 12:00 per installare la fibra.

                È necessaria la presenza di un adulto.

                Fibra Esempio
                """.trimIndent(),
                "Event 2027-01-26 08:00 240m",
                subject = "Appuntamento con il tecnico",
            ),
        )
}
