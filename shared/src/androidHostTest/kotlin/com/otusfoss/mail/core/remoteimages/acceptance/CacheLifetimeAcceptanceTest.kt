package com.otusfoss.mail.core.remoteimages.acceptance

import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.mail.core.remoteimages.domain.ImageState
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.testing.relay.ImageRelayPipeline
import com.otusfoss.mail.testing.relay.ImageRelayPipeline.Companion.ADA
import com.otusfoss.mail.testing.relay.ImageRelayPipeline.Companion.image
import com.otusfoss.mail.testing.relay.ImageRelayPipeline.Companion.mail
import com.otusfoss.mail.testing.relay.RecordingImageHost
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * mail#152 check 5, through the whole relay route: cached images survive a restart, belong to one
 * account, go with it, and a fetch that finishes after the removal cannot bring them back.
 */
@RunWith(RobolectricTestRunner::class)
class CacheLifetimeAcceptanceTest {
    private val bob = JmapLogin(BOB, "https://mail.example.com/jmap/session", "bob@example.com", "Bob")
    private val pipeline = ImageRelayPipeline(others = listOf(bob))

    @AfterTest
    fun close() = pipeline.close()

    @Test
    fun cachedImagesSurviveARestartAndStayWithTheirAccount() =
        runBlocking {
            prefetched("m1", "a.png")
            assertNull(pipeline.app.cache.read(BOB, image("a.png")))

            pipeline.restart()

            assertEquals(mapOf(image("a.png") to ImageState.Cached), pipeline.states("m1"))
            assertContentEquals(
                RecordingImageHost.IMAGE,
                pipeline.app.cache
                    .read(ADA, image("a.png"))
                    ?.bytes,
            )
            assertNull(pipeline.app.cache.read(BOB, image("a.png")))
            assertEquals(
                emptyMap(),
                pipeline.app.images
                    .states(MessageKey(BOB, "m1"))
                    .first(),
            )
            assertEquals(1, pipeline.host.requests.size)
        }

    @Test
    fun removingTheAccountDeletesItsImagesOnly() =
        runBlocking<Unit> {
            prefetched("m1", "a.png")
            pipeline.app.images.loadNow(MessageKey(BOB, "m1"), listOf(image("a.png")))
            assertNotNull(pipeline.app.cache.read(BOB, image("a.png")))

            // What removing an account does: forget before and after the login goes.
            pipeline.app.prefetcher.forget(ADA)
            pipeline.logins.remove(ADA)
            pipeline.app.prefetcher.forget(ADA)
            pipeline.restart()

            assertFalse(pipeline.folderOf(ADA).exists())
            assertEquals(emptyMap(), pipeline.states("m1"))
            assertNull(pipeline.app.cache.read(ADA, image("a.png")))
            assertNotNull(pipeline.app.cache.read(BOB, image("a.png")))
        }

    @Test
    fun aFetchThatFinishesAfterTheRemovalKeepsNothing() =
        runBlocking {
            pipeline.start()
            pipeline.discover(mail("m1", "late.png"))
            // The login goes while the image downloads, before removal forgets anything, so only the
            // cache's own check of the saved logins can refuse the write that follows.
            pipeline.host.during = { request -> if (request.target == "/late.png") pipeline.logins.remove(ADA) }

            pipeline.runDue()
            val leftAfterTheFetch = pipeline.folderOf(ADA).exists()
            pipeline.restart()

            assertEquals(listOf("/late.png"), pipeline.host.targets)
            assertFalse(leftAfterTheFetch)
            assertNull(pipeline.app.cache.read(ADA, image("late.png")))
        }

    /** Ada's message [id] with the image [name], found and fetched in the background. */
    private suspend fun prefetched(
        id: String,
        name: String,
    ) {
        pipeline.start()
        pipeline.discover(mail(id, name))
        pipeline.runDue()
        assertEquals(mapOf(image(name) to ImageState.Cached), pipeline.states(id))
    }

    private companion object {
        const val BOB = "bob"
    }
}
