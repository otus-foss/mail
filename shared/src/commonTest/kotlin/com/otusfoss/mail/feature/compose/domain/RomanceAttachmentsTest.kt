package com.otusfoss.mail.feature.compose.domain

import kotlin.test.Test

/** What people write in Romance languages when a file comes with the mail, and what only sounds like it. */
class RomanceAttachmentsTest {
    @Test
    fun french() =
        assertAttachmentWording(
            promises =
                listOf(
                    "Je vous envoie le fichier en attaché",
                    "Nous joignons à ce mail le devis",
                    "Veuillez trouver ci-joint la facture.",
                    "Vous trouverez le devis en pièce jointe.",
                    "La facture est en PJ",
                    "Je vous joins le contrat.",
                    "J'ai joint les photos",
                    "J’ai oublié de joindre le fichier",
                    "Voir piece jointe",
                    "Le document joint explique tout",
                ),
            others =
                listOf(
                    "Je n'arrive pas à ouvrir la pièce jointe",
                    "Il manque la pièce jointe",
                    "Vous avez oublié la pièce jointe",
                    "Tu as oublié de joindre le fichier",
                    "J'ai bien reçu la pièce jointe",
                    "Le compte joint est ouvert",
                    "Merci pour la pièce jointe",
                    "Votre pièce jointe est vide",
                    "Je n'ai pas vu de pièce jointe",
                    "Je me joins à vous demain",
                    "Pouvez-vous joindre la facture ?",
                    "Je vous ai joint par téléphone",
                    "La pièce jointe que vous avez envoyée est vide",
                ),
        )

    @Test
    fun italian() =
        assertAttachmentWording(
            promises =
                listOf(
                    "Ti mando in allegato il preventivo",
                    "In allegato la fattura",
                    "Allego il contratto",
                    "Ti ho allegato le foto",
                    "Vedi file allegato",
                ),
            others =
                listOf(
                    "Hai dimenticato di allegare il file",
                    "Manca l'allegato",
                    "Ho ricevuto l'allegato",
                    "Grazie per l'allegato",
                    "Non c'è nessun allegato",
                    "Hai allegato il file?",
                    "Il tuo allegato è vuoto",
                ),
        )

    @Test
    fun spanish() =
        assertAttachmentWording(
            promises =
                listOf(
                    "Les adjuntamos el presupuesto",
                    "Adjunto la factura",
                    "Te adjunto el contrato",
                    "Ver archivo adjunto",
                    "He adjuntado las fotos",
                    "Olvidé adjuntar el archivo",
                    "Se me olvidó adjuntarlo",
                    "En el anexo están los datos",
                ),
            others =
                listOf(
                    "No he recibido el adjunto",
                    "Falta el adjunto",
                    "Olvidaste adjuntar el archivo",
                    "Gracias por el adjunto",
                    "Tu archivo adjunto está vacío",
                    "No veo el archivo adjunto",
                    "¿Puedes adjuntar la factura?",
                    "Hablé con el director adjunto",
                ),
        )

    @Test
    fun portuguese() =
        assertAttachmentWording(
            promises =
                listOf(
                    "Estou anexando o arquivo",
                    "Segue em anexo a fatura",
                    "Anexei o contrato",
                    "Vou anexar as fotos",
                    "Esqueci de anexar o arquivo",
                ),
            others =
                listOf(
                    "Não consegui abrir o anexo",
                    "Falta o anexo",
                    "Você esqueceu de anexar o arquivo",
                    "Obrigado pelo anexo",
                    "O email veio sem anexo",
                    "Você pode anexar a fatura?",
                    "O seu anexo está vazio",
                ),
        )
}
