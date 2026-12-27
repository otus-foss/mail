package com.otusfoss.mail.feature.folders.presentation

import com.otusfoss.core.designsystem.mail.folders.components.RuleChipLine
import com.otusfoss.core.designsystem.mail.folders.components.RuleChipValue
import com.otusfoss.core.designsystem.mail.folders.components.RuleSegment
import com.otusfoss.core.designsystem.mail.folders.components.RuleSegmentStyle
import com.otusfoss.mail.feature.folders.domain.AddressField
import com.otusfoss.mail.feature.folders.domain.AddressMatch
import com.otusfoss.mail.feature.folders.domain.FolderRule
import com.otusfoss.mail.feature.folders.domain.HeaderOperator
import com.otusfoss.mail.feature.folders.domain.RuleCondition
import com.otusfoss.mail.feature.folders.domain.TextField
import com.otusfoss.mail.feature.folders.domain.TextOperator
import com.otusfoss.mail.feature.folders.domain.TimeRange
import com.otusfoss.mail.feature.folders.domain.WEEKDAYS
import com.otusfoss.mail.feature.folders.domain.WEEKEND
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals

/** Every example on the "Every kind of rule" board. */
class RuleChipTextTest {
    private fun dim(text: String) = RuleSegment(text, RuleSegmentStyle.Dim)

    private fun bright(text: String) = RuleSegment(text, RuleSegmentStyle.Bright)

    private fun accent(text: String) = RuleSegment(text, RuleSegmentStyle.Accent)

    private fun assertChip(
        condition: RuleCondition,
        label: String,
        vararg segments: RuleSegment,
    ) = assertEquals(RuleChipLine(label, RuleChipValue(segments.toList())), condition.chipLine())

    private fun address(
        field: AddressField,
        match: AddressMatch,
        negated: Boolean = false,
    ) = RuleCondition.Address(field, match, negated)

    @Test
    fun senderAndRecipient() {
        val jana = "jana@website-agency.example"
        assertChip(
            address(AddressField.From, AddressMatch.Exact(jana)),
            "From",
            bright(jana),
        )
        assertChip(
            address(AddressField.From, AddressMatch.Domain("website-agency.example")),
            "From",
            bright("@website-agency.example"),
        )
        assertChip(
            address(AddressField.From, AddressMatch.LocalPart("billing")),
            "From",
            bright("billing@"),
            dim(" any domain"),
        )
        val projects = "projects@rubylabs.design"
        assertChip(
            address(AddressField.To, AddressMatch.Exact(projects)),
            "To",
            bright(projects),
        )
        val team = "team@rubylabs.design"
        assertChip(address(AddressField.Cc, AddressMatch.Exact(team)), "Cc", bright(team))
    }

    @Test
    fun subjectHeadersAndBody() {
        assertChip(
            RuleCondition.Text(TextField.Subject, TextOperator.Contains, "Website"),
            "Subject",
            dim("contains "),
            bright("“Website”"),
        )
        assertChip(
            RuleCondition.Text(TextField.Subject, TextOperator.StartsWith, "[Acme]"),
            "Subject",
            dim("starts with "),
            bright("“[Acme]”"),
        )
        assertChip(
            RuleCondition.Text(TextField.Subject, TextOperator.Matches, "Invoice #*"),
            "Subject",
            dim("matches "),
            bright("“Invoice #"),
            accent("*"),
            bright("”"),
        )
        assertChip(
            RuleCondition.Header("X-Project", HeaderOperator.Is, "website"),
            "Header",
            bright("X-Project"),
            dim(" is "),
            bright("website"),
        )
        assertChip(
            RuleCondition.MailingList("releases.github.example"),
            "List",
            bright("releases.github.example"),
        )
        assertChip(
            RuleCondition.Text(TextField.Body, TextOperator.Contains, "project code WS-24"),
            "Body",
            dim("contains "),
            bright("“project code WS-24”"),
        )
    }

    @Test
    fun sizeTimeAndSpam() {
        assertChip(
            RuleCondition.Size(over = true, bytes = 10L * 1024 * 1024),
            "Size",
            dim("over "),
            bright("10 MB"),
        )
        assertChip(
            RuleCondition.Size(over = true, bytes = 1_572_864),
            "Size",
            dim("over "),
            bright("1.5 MB"),
        )
        assertChip(
            RuleCondition.When(WEEKDAYS, TimeRange(LocalTime(9, 0), LocalTime(18, 0)), outside = true),
            "When",
            dim("outside "),
            bright("9:00–18:00"),
            dim(" · weekdays"),
        )
        assertChip(RuleCondition.When(WEEKEND), "When", bright("Weekends"))
        assertChip(RuleCondition.Spam(5), "Spam", bright("Likely spam"), dim(" · score 5+"))
    }

    @Test
    fun combining() {
        assertChip(
            RuleCondition.Text(TextField.Subject, TextOperator.Contains, "Unsubscribe", negated = true),
            "Subject",
            dim("doesn't contain "),
            bright("“Unsubscribe”"),
        )
        val group =
            FolderRule(
                listOf(
                    address(AddressField.From, AddressMatch.Domain("website-agency.example")),
                    RuleCondition.Text(TextField.Subject, TextOperator.Contains, "Invoice"),
                    RuleCondition.Size(over = true, bytes = 1024L * 1024),
                ),
            )
        assertEquals(
            listOf(
                listOf(bright("@website-agency.example")),
                listOf(dim("contains "), bright("“Invoice”")),
                listOf(dim("over "), bright("1 MB")),
            ),
            group.chipLines().map { it.value.segments },
        )
        assertEquals(listOf("From", "Subject", "Size"), group.chipLines().map { it.label })
    }

    @Test
    fun negationWords() {
        val jana = "jana@x.example"
        assertEquals(
            listOf(dim("isn't from "), bright(jana)),
            address(AddressField.From, AddressMatch.Exact(jana), negated = true).chipLine().value.segments,
        )
        assertEquals(
            listOf(dim("isn't "), bright(jana)),
            address(AddressField.To, AddressMatch.Exact(jana), negated = true).chipLine().value.segments,
        )
        assertEquals(
            listOf(bright("X-Project"), dim(" isn't "), bright("website")),
            RuleCondition
                .Header("X-Project", HeaderOperator.Is, "website", negated = true)
                .chipLine()
                .value.segments,
        )
        assertEquals(
            "“Invoice #*”",
            RuleCondition
                .Text(TextField.Subject, TextOperator.Matches, "Invoice #*")
                .chipLine()
                .value.text
                .removePrefix("matches "),
        )
    }
}
