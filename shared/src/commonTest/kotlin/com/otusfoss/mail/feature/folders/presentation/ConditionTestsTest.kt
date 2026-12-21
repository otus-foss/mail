package com.otusfoss.mail.feature.folders.presentation

import com.otusfoss.mail.feature.folders.domain.Condition
import kotlin.test.Test
import kotlin.test.assertEquals

/** The ways a condition can test its value, worded with their opposites instead of a switch. */
class ConditionTestsTest {
    private fun labels(form: ConditionForm) = form.tests.map { it.testLabel }

    @Test
    fun textListsEachMatchBeforeItsOpposite() {
        assertEquals(
            listOf("Is", "Isn't", "Contains", "Doesn't contain", "Starts with", "Doesn't start with") +
                listOf("Matches pattern", "Doesn't match pattern", "Matches regex", "Doesn't match regex"),
            labels(ConditionForm(ConditionKind.Subject)),
        )
    }

    @Test
    fun otherKindsHaveTwoTests() {
        assertEquals(listOf("Is", "Isn't"), labels(ConditionForm(ConditionKind.From)))
        assertEquals(listOf("In my contacts", "Not in my contacts"), labels(ConditionForm(ConditionKind.KnownSender)))
        assertEquals(listOf("Over", "Under"), labels(ConditionForm(ConditionKind.Size)))
    }

    @Test
    fun aSavedNegatedSizeKeepsItsTestUntilAnotherIsPicked() {
        val form = ConditionForm.of(Condition.Not(Condition.Size(over = true, bytes = 1024)))
        assertEquals(listOf("Over", "Under", "Not over"), labels(form))
        assertEquals(form, form.tests.last())
        assertEquals(Condition.Size(over = false, bytes = 1024), form.tests[1].condition)
    }

    @Test
    fun anotherKindKeepsTheValueButNotTheOpposite() {
        val form = ConditionForm(ConditionKind.From, "5", negated = true)
        assertEquals(form, form.withKind(ConditionKind.From))
        assertEquals("Over", form.withKind(ConditionKind.Size).testLabel)
        assertEquals("5", form.withKind(ConditionKind.Size).value)
    }

    @Test
    fun everyTestSurvivesSavingAndOpening() {
        val forms = ConditionKind.entries.map { ConditionForm(it, sample(it), header = "X-Reason") }
        forms.flatMap { it.tests }.forEach { test ->
            val opened = ConditionForm.of(test.condition)
            assertEquals(test.testLabel, opened.testLabel)
            assertEquals(test.condition, opened.condition)
        }
    }

    private fun sample(kind: ConditionKind) =
        when (kind) {
            ConditionKind.From, ConditionKind.To, ConditionKind.Cc -> "ada@example.org"
            ConditionKind.Size -> "5"
            else -> "text"
        }
}
