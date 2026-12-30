package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

private const val DUE = "Due 2027-01-29"
private const val RENEWAL = "Renewal 2027-02-03"
private const val TRIAL = "TrialEnd 2027-02-01"

class ItalianDatesTest {
    @Test
    fun dueDates() =
        check(
            DateCase("da pagare entro", "Importo da pagare entro il 29 gennaio 2027", DUE),
            DateCase("pagabile entro", "Pagabile entro il 29/01/2027.", DUE),
            DateCase("pagare entro", "Da pagare entro: 29.01.2027", DUE),
            DateCase("pagamento entro", "Pagamento entro venerdì 29 gennaio.", DUE),
            DateCase("termine di pagamento", "Termine di pagamento: 29 gennaio", DUE),
            DateCase("termine ultimo", "Il termine ultimo è il 29 gennaio.", DUE),
            DateCase("entro e non oltre", "Inviate i moduli entro e non oltre il 29 gennaio.", DUE),
            DateCase("scadenza of a bill", "Bolletta del gas, scadenza: 29/01/2027", DUE),
            DateCase("data di scadenza", "Data di scadenza 29.01.2027", DUE, subject = "Fattura n. 12"),
            DateCase("scade il in the subject", "Scade il 29 gennaio.", DUE, subject = "La tua rata"),
            DateCase("a verb and entro", "Ti preghiamo di pagare l'importo entro il 29 gennaio 2027.", DUE),
            DateCase("a verb after", "Entro il 29 gennaio vi chiediamo di versare la quota.", DUE),
            DateCase("a label over its date", "Termine di pagamento\n29 gennaio 2027", DUE),
            DateCase("1° febbraio", "Termine di pagamento: 1° febbraio 2027", "Due 2027-02-01"),
            DateCase("short weekday", "Pagamento entro mar 02/03/2027", "Due 2027-03-02"),
            DateCase("conditional paid", "Pagare entro il 29.01. Se avete già pagato, ignorate.", DUE),
            DateCase("unpaid", "Fattura non pagata. Pagare entro il 29.01.2027.", DUE),
        )

    @Test
    fun renewalsTrialsAndEvents() =
        check(
            DateCase("si rinnova il", "Il tuo abbonamento si rinnova il 3 febbraio.", RENEWAL),
            DateCase("automaticamente", "Il piano si rinnoverà automaticamente il 03.02.2027.", RENEWAL),
            DateCase("verrà rinnovato", "Il contratto verrà rinnovato il 3 febbraio 2027.", RENEWAL),
            DateCase("data di rinnovo", "Iscrizione\nData di rinnovo: 3 febbraio", RENEWAL),
            DateCase("prossimo addebito", "Abbonamento Plus\nProssimo addebito: 03.02.2027", RENEWAL),
            DateCase("date first", "Il 3 febbraio il tuo abbonamento si rinnova.", RENEWAL),
            DateCase("prova gratuita", "La prova gratuita termina il 1 febbraio.", TRIAL),
            DateCase("periodo di prova", "Il periodo di prova scadrà il 01.02.2027.", TRIAL),
            DateCase("scade il of a trial", "La tua prova gratuita scade il 1 febbraio, poi il pagamento.", TRIAL),
            DateCase("date first trial", "Il 1 febbraio la prova gratuita finisce.", TRIAL),
            DateCase(
                "il tuo appuntamento",
                "Il tuo appuntamento del 29 gennaio alle 14:30.",
                "Event 2027-01-29 14:30",
            ),
            DateCase(
                "il suo",
                "Il suo appuntamento di controllo è fissato il 29 gennaio alle ore 9:00.",
                "Event 2027-01-29 09:00",
            ),
            DateCase("appuntamento colon", "Appuntamento: venerdì 29 gennaio, 14.30", "Event 2027-01-29"),
            DateCase(
                "prenotazione per il",
                "Prenotazione di un tavolo per il 29 gennaio alle 20:00.",
                "Event 2027-01-29 20:00",
            ),
            DateCase("data del viaggio", "Data del viaggio: 12 marzo 2027", "Event 2027-03-12"),
        )

    @Test
    fun nothing() =
        check(
            DateCase("no phrase", "Ci vediamo il 29 gennaio 2027."),
            DateCase("valido fino al", "Biglietto valido fino al 29 gennaio 2027."),
            DateCase("scade without a bill", "La tua tessera scade il 29 gennaio."),
            DateCase("scadenza without a bill", "Scadenza: 29/01/2027"),
            DateCase("a bill on the line beside", "Bolletta del gas\nScadenza: 29/01/2027", DUE),
            DateCase("due means two", "Ci vediamo alle due del 29 gennaio."),
            DateCase("entro without a verb", "Torniamo entro il 29 gennaio."),
            DateCase("offerta", "Offerta: da pagare entro il 29 gennaio."),
            DateCase("sconto", "Sconto se il pagamento entro il 29 gennaio."),
            DateCase("a delivery", "La consegna è prevista entro e non oltre il 29 gennaio."),
            DateCase("two readings", "Pagare entro il 02/03/2027"),
            DateCase("wrong weekday", "Pagare entro lunedì 29 gennaio 2027"),
            DateCase("yearless and past", "Pagare entro il 5 gennaio"),
            DateCase("two different", "Pagare entro il 29/01. Termine ultimo: 05/02."),
            DateCase("paid", "La bolletta è stata pagata. Scadenza: 29/01/2027"),
            DateCase("received", "Pagamento ricevuto.\nTermine di pagamento: 29/01/2027", DUE),
            DateCase("cancelled plan", "Il suo abbonamento è stato disdetto. Si rinnova il 3 febbraio."),
            DateCase("will not renew", "Il piano non si rinnoverà. Data di rinnovo: 3 febbraio"),
            DateCase("moved visit", "Il suo appuntamento del 29 gennaio è stato spostato."),
            DateCase("cancelled subject", "Il tuo appuntamento il 29 gennaio", subject = "Appuntamento annullato"),
            DateCase("a renewal of nothing", "Prossimo pagamento: 3 febbraio"),
            DateCase("a list", "Da pagare entro il 29 gennaio", fromList = true),
        )
}
