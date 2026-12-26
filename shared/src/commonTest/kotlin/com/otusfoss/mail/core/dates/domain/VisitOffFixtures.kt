package com.otusfoss.mail.core.dates.domain

import kotlinx.datetime.LocalDate
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private fun takesTheVisitBack(text: String): Boolean =
    withdrawals("Hello", listOf(text), LocalDate(2027, 1, 12)).any { it.kind == DateKind.Event }

/** Each of [texts], as a later mail of the conversation, says that the visit does not take place. */
internal fun visitTakenBack(vararg texts: String) = texts.forEach { assertTrue(takesTheVisitBack(it), it) }

/** None of [texts] takes the visit of the conversation back. */
internal fun visitStays(vararg texts: String) = texts.forEach { assertFalse(takesTheVisitBack(it), it) }
