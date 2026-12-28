package com.otusfoss.mail.feature.subscriptions.data

import kotlinx.coroutines.flow.last
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** Later loads from servers that cut, lose, or reuse what the last scan knew. */
class SubscriptionsRescanServerTest : RescanFixture() {
    @Test
    fun aServerThatCutsTheIdsIsAskedForTheRest() =
        runTest {
            server.emails += (0 until 250).map { mail(it) }
            load()
            server.maxIds = 60
            assertSameAsAFirstLoad()
        }

    @Test
    fun aServerWithHeaderConditionsIsAskedForNewslettersOnly() =
        runTest {
            server.ignoresHeaders = false
            server.emails += (0 until 250).map { mail(it) }
            load()
            server.requests = 0
            assertSameAsAFirstLoad()
            server.requests = 0
            load()
            assertEquals(1, server.requests)
        }

    @Test
    fun idsThatNameOtherMailAreReadAgain() =
        runTest {
            server.emails += (0 until 160).map { mail(it) }
            load()
            // Set up again: the ids start over, and the server happens to know the old state.
            server.emails.clear()
            server.emails += (0 until 160).map { mail(it + 1, id = "m$it") }
            assertSameAsAFirstLoad()
        }

    @Test
    fun aForgottenStateReadsAllMailAgain() =
        runTest {
            server.emails += (0 until 160).map { mail(it) }
            load()
            server.states.clear()
            server.changed()
            server.read.clear()
            load()
            assertEquals(160, server.read.size)
            assertSameAsAFirstLoad()
        }

    @Test
    fun aServerThatCutsTheIdsSilentlyIsAskedForTheRest() =
        runTest {
            server.emails += (0 until 1_300).map { mail(it) }
            load()
            server.maxIds = 500
            server.silently = true
            server.requests = 0
            server.read.clear()
            load()
            // The header query, and three pages of ids.
            assertEquals(4, server.requests)
            assertEquals(emptyList(), server.read)
            assertSameAsAFirstLoad()
        }

    @Test
    fun withoutATotalAnEmptyPageIsTheEnd() =
        runTest {
            server.emails += (0 until 1_300).map { mail(it) }
            load()
            server.maxIds = 500
            server.silently = true
            server.counts = false
            server.requests = 0
            server.read.clear()
            load()
            assertEquals(5, server.requests)
            assertEquals(emptyList(), server.read)
            assertSameAsAFirstLoad()
        }

    @Test
    fun aServerThatGivesFewerIdsThanItCountsIsReadInFull() =
        runTest {
            server.emails += (0 until 250).map { mail(it) }
            load()
            server.maxIds = 0
            server.silently = true
            // The full scan gets nothing either, so its two requests are what shows that it ran.
            server.requests = 0
            load()
            assertEquals(4, server.requests)
        }

    @Test
    fun smallNamedPagesEndWhereTheFullScanEnds() =
        runTest {
            server.maxIds = 10
            server.emails += (0 until 250).map { mail(it) }
            load()
            server.read.clear()
            load()
            assertEquals(emptyList(), server.read)
            assertSameAsAFirstLoad()
        }
}
