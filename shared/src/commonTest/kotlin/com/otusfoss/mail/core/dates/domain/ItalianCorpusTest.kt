package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

/** What stands under a bill, none of which may hide its due date or give another. */
private val STOCK =
    listOf(
        "Se ha già provveduto al pagamento, ignori questo messaggio.",
        "Grazie per il suo ultimo pagamento.",
        "In caso di ritardato pagamento saranno applicati gli interessi di mora.",
        "Il mancato pagamento può comportare la sospensione del servizio.",
        "La merce resta di nostra proprietà fino al pagamento completo.",
        "Eventuali reclami devono essere presentati entro 10 giorni.",
        "Dal 1° aprile 2027 cambiano le tariffe.",
        "Questa e-mail è stata generata il 20/01/2027.",
    ).joinToString("\n")

private fun bill(
    subject: String,
    body: String,
    expected: String,
): DateCase = mail(subject, "$body\n$STOCK", expected)

/** Whole short mails as Italian senders write them, all arriving on Wednesday 20 January 2027. */
class ItalianCorpusTest {
    @Test
    fun billsGiveTheirDueDate() =
        check(
            bill(
                "La tua bolletta della luce",
                "Ciao Robin,\nla bolletta di dicembre è disponibile.\nImporto: 84,60 €\n" +
                    "Scadenza: 19 febbraio 2027\nSe hai già pagato, ignora questo messaggio.",
                "Due 2027-02-19",
            ),
            bill(
                "Fattura 2041",
                "Numero fattura\n2041\nData fattura\n20/01/2027\nData di scadenza\n19/02/2027\nImporto\nCHF 1'200.00",
                "Due 2027-02-19",
            ),
            bill(
                "Sollecito di pagamento",
                "La fattura del 05/12/2026 risulta ancora aperta.\n" +
                    "La preghiamo di effettuare il pagamento entro il 29/01/2027.",
                "Due 2027-01-29",
            ),
            bill(
                "Il tuo abbonamento telefonico",
                "Grazie per il pagamento del mese scorso. La nuova fattura di 39 € è da pagare entro " +
                    "il 3 febbraio 2027.",
                "Due 2027-02-03",
            ),
            bill(
                "Quota associativa 2027",
                "Cara socia, caro socio,\npaga la quota di CHF 90 entro il 28/02/2027.",
                "Due 2027-02-28",
            ),
            bill(
                "Modulo di iscrizione",
                "Vi chiediamo di restituire il modulo firmato entro e non oltre il 29 gennaio 2027.",
                "Due 2027-01-29",
            ),
            bill(
                "Avviso di pagamento",
                "Importo da pagare: 420,00 €\nTermine di pagamento: 15/02/2027",
                "Due 2027-02-15",
            ),
            bill(
                "Affitto di febbraio",
                "Ciao a tutti, l'affitto va pagato entro il 1° febbraio 2027. Grazie!",
                "Due 2027-02-01",
            ),
        )

    @Test
    fun plansAndTrialsGiveTheirDay() =
        check(
            mail(
                "Rinnovo del tuo abbonamento",
                "Il tuo abbonamento Nuvola si rinnova automaticamente il 3 febbraio 2027 a 99 €.",
                "Renewal 2027-02-03",
            ),
            mail(
                "Il tuo abbonamento",
                "Il 3 febbraio 2027 il tuo abbonamento si rinnova per un anno.",
                "Renewal 2027-02-03",
            ),
            mail(
                "Il tuo piano",
                "Prossimo addebito: 01/02/2027\nImporto: 12,99 €\nPiano: Premium",
            ),
            mail(
                "La tua prova",
                "La tua prova gratuita termina il 29 gennaio 2027. Poi l'abbonamento costa 8 € al mese.",
                "TrialEnd 2027-01-29",
            ),
            mail(
                "Benvenuto in Fitly",
                "Il periodo di prova scadrà il 3 febbraio 2027.",
                "TrialEnd 2027-02-03",
            ),
        )

    @Test
    fun visitsGiveTheirDay() =
        check(
            mail(
                "Conferma appuntamento",
                "Il suo appuntamento è confermato per il 29 gennaio 2027 alle 14:30. " +
                    "Per disdire l'appuntamento, chiami entro il 27 gennaio 2027.",
                "Event 2027-01-29 14:30",
            ),
            mail(
                "La tua prenotazione",
                "Siamo lieti di confermare la prenotazione per il venerdì 29 gennaio alle 19:00.",
                "Event 2027-01-29 19:00",
            ),
            mail(
                "Promemoria",
                "Appuntamento\n5 febbraio 2027, ore 09:15\nStudio Esempio, via Prova 3",
                "Event 2027-02-05 09:15",
            ),
            mail(
                "Il tuo soggiorno",
                "Data di arrivo: 12/02/2027\nData di partenza: 14/02/2027\n" +
                    "Cancellazione gratuita fino al 10/02/2027.",
            ),
        )

    @Test
    fun ordersDeliveriesAndOffersGiveNothing() =
        check(
            mail(
                "Conferma d'ordine 55812",
                "Grazie per il tuo ordine del 20/01/2027.\nConsegna prevista: 26/01/2027.\n" +
                    "Puoi restituire gli articoli entro il 25/02/2027.",
            ),
            mail(
                "Il tuo pacco è in viaggio",
                "Il tuo ordine arriverà entro e non oltre il 29 gennaio 2027.",
            ),
            mail(
                "Saldi: -30%",
                "Ordina entro il 25 gennaio 2027 e risparmia con lo sconto del 30%.",
            ),
            mail(
                "Il nostro programma",
                "Il 5 febbraio 2027 tre concerti. Prenota subito.",
                fromList = true,
            ),
            mail(
                "La tua candidatura",
                "Grazie per la candidatura. Ti faremo sapere entro e non oltre il 29 gennaio 2027.",
            ),
            mail(
                "I tuoi punti",
                "I tuoi 1250 punti scadono il 31 marzo 2027.",
            ),
        )

    @Test
    fun noticesAndReceiptsGiveNothing() =
        check(
            mail(
                "Cambiano le condizioni",
                "Le nuove condizioni valgono dal 1° marzo 2027. Puoi disdire il contratto entro il 1° marzo 2027.",
            ),
            mail(
                "Manutenzione programmata",
                "Il 24 gennaio 2027 dalle 02:00 alle 04:00 il servizio non sarà disponibile.",
            ),
            mail(
                "Disdetta confermata",
                "Il tuo abbonamento è stato disdetto e termina il 28/02/2027.",
            ),
            mail(
                "Ricevuta di pagamento",
                "Pagato il 19/01/2027: 12,99 €. Scadenza fattura: 25/01/2027.",
            ),
            mail(
                "Fattura 1021",
                "Data fattura 20/01/2027, pagamento entro 30 giorni.\nTotale: 500,00 €",
            ),
            mail(
                "La tua fattura",
                "La fattura emessa il 20 gennaio 2027 è da pagare al ricevimento.",
            ),
            mail(
                "Appuntamento annullato",
                "Il suo appuntamento del 29 gennaio 2027 è stato annullato.",
            ),
            mail(
                "La sua polizza",
                "Decorrenza: 01/02/2027\nScadenza: 31/12/2027\nIn allegato i documenti del contratto.",
            ),
        )
}
