package com.otusfoss.mail.feature.read.domain

private const val TINY = 4
private const val BRIEF = 12
private const val CHANGE_WORDS = 15
private const val REQUEST_WORDS = 14
private const val MIN_QUESTION = 3
private const val MAX_LINE_WORDS = 16
private const val MIN_LONG = 18
private const val MAX_LONG = 30
private val NUMBER_WORDS = TINY..BRIEF
private val QUESTION_WORDS = MIN_QUESTION..REQUEST_WORDS
private val LINE_WORDS = TINY..MAX_LINE_WORDS
private val LONG_WORDS = MIN_LONG..MAX_LONG

internal class PhraseFeatures(
    private val text: String,
    private val words: Int,
    private val emphasized: Boolean,
    private val standalone: Boolean,
) {
    private val actionAt = ACTION.find(text)?.range?.first
    private val action = actionAt != null
    private val date = DEADLINE.containsMatchIn(text)
    private val change = CHANGE.containsMatchIn(text)
    private val condition = CONDITION.containsMatchIn(text)
    private val negated = NEGATED.containsMatchIn(text)
    private val number = text.any { it.isDigit() }
    private val request = REQUEST.containsMatchIn(text)
    private val schedule = SCHEDULE.containsMatchIn(text) || text.bookingTime() != null
    private val clock = CLOCK.containsMatchIn(text)
    private val payment = MONEY.containsMatchIn(text) || text.any { it in "£$€" }
    private val command = IMPERATIVE.containsMatchIn(text)
    private val startsCondition = CONDITION.matchesAt(text, 0)
    private val obligation = MUST.containsMatchIn(text)

    fun score(): Int = BIAS + cues() + actions() + context() + requests() + lengths()

    private fun cues(): Int {
        var points = 0
        points += W_ACTION.whenPresent(action)
        points += W_DATE.whenPresent(date)
        points += W_CHANGE.whenPresent(change)
        points += W_CONDITION.whenPresent(condition)
        points += W_NEGATION.whenPresent(negated)
        points += W_NUMBER.whenPresent(number)
        points += W_REQUEST.whenPresent(request)
        points += W_QUESTION.whenPresent(text.endsWith('?'))
        points += W_EMPHASIS.whenPresent(emphasized)
        points += W_TINY_PHRASE.whenPresent(words <= TINY)
        points += W_LONG_PHRASE.whenPresent(words >= LONG_WORDS.first)
        return points
    }

    private fun actions(): Int {
        var points = 0
        points += W_DATED_ACTION.whenPresent(action && date)
        points += W_CONCRETE_CHANGE.whenPresent(change && (date || number))
        points += W_NEGATED_ACTION.whenPresent(negated && action)
        points += W_CONDITIONAL_ACTION.whenPresent(condition && action)
        points += W_REQUESTED_ACTION.whenPresent(request && action)
        points += W_STATUS.whenPresent(STATUS.containsMatchIn(text))
        points += W_INITIAL_ACTION.whenPresent(actionAt == 0)
        points += W_DATED_REQUEST.whenPresent(request && date)
        points += W_QUESTION_REQUEST.whenPresent(request && text.endsWith('?'))
        points += W_NUMBER_DATE.whenPresent(number && date && !action && !change)
        return points
    }

    private fun context(): Int {
        var points = 0
        points += W_BRIEF_ACTION.whenPresent(action && words <= BRIEF)
        points += W_CLOCK.whenPresent(clock)
        points += W_SCHEDULED_CLOCK.whenPresent(clock && schedule)
        points += W_PAYMENT_NUMBER.whenPresent(payment && number)
        points += W_PAYMENT_STATUS.whenPresent(payment && STATUS.containsMatchIn(text))
        points += W_SCHEDULE_CHANGE.whenPresent(change && schedule)
        points += W_CONDITIONAL_REQUEST.whenPresent(condition && (action || request))
        points += W_NEGATED_REQUEST.whenPresent(negated && (action || request))
        points += W_INITIAL_REQUEST.whenPresent(REQUEST.matchesAt(text, 0))
        points += W_SCHEDULE_DATE.whenPresent(schedule && date)
        points += W_SCHEDULE_NUMBER.whenPresent(schedule && number)
        return points
    }

    private fun requests(): Int {
        var points = 0
        points += W_DIRECT_ACTION.whenPresent(DIRECT.containsMatchIn(text) && action)
        points += W_BRIEF_COMMAND.whenPresent(action && words <= BRIEF && actionAt == 0)
        points += W_DATED_OBLIGATION.whenPresent(obligation && (action || date))
        points += W_BRIEF_CHANGE.whenPresent(change && words <= CHANGE_WORDS)
        points += W_LONG_REQUEST.whenPresent(request && words in LONG_WORDS)
        points += W_LONG_CONDITION.whenPresent(condition && words in LONG_WORDS)
        points += W_STANDALONE.whenPresent(standalone)
        points += W_LINE_LENGTH.whenPresent(standalone && words in LINE_WORDS)
        points += W_LINE_CUE.whenPresent(standalone && (request || change || date || action))
        return points
    }

    private fun lengths(): Int {
        var points = 0
        points += W_COMMAND.whenPresent(command)
        points += W_SHORT_COMMAND.whenPresent(command && words <= REQUEST_WORDS)
        points += W_SHORT_REQUEST.whenPresent(request && words <= REQUEST_WORDS)
        points += W_INITIAL_CONDITION.whenPresent(startsCondition)
        points += W_CONDITIONAL_CLAUSE.whenPresent(startsCondition && text.contains(','))
        points += W_INITIAL_NEGATION.whenPresent(negated && NEGATED.matchesAt(text, 0))
        points += W_OBLIGATION.whenPresent(obligation)
        points += W_SHORT_QUESTION.whenPresent(text.endsWith('?') && words in QUESTION_WORDS)
        points += W_SHORT_NUMBER.whenPresent(number && words in NUMBER_WORDS)
        return points
    }
}

private fun Int.whenPresent(present: Boolean) = if (present) this else 0

// Fitted coefficients for the phrase classifier.
private const val BIAS = -3687
private const val W_ACTION = 83
private const val W_DATE = 1704
private const val W_CHANGE = 805
private const val W_CONDITION = 551
private const val W_NEGATION = 893
private const val W_NUMBER = 683
private const val W_REQUEST = 2060
private const val W_QUESTION = 1912
private const val W_EMPHASIS = 0
private const val W_TINY_PHRASE = -36
private const val W_LONG_PHRASE = -2598
private const val W_DATED_ACTION = -181
private const val W_CONCRETE_CHANGE = 628
private const val W_NEGATED_ACTION = -115
private const val W_CONDITIONAL_ACTION = 449
private const val W_REQUESTED_ACTION = 565
private const val W_STATUS = 1825
private const val W_INITIAL_ACTION = 1663
private const val W_DATED_REQUEST = 281
private const val W_QUESTION_REQUEST = -86
private const val W_NUMBER_DATE = 92
private const val W_BRIEF_ACTION = 846
private const val W_CLOCK = 1250
private const val W_SCHEDULED_CLOCK = 709
private const val W_PAYMENT_NUMBER = 968
private const val W_PAYMENT_STATUS = 179
private const val W_SCHEDULE_CHANGE = 26
private const val W_CONDITIONAL_REQUEST = 616
private const val W_NEGATED_REQUEST = 218
private const val W_INITIAL_REQUEST = 599
private const val W_SCHEDULE_DATE = 73
private const val W_SCHEDULE_NUMBER = 795
private const val W_DIRECT_ACTION = 153
private const val W_BRIEF_COMMAND = 1835
private const val W_DATED_OBLIGATION = 493
private const val W_BRIEF_CHANGE = 1203
private const val W_LONG_REQUEST = 169
private const val W_LONG_CONDITION = -277
private const val W_STANDALONE = 163
private const val W_LINE_LENGTH = 284
private const val W_LINE_CUE = 96
private const val W_COMMAND = 1131
private const val W_SHORT_COMMAND = 931
private const val W_SHORT_REQUEST = 1444
private const val W_INITIAL_CONDITION = 1386
private const val W_CONDITIONAL_CLAUSE = 1572
private const val W_INITIAL_NEGATION = 1435
private const val W_OBLIGATION = 583
private const val W_SHORT_QUESTION = 1709
private const val W_SHORT_NUMBER = 923
