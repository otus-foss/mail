package com.otusfoss.mail.feature.compose.domain

private const val FRENCH_FILE = "(pieces? jointes?|(fichiers?|documents?) joints?)"

internal val frenchAttachments =
    AttachmentPhrases(
        promises =
            listOf(
                "ci (joint(e|s|es)?|inclus|annexe)",
                "(en|voir|voici|cf\\n?) ((la|les|le|ma|mes|notre|nos) )?($FRENCH_FILE|pj|annexes?|attache)",
                "$FRENCH_FILE|(photos?|images?|factures?|contrats?|devis|cv|pdf) joint(e|s|es)?",
                "joint(e|s|es)? (a|au) (ce|cet|cette|mon|notre) (mail|email|e mail|message|courriel)",
                "(je|nous) ((vous|te|t|le|la|les|l|y) )*(joins|joignons|joindrai|joindrons)",
                "(ai|avons) ((deja|aussi|bien|egalement) )*joint(e|s|es)?",
                "oublie de ((vous|te) )?joindre (le|la|les|l|mon|ma|mes|un|une|des|ce|cette|notre)",
            ),
        lookalikes =
            listOf(
                "(votre|vos|ta|tes|ton) ((email|mail|derniere?) )?$FRENCH_FILE",
                "(sans|pas|aucune?|plus|impossible) ((a|d|de|la|les|le|vu|trouve|ouvrir|en) )*($FRENCH_FILE" +
                    "|joint(e|s|es)?)",
                "$FRENCH_FILE (de|a) (votre|ton|vos) \\S+",
                "$FRENCH_FILE que (vous|tu) \\S+",
                "(recu|manque|manquait) ((bien|pas|la|les|le|votre|ta) )*$FRENCH_FILE",
                "(vous avez|tu as|avez vous|as tu) (\\S+ )?oublie (\\S+ ){0,3}($FRENCH_FILE|joindre)",
                "merci (\\S+ )?pour ((la|les|le|votre|vos|ta|tes) )?$FRENCH_FILE",
                "joint(e|s|es)? (par|au) (telephone|tel)",
            ),
    )

internal val italianAttachments =
    AttachmentPhrases(
        promises =
            listOf(
                "(in|vedi|vedere) allegat[oi]",
                "allegat[oaie]|allego|alleghiamo|alleghero|allegheremo|allegando",
                "(dimenticato|scordato) (di )?allegare",
            ),
        lookalikes =
            listOf(
                "(tuo|tuoi|suo|suoi|vostro|vostri) ((file|documento) )?allegat[oi]",
                "(senza|nessun|non) ((ho|c|e|vedo|trovo|riesco|ad|aprire|il|l|lo|gli|un|alcun|file" +
                    "|ancora) )*allegat[oaie]",
                "(hai|avete|ha) (\\S+ ){0,2}allegat[oaie]",
                "(hai|avete|ha) dimenticato (di )?allegare",
                "(manca|mancano|ricevuto|ricevuti) ((il|i|l|lo|gli|tuo|suo|file) )*allegat[oi]",
                "grazie (\\S+ )?per (l |il |lo |gli |i |il file |il documento )?allegat[oi]",
                "allegat[oi] che (mi |ci )?(hai|avete|ha) \\S+",
            ),
    )

private const val SPANISH_FILE = "((archivos?|documentos?|ficheros?) )?adjunt[oa]s?"

internal val spanishAttachments =
    AttachmentPhrases(
        promises =
            listOf(
                "((en|le|te|les|os) )?adjunt[oa]s?|adjuntamos|adjuntare|adjuntaremos|adjuntando",
                "(he|hemos) adjuntado",
                "(voy|vamos) a adjuntar(\\S+)?",
                "(olvide|olvido|olvidado|olvidamos) (de )?adjuntar(\\S+)?",
            ),
        lookalikes =
            listOf(
                "(tus?|sus?|vuestr[oa]s?) $SPANISH_FILE",
                "(sin|ningun|no) ((he|hay|veo|encuentro|puedo|abrir|el|los|un|esta|estaba|venia" +
                    "|recibi) )*$SPANISH_FILE",
                "gracias por ((el|los|la|las|tu|su) )?$SPANISH_FILE",
                "(falta|faltan|recibi|recibido|recibimos) ((el|los|tu|su) )*$SPANISH_FILE",
                "$SPANISH_FILE que (me |nos )?(enviaste|mandaste|envio|mando|(has|ha|habeis|han) \\S+)",
                "(has|ha|habeis|han) olvidado (de )?adjuntar(\\S+)?",
                "(director|profesor|secretari|editor|fiscal|gerente|jef|alcalde)\\S* (general )?adjunt[oa]s?",
            ),
    )

internal val portugueseAttachments =
    AttachmentPhrases(
        promises =
            listOf(
                "((em|segue|seguem) )*anex[oa]s?|anexei|anexamos|anexarei|anexando|anexado",
                "(vou|vamos) anexar",
                "(esqueci|esquecemos) (me )?(de )?anexar",
                "(segue|seguem|envio|enviamos) junto|junto (segue|seguem|envio|enviamos|remeto)",
            ),
        lookalikes =
            listOf(
                "(seus?|teus?|vossos?|tus?|sus?) anexos?",
                "(sem|nenhum|nao|sin|ningun|no) ((o|os|um|ha|tem|vi|recebi|consigo|consegui|abrir|encontrei" +
                    "|ficheiro|arquivo|foi|esta|veio|em|hay|veo|el) )*anex(os?|ado|ei)",
                "(obrigad[oa]|gracias) (pelos?|por) ((o|os|el|los|seu|teu) )?anexos?",
                "(recebi|recebemos|abri|vi|falta|faltou|esqueceu) ((o|os|do|seu|teu) )*anexos?",
                "anexos? que (voces?|tu|me) \\S+",
                "(edificio|predio|pavilhao|bloco) anexo",
            ),
    )
