package com.otusfoss.mail.feature.folders.data

import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.core.messages.data.EmailChangeQueue
import com.otusfoss.mail.feature.folders.domain.AddressField
import com.otusfoss.mail.feature.folders.domain.AddressMatch
import com.otusfoss.mail.feature.folders.domain.FolderRule
import com.otusfoss.mail.feature.folders.domain.HeaderOperator
import com.otusfoss.mail.feature.folders.domain.RuleCondition
import com.otusfoss.mail.feature.folders.domain.TextField
import com.otusfoss.mail.feature.folders.domain.TextOperator
import com.otusfoss.mail.feature.folders.domain.WEEKEND
import com.otusfoss.mail.testing.UNCHANGED_MAILBOXES
import com.otusfoss.mail.testing.adaConnections
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ExistingMailTest {
    private val agency = RuleCondition.Address(AddressField.From, AddressMatch.Domain("agency.example"))

    @Test
    fun aRuleBecomesAnEmailQueryFilterInTheInboxAndArchive() {
        val rule =
            FolderRule(
                listOf(
                    agency,
                    RuleCondition.Text(TextField.Subject, TextOperator.Contains, "Invoice", negated = true),
                    RuleCondition.Size(over = true, bytes = 1000),
                    RuleCondition.MailingList("news.example"),
                ),
            )
        assertEquals(
            """{"operator":"AND","conditions":[""" +
                """{"operator":"OR","conditions":[{"inMailbox":"I"},{"inMailbox":"A"}]},""" +
                """{"from":"@agency.example"},{"operator":"NOT","conditions":[{"subject":"Invoice"}]},""" +
                """{"minSize":1001},{"header":["List-Id","<news.example>"]}]}""",
            emailFilter(rule, listOf("I", "A"))?.toJson().toString(),
        )
        val more =
            listOf(
                RuleCondition.Address(AddressField.Cc, AddressMatch.Exact("team@x.example")) to
                    """{"cc":"team@x.example"}""",
                RuleCondition.Text(TextField.Body, TextOperator.Contains, "WS-24") to """{"body":"WS-24"}""",
                RuleCondition.Header("X-Project", HeaderOperator.Contains, "web") to
                    """{"header":["X-Project","web"]}""",
                RuleCondition.Size(over = false, bytes = 500) to """{"maxSize":500}""",
                RuleCondition.Size(over = true, bytes = 0) to """{"minSize":1}""",
                RuleCondition.Size(over = false, bytes = 0) to """{"maxSize":0}""",
                RuleCondition.Size(over = true, bytes = Long.MAX_VALUE - 1) to
                    """{"minSize":9223372036854775807}""",
            )
        more.forEach { (condition, filter) ->
            val expected = """{"operator":"AND","conditions":[{"inMailbox":"I"},$filter]}"""
            assertEquals(expected, emailFilter(FolderRule(condition), listOf("I"))?.toJson().toString())
        }
    }

    @Test
    fun anEmptyMailboxScopeKeepsItsEmptyOrCondition() {
        assertEquals(
            """{"operator":"AND","conditions":[{"operator":"OR","conditions":[]},{"from":"@agency.example"}]}""",
            emailFilter(FolderRule(agency), emptyList())?.toJson().toString(),
        )
    }

    @Test
    fun conditionsJmapCannotFilterHideTheCount() {
        listOf(
            RuleCondition.When(WEEKEND),
            RuleCondition.Spam(5),
            RuleCondition.Address(AddressField.From, AddressMatch.LocalPart("billing")),
            RuleCondition.Text(TextField.Subject, TextOperator.StartsWith, "[Acme]"),
            RuleCondition.Text(TextField.Subject, TextOperator.Matches, "Invoice #*"),
            RuleCondition.Header("X-Project", HeaderOperator.Is, "website"),
            RuleCondition.Text(TextField.Subject, TextOperator.StartsWith, "[Acme]", negated = true),
            RuleCondition.Header("X-Project", HeaderOperator.Contains, "web", negated = true),
            RuleCondition.MailingList("news.example", negated = true),
        ).forEach { assertNull(emailFilter(FolderRule(listOf(agency, it)), listOf("I")), "$it") }
    }

    @Test
    fun theCountComesFromTheQueryTotalAndMatchesMoveInBatches() =
        runTest {
            val calls = mutableListOf<String>()
            val connections =
                adaConnections(SESSION) { body ->
                    calls += body
                    val reply =
                        when {
                            "Mailbox/changes" in body -> UNCHANGED_MAILBOXES
                            "Mailbox/get" in body -> MAILBOXES
                            "calculateTotal" in body -> """["Email/query", {"ids": ["e1"], "total": 14}, "c0"]"""
                            "Email/query" in body && "\"inMailbox\":\"I\"" in body -> inboxPage()
                            "Email/query" in body -> """["Email/query", {"ids": []}, "c0"]"""
                            else -> moved(body)
                        }
                    """{"methodResponses": [$reply]}"""
                }
            val cache = InMemoryMailCache()
            val changes = EmailChangeQueue(connections, cache, store = null)
            val repository = JmapFolderRuleRepository(connections, Mailboxes(cache), changes, cache)
            assertEquals(14, repository.existingCount("ada", "P", FolderRule(agency)))
            val count = calls.last()
            assertTrue(
                "\"inMailbox\":\"I\"" in count && "\"inMailbox\":\"A\"" in count && "\"operator\":\"OR\"" in count,
            )
            assertEquals(3, repository.moveExisting("ada", "P", FolderRule(agency)))
            val sets = calls.filter { "Email/set" in it }
            assertEquals(2, sets.size)
            assertTrue("\"mailboxIds/I\":null" in sets.first() && "\"mailboxIds/P\":true" in sets.first(), sets.first())
            assertNull(repository.existingCount("ada", "P", FolderRule(RuleCondition.Spam(5))))
        }

    // The Inbox emails that still match, for the batch move test.
    private var left = 3

    /** The next page of the Inbox, while [left] of its emails still match. */
    private fun inboxPage(): String {
        val ids = (1..minOf(left, 2)).map { "\"i$left$it\"" }
        return """["Email/query", {"ids": $ids}, "c0"]"""
    }

    /** Moves the emails an `Email/set` names out of the matching ones. */
    private fun moved(body: String): String {
        val ids = Regex("\"(i\\d+)\":").findAll(body).map { it.groupValues[1] }.toList()
        left -= ids.size
        val updated = ids.joinToString { "\"$it\": null" }
        return """["Email/set", {"newState": "e", "updated": {$updated}}, "c0"]"""
    }

    private companion object {
        const val MAILBOXES = """["Mailbox/get", {"state": "m", "list": [{"id": "I", "role": "inbox"},
                                {"id": "A", "role": "archive"}, {"id": "P"}]}, "c0"]"""
        const val SESSION =
            """{"capabilities": {"urn:ietf:params:jmap:core": {"maxObjectsInSet": 2}, "urn:ietf:params:jmap:mail": {}},
            "accounts": {"d1": {"name": "Ada", "accountCapabilities": {"urn:ietf:params:jmap:mail": {}}}},
            "primaryAccounts": {"urn:ietf:params:jmap:mail": "d1"}, "username": "ada@example.org",
            "apiUrl": "/jmap/", "downloadUrl": "/download/{blobId}", "uploadUrl": "/upload/{accountId}/"}"""
    }
}
