package com.otusfoss.mail.core.text

/*
 * Where a regex group stands. Common Kotlin gives the range of a match but not of its groups, so
 * these work it out for a group at either end of its match. What is only looked at, such as "(?!…)",
 * is no part of the match and may stand outside the group.
 */

/** The range of the first group, which has to open the match. */
internal val MatchResult.openingGroup: IntRange
    get() = range.first..<range.first + groupValues[1].length

/** The range of the first group, which has to close the match. */
internal val MatchResult.closingGroup: IntRange
    get() = range.last + 1 - groupValues[1].length..range.last
