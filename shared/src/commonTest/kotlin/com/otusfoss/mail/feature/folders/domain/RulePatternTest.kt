package com.otusfoss.mail.feature.folders.domain

import com.otusfoss.mail.feature.folders.domain.PatternProblem.Reason
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RulePatternTest {
    private fun pattern(
        source: String,
        names: Boolean = false,
    ): RulePattern = assertIs<ParsedPattern.Valid>(parseRulePattern(source, names)).pattern

    private fun refused(
        source: String,
        names: Boolean = false,
    ): Reason = assertIs<ParsedPattern.Invalid>(parseRulePattern(source, names)).problem.reason

    private fun matcher(
        source: String,
        ignoreCase: Boolean = false,
    ) = PatternMatcher.of(pattern(source, names = true), ignoreCase)

    @Test
    fun theCommonSubsetParses() {
        listOf("build (failed|passed)", "^\\[CI\\] .+$", "[a-z0-9_-]+@x\\.org", "\\d{2,4}", "a{3,}", "\\s\\w\\D")
            .forEach { pattern(it) }
        assertEquals(
            RulePattern.Repeat(RulePattern.CharSet(DIGITS), 7, 7),
            pattern("\\d{7}"),
        )
    }

    @Test
    fun featuresOutsideTheSubsetAreRefused() {
        assertEquals(Reason.Unsupported, refused("a*?"))
        assertEquals(Reason.Unsupported, refused("(?=x)"))
        assertEquals(Reason.Unsupported, refused("(?<!x)y"))
        assertEquals(Reason.Unsupported, refused("(a)\\1"))
        assertEquals(Reason.Unsupported, refused("\\bword"))
        assertEquals(Reason.Unsupported, refused("(?<hash>x)"), "Names are only for extract")
    }

    @Test
    fun classesInsideSetsParse() {
        assertEquals(RulePattern.CharSet(WORD_CHARS + listOf('.'..'.', '-'..'-')), pattern("[\\w.-]"))
        assertEquals(Reason.BadRange, refused("[\\d-z]"))
        assertEquals(true, matcher("^[\\w.-]+@").matches("jana.k-1@x"))
    }

    @Test
    fun repeatBoundsAreStrict() {
        assertEquals(Reason.Unsupported, refused("a{2}?"))
        assertEquals(Reason.BadRepeat, refused("a{2}*"))
        assertEquals(Reason.BadRepeat, refused("a{-1}"))
        assertEquals(Reason.BadRepeat, refused("a{+2}"))
        assertEquals(Reason.Unbalanced, refused("[a-"))
        assertEquals(Reason.TooLarge, refused("((((a{100}){100}){100}){100}){25}"))
    }

    @Test
    fun brokenPatternsSayWhy() {
        assertEquals(Reason.Empty, refused("a|"))
        assertEquals(Reason.Empty, refused(""))
        assertEquals(Reason.Unbalanced, refused("(a"))
        assertEquals(Reason.Trailing, refused("a)"))
        assertEquals(Reason.BadRange, refused("[z-a]"))
        assertEquals(Reason.BadRepeat, refused("*a"))
        assertEquals(Reason.BadRepeat, refused("a{4,2}"))
        assertEquals(Reason.TooLarge, refused("a{101}"))
        assertEquals(Reason.TooLarge, refused("((a{100}){100}){100}"))
    }

    @Test
    fun aPatternMatchesAnywhereUnlessAnchored() {
        assertEquals(true, matcher("failed").matches("Run 42 failed today"))
        assertEquals(false, matcher("^failed").matches("Run 42 failed"))
        assertEquals(true, matcher("^Run \\d+ (failed|passed)$").matches("Run 42 passed"))
        assertEquals(false, matcher("a.b").matches("a\nb"), "A dot never matches a line break")
    }

    @Test
    fun ignoringCaseFoldsAsciiLettersOnly() {
        assertEquals(true, matcher("FAILED", ignoreCase = true).matches("build failed"))
        assertEquals(false, matcher("FAILED").matches("build failed"))
        assertEquals(false, matcher("É", ignoreCase = true).matches("é"))
        assertEquals(false, matcher("[^a]", ignoreCase = true).matches("A"))
        assertEquals(true, matcher("$").matches("abc"), "An end anchor alone matches at the end")
    }

    @Test
    fun noPatternCanStallTheMatcher() {
        val text = "a".repeat(PatternMatcher.MAX_INPUT)
        assertEquals(false, matcher("(a|a)+b").matches(text))
        assertEquals(false, matcher("(a*)*b").matches(text))
        assertNull(matcher("a").matches(text + "a"), "Longer text is unknown")
    }

    @Test
    fun extractReturnsTheNamedGroups() {
        val run = matcher("Run (?<hash>[0-9a-f]{7}) (?<result>failed|passed)")
        assertEquals(
            mapOf("hash" to "3f9c2ab", "result" to "failed"),
            run.extract("[CI] Run 3f9c2ab failed on main"),
        )
        assertNull(run.extract("Nothing here"))
        assertTrue(matcher("(?<a>x)?y").extract("y")!!.isEmpty(), "A group that took no part is left out")
        assertFalse(matcher("(?<a>x)").extract("x").isNullOrEmpty())
    }
}
