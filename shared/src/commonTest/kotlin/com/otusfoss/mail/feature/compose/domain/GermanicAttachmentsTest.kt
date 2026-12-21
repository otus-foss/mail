package com.otusfoss.mail.feature.compose.domain

import kotlin.test.Test

/** What people write in English, German, and Dutch when a file comes with the mail, and what only sounds like it. */
class GermanicAttachmentsTest {
    @Test
    fun english() =
        assertAttachmentWording(
            promises =
                listOf(
                    "Kindly find the attached file",
                    "Attached you'll find my resume",
                    "I meant to attach this earlier",
                    "We've enclosed a copy",
                    "Please find attached the invoice.",
                    "Please find your invoice attached.",
                    "I'll attach the slides.",
                    "I have attached it to this email.",
                    "I'm attaching my CV",
                    "Attached is the contract you asked for.",
                    "The report is attached to this message.",
                    "Can you check the attached document?",
                    "In the attachment you will find the numbers.",
                    "Sorry, I forgot to attach the file!",
                    "Enclosed please find our offer",
                    "Sending the logo as an attachment",
                    "PFA the minutes",
                    "Don't hesitate to call, see attached.",
                    "ATTACHED: Q4 PLAN",
                    "I have reviewed and attached the contract",
                    "If you have any questions see attached FAQ",
                ),
            others =
                listOf(
                    "Can you resend the attachment?",
                    "The attachment is missing",
                    "Your email had no attachment",
                    "Did you mean to attach something?",
                    "Thanks for the attachment!",
                    "I got your attachment.",
                    "I read the attached document.",
                    "Did you attach the file?",
                    "Could you please attach the invoice?",
                    "You forgot to attach the file.",
                    "The file you attached is broken.",
                    "I can't open the attachment.",
                    "There was no attachment.",
                    "Nothing was attached.",
                    "The file wasn't attached",
                    "I'm very attached to this house.",
                    "No strings attached",
                    "Hi PJ, see you on Friday",
                    "The attachment you sent is empty",
                ),
        )

    @Test
    fun german() =
        assertAttachmentWording(
            promises =
                listOf(
                    "Ich hänge die Datei nochmal an und melde mich morgen",
                    "Rechnung hängt an",
                    "Als Anlage übersende ich die Unterlagen",
                    "Hier ist die Datei, die ich angehängt habe",
                    "Anbei die Rechnung.",
                    "Im Anhang findest du den Vertrag.",
                    "Siehe Anhang",
                    "Ich hänge dir die Datei an.",
                    "Die Fotos hänge ich dir an!",
                    "Ich habe die Datei angehängt.",
                    "Wir haben sie angehängt.",
                    "Ich hab dir das PDF angehaengt",
                    "In der Anlage erhalten Sie unser Angebot.",
                    "Unser Angebot finden Sie in der Anlage.",
                    "In der Beilage die Unterlagen",
                    "Beigefügt sende ich Ihnen den Vertrag",
                    "Ich füge Ihnen die Unterlagen bei.",
                    "Beiliegend die Offerte",
                    "Ich habe vergessen, die Datei anzuhängen.",
                    "Ich werde die Rechnung anhängen",
                    "Ich schicke dir die Folien mit.",
                ),
            others =
                listOf(
                    "Du hast vergessen, die Datei anzuhängen",
                    "Der Anhang fehlt",
                    "Bitte sende mir die Rechnung als Anhang",
                    "Der Anhänger ist kaputt",
                    "Ich konnte den Anhang nicht öffnen",
                    "Danke für den Anhang!",
                    "Dein Anhang ist leer.",
                    "Da war kein Anhang dabei.",
                    "Kannst du die Datei anhängen?",
                    "Hast du die Rechnung angehängt?",
                    "Haben Sie den Vertrag angehängt?",
                    "Die Datei, die Sie angehängt haben, ist defekt.",
                    "Die Mail kam ohne Anhang",
                    "Ich hänge sehr an dir.",
                    "Der Techniker ist in der Anlage.",
                    "Die Fotos habe ich nicht angehängt",
                    "Bitte die Rechnung anzuhängen",
                ),
        )

    @Test
    fun dutch() =
        assertAttachmentWording(
            promises =
                listOf(
                    "Ik heb het bestand als bijlage toegevoegd",
                    "In de bijlage vind je de factuur.",
                    "Zie bijlage",
                    "Bijgevoegd het contract",
                    "Ik voeg de foto's bij.",
                    "Ik ben vergeten het bestand bij te voegen",
                ),
            others =
                listOf(
                    "Ik kan de bijlage niet openen",
                    "Bedankt voor de bijlage",
                    "Er zat geen bijlage bij",
                    "Heb je de factuur bijgevoegd?",
                ),
        )
}
