package com.otusfoss.mail.feature.read.data

import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.testing.DOWNLOAD_SESSION
import com.otusfoss.mail.testing.adaConnections
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Which bodies come ahead of their opening, by the size of their text alone. */
class PrefetchSizeTest {
    private val requests = mutableListOf<String>()

    /** Whether the body of a mail with [parts], its `textBody` and `htmlBody`, is fetched ahead. */
    private suspend fun comesAhead(parts: String): Boolean {
        val connections =
            adaConnections(DOWNLOAD_SESSION) { request ->
                requests += request
                val email = if ("bodyValues" in request) """{"id":"e1"}""" else """{"id":"e1",$parts}"""
                """{"methodResponses":[["Email/get",{"state":"e","list":[$email]},"c0"]]}"""
            }
        JmapMessageBodies(connections, InMemoryMailCache()).prefetch(listOf(OPENED_MESSAGE))
        return requests.any { "bodyValues" in it }
    }

    private fun part(
        id: String,
        size: Long,
        type: String = "text/plain",
    ) = """{"partId":"$id","type":"$type","size":$size}"""

    @Test
    fun shortTextComesHoweverLargeTheFilesBesideIt() =
        runTest {
            val parts = """"textBody":[${part("1", 2_000)}],"htmlBody":[${part("2", 10_000_000, "image/png")}]"""

            assertTrue(comesAhead(parts))
            assertTrue("\"bodyProperties\":[\"partId\",\"type\",\"size\"]" in requests.first(), requests.first())
        }

    @Test
    fun aBodyComesWithoutTheContentOfAttachedTextFiles() =
        runTest {
            comesAhead(""""textBody":[${part("1", 2_000)}],"htmlBody":[]""")

            val body = requests.last()
            assertTrue("\"fetchTextBodyValues\":true" in body && "\"fetchHTMLBodyValues\":true" in body, body)
            assertTrue("fetchAllBodyValues" !in body, body)
        }

    @Test
    fun longTextWaitsUntilTheMailIsOpened() =
        runTest {
            val parts = """"textBody":[${part("1", 200_000)}],"htmlBody":[${part("2", 200_000, "text/html")}]"""

            assertEquals(false, comesAhead(parts))
        }

    @Test
    fun aPartThatIsBothBodiesCountsOnce() =
        runTest {
            val html = part("1", 200_000, "text/html")

            assertTrue(comesAhead(""""textBody":[$html],"htmlBody":[$html]"""))
        }

    @Test
    fun sizesAreAskedForNoMoreMailAtOnceThanTheServerTakes() =
        runTest {
            val core = "urn:ietf:params:jmap:core"
            val session = DOWNLOAD_SESSION.replace("\"$core\": {}", "\"$core\": {\"maxObjectsInGet\": 2}")
            val connections =
                adaConnections(session) { request ->
                    requests += request
                    """{"methodResponses":[["Email/get",{"state":"e","list":[]},"c0"]]}"""
                }

            JmapMessageBodies(connections, InMemoryMailCache())
                .prefetch((1..5).map { OPENED_MESSAGE.copy(emailId = "e$it") })

            assertEquals(3, requests.size)
        }

    @Test
    fun mailWithoutTextDoesNotCome() =
        runTest {
            assertEquals(false, comesAhead(""""textBody":[],"htmlBody":[]"""))
        }
}
