package com.otusfoss.mail.feature.folders.data

import com.otusfoss.mail.feature.folders.domain.ParsedPattern
import com.otusfoss.mail.feature.folders.domain.parseRulePattern
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class SieveRegexTest {
    private fun sieve(
        source: String,
        ignoreCase: Boolean = false,
    ): String? = sieveRegex(assertIs<ParsedPattern.Valid>(parseRulePattern(source)).pattern, ignoreCase)

    @Test
    fun shorthandClassesBecomeAsciiRanges() {
        assertEquals("[0-9]+", sieve("\\d+"))
        assertEquals("[0-9A-Z_a-z]", sieve("\\w"))
        assertEquals("[^0-9]", sieve("\\D"))
    }

    @Test
    fun caseIsSpelledOutBecauseStalwartIgnoresTheComparator() {
        assertEquals("[Ff][Aa][Ii][Ll]", sieve("fail", ignoreCase = true))
        assertEquals("[^Aa]", sieve("[^a]", ignoreCase = true), "Negated sets refuse both cases")
        assertEquals("[A-Za-z]+", sieve("[a-z]+", ignoreCase = true))
        assertEquals("[0-9]", sieve("\\d", ignoreCase = true))
    }

    @Test
    fun metaCharactersStayEscaped() {
        assertEquals("^\\[CI] a\\.b$", sieve("^\\[CI\\] a\\.b$"), "A bare ] is literal in both syntaxes")
        assertEquals("(failed|passed)", sieve("failed|passed"))
        assertEquals("(ab)+c{2,}d?", sieve("(ab)+c{2,}d?"))
        assertEquals("(ab){3}", sieve("(ab){3}"))
    }

    @Test
    fun controlCharactersNeverReachTheScript() {
        assertEquals("[\t [:space:]]+", sieve("\\s+"))
        assertEquals("[\t ,[:space:]]", sieve("[\\s,]"))
        assertNull(sieve("a\\nb"), "A line break cannot travel in a Sieve string")
        assertNull(sieve("[^\\n]"))
    }

    @Test
    fun charactersAClassReadsDifferentlyMoveOutOfIt() {
        assertEquals("([a]|-)", sieve("[a-]"))
        assertEquals("([a-z]|\\[)", sieve("[a-z\\[]"))
        assertEquals("[!-%]", sieve("[!-%]"))
        assertEquals("([ -}]|~)", sieve("[ -~]"))
        assertNull(sieve("[^-]"), "A negated class cannot move them out")
    }
}
