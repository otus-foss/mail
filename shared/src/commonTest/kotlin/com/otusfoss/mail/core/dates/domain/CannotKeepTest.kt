package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

/** "The engineer can't come tomorrow" takes a visit back, also where no word for the visit stands. */
class CannotKeepTest {
    @Test
    fun somebodyOnTheSendersSideCannotCome() =
        visitTakenBack(
            "Our boiler engineer is unwell and can't come tomorrow.",
            "The plumber can't make Thursday now.",
            "Le technicien ne pourra pas venir demain.",
            "Mi dispiace, domani non riesco a venire.",
            "Unser Monteur ist ausgefallen. Den Termin morgen können wir daher nicht halten.",
        )

    @Test
    fun aQuestionThatFollowsLeavesTheNewsAsItIs() =
        visitTakenBack(
            "I can't make it tomorrow, could we do Friday instead?",
            "Ich schaffe es morgen leider nicht, können wir das Treffen auf Freitag legen?",
            "Désolé, je ne peux pas venir demain, est-ce que vendredi vous irait ?",
            "Domani non posso venire, possiamo fare venerdì?",
        )

    @Test
    fun theReaderCannotCome() =
        visitStays(
            "Please let us know if you can't make your appointment.",
            "Patients who cannot attend their appointment are asked to call.",
            "Können Sie den Termin nicht wahrnehmen?",
            "Can you still make it tomorrow, or do we need to cancel?",
        )

    @Test
    fun somethingElseCannotBeDone() =
        visitStays(
            "We can't send a reminder for your appointment tomorrow, so please note it down.",
            "We can't see you on our list yet, please confirm your appointment.",
            "I can't wait to see you tomorrow!",
            "Wir können Ihnen vor Ihrem Termin leider keinen Ersatzwagen anbieten.",
            "Je ne pourrai pas venir vous chercher à la gare, mais votre rendez-vous est bien à 10h.",
        )
}
