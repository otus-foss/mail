package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

/** Mails between people, clubs and schools that must give no date. */
class EverydayNothingTest {
    @Test
    fun friends() =
        check(
            mail(
                "Saturday?",
                "Hey! Are you still up for the market on 30 January? I could do 10am.\nLet me know, Robin",
            ),
            mail("Re: photos", "These are from our walk on 3 January. The one by the lake is my favourite."),
            mail("Umzug", "Hallo du, am 6. Februar zieh ich um. Falls du Lust hast zu helfen, meld dich!"),
            mail("Geburtstag", "Mama wird am 12.02.2027 sechzig. Wollen wir zusammen was schenken?"),
            mail("Coucou", "On pense monter au chalet le 13 février, tu viens ? Rien n'est fixé."),
            mail("Cena", "Ciao! Il 5 febbraio sei libero? Pensavo di invitare anche Sam."),
            mail("Holiday plans", "We fly out on 4 March and Dad is feeding the cat until we're back."),
            mail("Re: concert", "I missed the presale on 15 January, so I'll try again when it opens."),
        )

    @Test
    fun minutes() =
        check(
            mail(
                "Minutes of the allotment committee",
                "Present: A. Okafor, L. Brandt.\n1. The water will be off from 1 February.\n" +
                    "2. L. Brandt to get quotes by 26 February.\nNext meeting: 10 March.",
            ),
            mail(
                "Protokoll Elternrat",
                "Traktandum 1: Der Flohmarkt findet am 24. April statt.\n" +
                    "Traktandum 2: Frau Meier klärt bis 15.02.2027 die Bewilligung ab.",
            ),
            mail(
                "Compte rendu",
                "Réunion du 18 janvier 2027.\nLe budget sera voté le 9 mars.\n" +
                    "Paul envoie le devis avant le 29 janvier.",
            ),
            mail(
                "Verbale assemblea",
                "Assemblea del 14 gennaio 2027.\nI lavori al tetto inizieranno il 1 marzo.\n" +
                    "Scadenza concordata con l'impresa: 30 aprile.",
            ),
            mail(
                "Notes from today",
                "Action items\n- Priya: draft the rota by Friday\n- Jon: book the hall for 6 March\n" +
                    "Deadline for the newsletter copy was 18 January.",
            ),
        )

    @Test
    fun schools() =
        check(
            mail("Term dates", "Half term runs from 15 February to 19 February. School reopens on 22 February."),
            mail(
                "Schulinfo",
                "Liebe Eltern\nDie Sportferien dauern vom 8. bis 19. Februar. Am 29. Januar ist schulfrei.",
            ),
            mail("Canteen menu", "From 1 February the canteen serves a new menu. Prices stay the same."),
            mail(
                "Lost property",
                "Anything still unclaimed on 29 January goes to the charity shop.",
            ),
            mail(
                "Sortie scolaire",
                "Chers parents, les élèves de 5e partiront au musée le 4 février. " +
                    "Rien à préparer de votre côté.",
            ),
        )

    @Test
    fun sportClubs() =
        check(
            mail("Fixtures", "Home v Ashford on 30 January, kick off 14:00. Away at Lenton on 6 February."),
            mail("Training moved", "Because of the frost, Thursday's session on 21 January is cancelled."),
            mail(
                "Saisonrückblick",
                "Am 16. Januar hat die erste Mannschaft 3:1 gewonnen. Das Rückspiel ist am 13. März.",
            ),
            mail("Clubhouse", "The bar is closed for refurbishment until 1 March."),
            mail("Risultati", "Domenica 17 gennaio abbiamo vinto 2-0. Prossima gara il 31 gennaio."),
        )

    @Test
    fun landlords() =
        check(
            mail(
                "Water off next week",
                "Dear residents, engineers will shut the water on 26 January between 9 and 12.",
            ),
            mail(
                "Ablesung Heizung",
                "Sehr geehrte Mieterschaft, der Ableser ist am 2. Februar im Haus unterwegs.",
            ),
            mail(
                "Rent review",
                "Your tenancy began on 1 February 2025. The rent is reviewed each year on that date.",
            ),
            mail(
                "Travaux",
                "La façade sera repeinte à partir du 1er mars. Merci de votre compréhension.",
            ),
        )
}
