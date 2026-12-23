package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

private const val DUE = "Due 2027-02-15"

/** "Va consegnato entro": what an Italian paper or fee has done to it by a day is the reader's to do. */
class ItalianPaperDatesTest {
    @Test
    fun whatMustBeDoneToAPaperIsDue() =
        check(
            tuesday("form", "Il modulo di delega va riconsegnato firmato entro il 15 febbraio 2027.", DUE),
            tuesday("papers", "Le autorizzazioni vanno presentate in palestra entro il 15 febbraio 2027.", DUE),
            tuesday("remember", "Si ricorda che le schede devono essere consegnate entro il 15 febbraio 2027.", DUE),
            tuesday("will", "La dichiarazione sostitutiva dovrà essere inoltrata entro il 15 febbraio 2027.", DUE),
            tuesday("fees", "Le quote del corso di nuoto vanno versate entro il 15 febbraio 2027.", DUE),
            tuesday("health", "Il questionario sanitario deve essere consegnato entro il 15 febbraio 2027.", DUE),
            tuesday(
                "before",
                "Serve il certificato medico aggiornato. Va consegnato in segreteria entro il 15 febbraio 2027.",
                DUE,
            ),
        )

    @Test
    fun parcelsOtherPeopleAndTheRefusedAreNone() =
        check(
            tuesday("parcel", "Il pacco va consegnato al destinatario entro il 15 febbraio 2027."),
            tuesday("none", "Nessun modulo va consegnato entro il 15 febbraio 2027."),
            tuesday("firms", "Le domande delle imprese vanno presentate entro il 15 febbraio 2027."),
            tuesday("back", "Il certificato va restituito a voi entro il 15 febbraio 2027."),
            tuesday("past", "Il modulo andava consegnato entro il 15 febbraio 2027."),
            tuesday("goods", "La merce ordinata deve essere consegnata entro il 15 febbraio 2027."),
        )

    @Test
    fun whatADoctorOrAnEmployerHandsInIsNotTheReaders() =
        check(
            tuesday("doctor", "Il certificato va compilato dal medico entro il 15 febbraio 2027 e poi arriva a noi."),
            tuesday(
                "employer",
                "Il modulo deve essere presentato dal datore di lavoro entro il 15 febbraio 2027, " +
                    "lei non deve fare nulla.",
            ),
            tuesday(
                "named above",
                "Va compilato dal medico entro il 15 febbraio 2027.",
                subject = "Certificato medico",
            ),
            tuesday("parents", "Il modulo va consegnato dai genitori entro il 15 febbraio 2027.", DUE),
            tuesday("from nine", "Il modulo va consegnato dalle ore 9 entro il 15 febbraio 2027.", DUE),
        )
}
