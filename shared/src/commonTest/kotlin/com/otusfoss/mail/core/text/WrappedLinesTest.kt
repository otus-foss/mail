package com.otusfoss.mail.core.text

import kotlin.test.Test
import kotlin.test.assertEquals

/** Which line breaks are the wrapping's, in words that stand in no list of the finder. */
class WrappedLinesTest {
    @Test
    fun aWrappedParagraphComesBackWhateverTheNextLineStartsWith() {
        listOf(
            "Die Lampionwanderung der Gartenfreunde startet dieses Jahr am Weiher hinter der alten Ziegelei, " +
                "Sonntag, 9. Mai 2027, um 12.00 Uhr, und endet beim Pavillon neben dem Spielplatz am Birkenweg.",
            "The lantern walk of the allotment society sets off from the pond behind the old brickworks on Saturday " +
                "12th March 2027, rain or shine, and finishes at the bandstand next to the playground on Elm Road.",
            "La promenade aux lampions des jardins partagés partira de la mare derrière la vieille tuilerie, le " +
                "Samedi 12 mars 2027, qu'il pleuve ou non, et finira au kiosque à côté de l'aire de jeux du parc.",
            "La passeggiata con le lanterne degli orti parte dallo stagno dietro la vecchia fornace, di Sabato " +
                "12 marzo 2027, con ogni tempo, e finisce al gazebo accanto al parco giochi di via dei Platani.",
        ).forEach { paragraph ->
            listOf(52, 60, 72, 78).forEach { width ->
                assertEquals(paragraph, wrapped(paragraph, width).unwrapped(), "at $width")
            }
        }
    }

    @Test
    fun theWritersBreaksStay() {
        kept(
            "a list and an address under wrapped prose",
            wrapped(PROSE, 64) + "\nTulpen\nNarzissen\nKrokusse\nGartenfreunde Birkenweg\nWeiherstrasse 4",
            tail = "Tulpen\nNarzissen\nKrokusse\nGartenfreunde Birkenweg\nWeiherstrasse 4",
        )
        listOf(
            "bullets" to "$LONG\n- $LONG\n• $LONG\n* $LONG",
            "labels" to "$LONG\nTreffpunkt: $LONG\nMitbringen: $LONG",
            "a blank line" to "$LONG\n\n$LONG",
            "columns" to "Pflanze      Menge     Standort am Weiher hinten links\n$LONG",
            "tabs" to "$LONG\nTulpen\t12\tWeiher\n$LONG",
            "a quote" to "$LONG\n> $LONG\n> $LONG",
            "a signature" to "$LONG\n-- \n$LONG\n$LONG",
        ).forEach { (name, text) -> assertEquals(text, text.unwrapped(), name) }
    }

    @Test
    fun aSingleLongLineGoesOnOnlyIntoTheRestOfItsSentence() {
        val rest = "$LONG\nspäter am Abend weiter"
        assertEquals("$LONG später am Abend weiter", rest.unwrapped())
        val number = "$LONG\n3. Lampion von links, gleich neben dem alten Brunnen"
        assertEquals("$LONG 3. Lampion von links, gleich neben dem alten Brunnen", number.unwrapped())
        val sentence = "$LONG\nPunsch gibt es am Pavillon."
        assertEquals(sentence, sentence.unwrapped())
        val row = "$LONG\n20.01.2027 77 84.60 19.02.2027"
        assertEquals(row, row.unwrapped())
        val closed = "$LONG.\nund so weiter"
        assertEquals(closed, closed.unwrapped())
    }

    @Test
    fun aLineEndingInASpaceGoesOn() = assertEquals("Wir sehen uns am Weiher.", "Wir sehen \nuns am Weiher.".unwrapped())

    @Test
    fun aHyphenKeepsTheWordsItStoodBetween() {
        val text =
            "Die Lampionwanderung beginnt erst nach dem grossen Frühlings-Pflanzen- und Kräutermarkt, den " +
                "die Gartenfreunde jedes Jahr auf der Wiese zwischen Weiher und alter Ziegelei aufbauen."
        assertEquals(text, wrapped(text, 60).unwrapped())
    }

    private fun kept(
        name: String,
        text: String,
        tail: String,
    ) = assertEquals("$PROSE\n$tail", text.unwrapped(), name)

    /** [text] as a mail app wraps it: as many words on each line as fit in [width]. */
    private fun wrapped(
        text: String,
        width: Int,
    ): String =
        text
            .split(' ')
            .fold(mutableListOf<String>()) { lines, word ->
                val last = lines.lastOrNull()
                if (last != null && last.length + 1 + word.length <= width) {
                    lines[lines.lastIndex] = "$last $word"
                } else {
                    lines += word
                }
                lines
            }.joinToString("\n")

    private companion object {
        const val LONG = "Die Lampionwanderung der Gartenfreunde startet wieder am Weiher hinter der Ziegelei"
        const val PROSE =
            "Die Lampionwanderung der Gartenfreunde startet dieses Jahr wieder am Weiher hinter der alten " +
                "Ziegelei und endet beim Pavillon neben dem Spielplatz, wo es Punsch und Kekse gibt für alle."
    }
}
