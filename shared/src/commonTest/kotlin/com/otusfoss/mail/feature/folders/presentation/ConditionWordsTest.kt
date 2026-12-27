package com.otusfoss.mail.feature.folders.presentation

import com.otusfoss.core.designsystem.mail.folders.components.RuleChipLine
import com.otusfoss.mail.feature.folders.domain.Condition
import kotlin.test.Test
import kotlin.test.assertEquals

class ConditionWordsTest {
    @Test
    fun aSizeBetweenWholeUnitsKeepsItsFraction() =
        assertEquals(
            RuleChipLine("Size", words(faint("over "), lit("1.5 MB"))),
            Condition.Size(over = true, bytes = 1_572_864).chipLine { null },
        )
}
