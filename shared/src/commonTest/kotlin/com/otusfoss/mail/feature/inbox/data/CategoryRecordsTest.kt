package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.mail.core.cache.CacheKind
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.categories.domain.CategoryVerdict
import com.otusfoss.mail.core.categories.domain.MailCategory
import com.otusfoss.mail.core.mail.EmailAddress
import com.otusfoss.mail.core.mail.EmailBodyPart
import com.otusfoss.mail.core.mail.EmailBodyValue
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.mail.objects
import com.otusfoss.mail.core.mail.putObject
import com.otusfoss.mail.feature.inbox.domain.category.CLASSIFIER_VERSION
import com.otusfoss.mail.feature.inbox.domain.category.SenderDirectory
import kotlinx.coroutines.test.runTest
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals

/** Verdicts kept beside each email, made again for a new classifier, and none while categories are off. */
class CategoryRecordsTest {
    private val cache = InMemoryMailCache()

    private val sale =
        EmailObject(
            id = "e1",
            receivedAt = "2026-11-01T09:00:00Z",
            from = listOf(EmailAddress(email = "hello@brand.example")),
            subject = "30% off this weekend",
            listUnsubscribe = listOf("https://brand.example/u/1"),
        )

    private val receipt =
        EmailObject(
            id = "e2",
            receivedAt = "2026-11-02T09:00:00Z",
            from = listOf(EmailAddress(email = "orders@shop.example")),
            subject = "Thanks for shopping with us",
        )

    private fun records(
        senders: SenderDirectory = SenderDirectory.Empty,
        enabled: Boolean = true,
    ) = CategoryRecords({ senders }, { enabled }, EmptyCoroutineContext)

    /** The verdicts of [emails], which the cache holds. */
    private suspend fun CategoryRecords.verdictsOf(
        vararg emails: EmailObject,
        verified: Set<String> = emptySet(),
    ): Map<String, CategoryVerdict> {
        cache.write(LOGIN) { emails.forEach { putObject(CacheKind.Email, it.id, EmailObject.serializer(), it) } }
        return verdicts(cache, LOGIN, emails.map { it.id }, verified)
    }

    @Test
    fun verdictsAreSavedBesideTheEmail() =
        runTest {
            val verdicts = records().verdictsOf(sale, receipt)
            assertEquals(MailCategory.Newsletters, verdicts["e1"]?.category)
            val automated = verdicts["e2"]?.category
            assertEquals(MailCategory.Notifications, automated, "orders@ is automated, and the subject names no order")
            val saved = cache.objects(LOGIN, CacheKind.Category, StoredCategory.serializer(), listOf("e1", "e2"))
            assertEquals(verdicts, saved.mapValues { (_, stored) -> stored.verdict("$CLASSIFIER_VERSION.0") })
        }

    @Test
    fun aNewSenderListClassifiesAgain() =
        runTest {
            records().verdictsOf(receipt)
            val listed = SenderDirectory.parse("version 2\ntransactions shop.example")
            val again = records(listed).verdictsOf(receipt, verified = setOf("e2"))
            assertEquals(MailCategory.Transactions, again["e2"]?.category)
            assertEquals("$CLASSIFIER_VERSION.2", again["e2"]?.version)
        }

    @Test
    fun aSavedVerdictThisVersionCannotReadIsMadeAgain() =
        runTest {
            val unknown = StoredCategory("$CLASSIFIER_VERSION.0", "forums")
            cache.write(LOGIN) { putObject(CacheKind.Category, "e1", StoredCategory.serializer(), unknown) }
            assertEquals(MailCategory.Newsletters, records().verdictsOf(sale)["e1"]?.category)
        }

    @Test
    fun anOpenedBodysMarkupDecides() =
        runTest {
            val markup = """<script type="application/ld+json">{"@type": "Order", "orderNumber": "1"}</script>"""
            val body =
                EmailObject(
                    id = "e2",
                    receivedAt = receipt.receivedAt,
                    htmlBody = listOf(EmailBodyPart(partId = "1", type = "text/html")),
                    bodyValues = mapOf("1" to EmailBodyValue(markup)),
                )
            cache.write(LOGIN) { putObject(CacheKind.Body, "e2", EmailObject.serializer(), body) }
            val verdict = records().verdictsOf(receipt)["e2"]
            assertEquals(MailCategory.Transactions, verdict?.category)
        }

    @Test
    fun aListedSenderCountsOnlyAfterADmarcPass() =
        runTest {
            val listed = records(SenderDirectory.parse("version 2\ntransactions shop.example"))
            val spoofed = listed.verdictsOf(receipt)["e2"]
            assertEquals(MailCategory.Notifications, spoofed?.category, "Without DMARC orders@ is only automated")
        }

    @Test
    fun aVerdictStaysPutWhileMailRuns() =
        runTest {
            val running = records()
            assertEquals(MailCategory.Notifications, running.verdictsOf(receipt)["e2"]?.category)
            val markup = """<script type="application/ld+json">{"@type": "Order"}</script>"""
            val body =
                EmailObject(
                    id = "e2",
                    receivedAt = "2026-11-02T09:00:00Z",
                    htmlBody = listOf(EmailBodyPart(partId = "1", type = "text/html")),
                    bodyValues = mapOf("1" to EmailBodyValue(markup)),
                )
            cache.write(LOGIN) {
                putObject(CacheKind.Body, "e2", EmailObject.serializer(), body)
                remove(CacheKind.Category, listOf("e2"))
            }
            val opened = running.verdictsOf(receipt)["e2"]
            assertEquals(MailCategory.Notifications, opened?.category, "Opening a message does not move it")
            val nextStart = records().verdictsOf(receipt)["e2"]
            assertEquals(MailCategory.Transactions, nextStart?.category)
        }

    @Test
    fun anEmailWithAVerdictIsNotReadAgain() =
        runTest {
            val running = records()
            running.verdictsOf(sale)
            val reads = mutableListOf<CacheKind>()
            val watched =
                object : MailCache by cache {
                    override suspend fun read(
                        loginId: String,
                        kind: CacheKind,
                        ids: Collection<String>,
                    ) = cache.read(loginId, kind, ids).also { if (ids.isNotEmpty()) reads += kind }
                }
            assertEquals(setOf("e1"), running.verdicts(watched, LOGIN, listOf("e1")).keys)
            assertEquals(emptyList(), reads, "The running app knows the verdict")
            assertEquals(setOf("e1"), records().verdicts(watched, LOGIN, listOf("e1")).keys)
            assertEquals(listOf(CacheKind.Category), reads, "The next start reads only the saved verdict")
        }

    @Test
    fun nothingIsClassifiedWhileCategoriesAreOff() =
        runTest {
            assertEquals(emptyMap(), records(enabled = false).verdictsOf(sale))
            assertEquals(emptyMap(), cache.read(LOGIN, CacheKind.Category, listOf("e1")))
        }

    private companion object {
        const val LOGIN = "ada"
    }
}
