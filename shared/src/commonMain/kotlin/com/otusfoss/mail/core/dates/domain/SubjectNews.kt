package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex

/** How a subject says that something is cancelled, and is no rule about cancelling. */
internal fun saysInASubject(title: String): Boolean = title.statesAny(TITLE) && !DENIED.containsMatchIn(title)

/** "Appointment rescheduled", "Terminverschiebung": a subject by which the visit goes to another day. */
internal fun movesAVisit(title: String): Boolean =
    callsOff(title) &&
        (namesABooking(title) || APPOINTMENT_MOVED.containsMatchIn(title)) &&
        !DENIED.containsMatchIn(title) &&
        !NO_VISIT.containsMatchIn(title) &&
        !isAboutAnother(title)

/** How a subject says so: "Your booking is cancelled", "Stornierungsbestätigung". */
private val TITLE =
    foldedRegex(
        """(?<![\p{L}])(?:$CALLED|absage|cancellation confirm(?:ed|ation)|confirmation of cancellation|""" +
            """storn(?:ierungs|o)bestätigung|bestätigung (?:der|ihrer|deiner) stornierung|""" +
            """confirmation (?:d'|de (?:l'|votre |ton ))annulation|""" +
            """conferma (?:di |dell'|della )?(?:annullamento|cancellazione|disdetta))(?![\p{L}])""",
    )
private val APPOINTMENT_MOVED =
    foldedRegex(
        """termin(?:verschiebung|verlegung)|(?:verschiebung|verlegung) (?:ihres|deines|des) termins|""" +
            """(?:report|déplacement) (?:de votre|de ton|du) rendez-vous|spostamento (?:del(?:l')?) ?(?:tuo |suo )?""" +
            """appuntamento""",
    )
