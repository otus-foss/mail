package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

class ItalianMailsTest {
    @Test
    fun aSubscriptionReceiptWithTheNextCharge() =
        check(
            DateCase(
                "ricevuta abbonamento",
                """
                Ciao Giulia,

                grazie! Ecco la ricevuta del tuo abbonamento Musica Plus.

                Data                  20/01/2027
                Importo               CHF 12.90
                Metodo                Carta •••• 4821
                Prossimo addebito     03.02.2027

                Il tuo abbonamento si rinnova automaticamente ogni mese. Puoi disdire quando vuoi.

                Il team di Musica Plus
                Musica Plus SRL, via Esempio 2, 6900 Lugano. Condizioni aggiornate il 01.09.2025.
                """.trimIndent(),
                "Renewal 2027-02-03",
                subject = "La tua ricevuta",
            ),
        )

    @Test
    fun aRestaurantReservation() =
        check(
            DateCase(
                "prenotazione",
                """
                Gentile signor Ferrari,

                confermiamo la sua prenotazione per 4 persone per il giorno venerdì 29 gennaio alle ore 20:00.

                Trattoria del Ponte
                Tavolo          12
                Telefono        091 555 01 23

                Per modificare o annullare la prenotazione ci chiami entro le ore 12 dello stesso giorno.
                A presto!
                """.trimIndent(),
                "Event 2027-01-29 20:00",
                subject = "La sua prenotazione è confermata",
            ),
        )

    @Test
    fun aSchoolsHandInDate() =
        check(
            DateCase(
                "consegna a scuola",
                """
                Care famiglie,

                la gita della 3B si terrà in primavera. Vi chiediamo di restituire il modulo firmato e di
                versare la quota di CHF 25 entro il 29 gennaio 2027.

                Programma
                Partenza        8:00
                Rientro         17:30

                Cordiali saluti
                La segreteria, Scuola Media di Esempio. Le vacanze iniziano il 6 febbraio.
                """.trimIndent(),
                "Due 2027-01-29",
                subject = "Gita di classe: modulo e quota",
            ),
        )
}
