package com.otusfoss.mail

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.dateformat.formatLongDay
import com.otusfoss.core.settings.domain.changelogDays
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/** Settings › Changelog with the file this build carries. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class ChangelogTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val lines = File("../shared/src/commonMain/composeResources/files/changelog.txt").readLines()

    @Test
    fun everyLineOfTheFileIsAChange() {
        assertTrue(lines.isNotEmpty())
        val unread =
            lines.filter { line ->
                changelogDays(line)
                    .singleOrNull()
                    ?.changes
                    ?.single()
                    ?.changes
                    ?.size != 1
            }
        assertEquals(emptyList<String>(), unread)
        val days = changelogDays(lines.joinToString("\n")).map { it.date.toString() }
        assertEquals(lines.map { it.substringBefore(' ') }.distinct(), days)
    }

    @Test
    fun thePageOpensOnTheNewestDayAndScrollsToTheOldest() {
        compose.openSettings()
        compose.tapRow("Changelog")
        compose.waitUntilAtLeastOneExists(hasText(heading(lines.first())))
        compose.onNodeWithText(heading(lines.first())).assertIsDisplayed()

        val oldest =
            changelogDays(lines.last())
                .single()
                .changes
                .single()
                .changes
                .single()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(oldest))
        compose.onNodeWithText(oldest).assertIsDisplayed()

        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Appearance").assertExists()
    }

    private fun heading(line: String): String =
        DateFormatter().formatLongDay(changelogDays(line).single().date, withYear = true, withWeekday = false)
}
