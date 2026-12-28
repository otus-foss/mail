package com.otusfoss.mail.core.dates.domain

/**
 * The German words that make a "Termin" or a "Buchung" a visit, as patterns of folded text. A
 * "Zustelltermin" and an "Abbuchung" are none, so only these count. A "Geburtstermin" is a due date.
 */
private const val APPOINTMENT_PARTS =
    "\\p{L}{0,10}arzt|arztbesuch|behandlung|untersuchung|vorsorge|kontroll|impf|operation|therapie|physio|massage|" +
        "friseur|coiffeur|kosmetik|service|werkstatt|wartung|montage|installation|techniker|besichtigung|" +
        "beratung|besprechung|gespräch|vorstellung|besuch|übergabe|prüfung|prüf|kurs|trau|notar|folge|ersatz|haupt|" +
        "reparatur|abnahme|" +
        "blutentnahme|reifenwechsel|radwechsel|räderwechsel"

private const val BOOKING_PARTS = "hotel|flug|bahn|zimmer|tisch|kurs|reise|ticket|platz|mietwagen|online"

/** "Termin", "Zahnarzttermin", "Behandlungstermin". */
internal const val TERMIN = "(?:(?:$APPOINTMENT_PARTS)(?:s|en)?)?termin"

/** A word between "you have" and the visit, unless it says that there is none or not yet one. */
internal const val A_KIND =
    "(?:(?!(?:no|tentative|provisional|possible|proposed|kein(?:en)?|möglichen|vorläufigen|provisorischen|" +
        "aucun|éventuel|provisoire|possibile|eventuale|provvisorio) )\\p{L}{1,20} )?"

/** "Buchung", "Hotelbuchung", "Tischreservierung". */
internal const val GERMAN_BOOKING = "(?:(?:$BOOKING_PARTS)(?:s|en)?)?(?:buchung|reservierung)"

/** A car to fetch, which is no parcel: only a mail about a car has one. */
internal const val PICK_UP_TERMIN = "abhol(?:ungs)?termin"
