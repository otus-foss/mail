package com.otusfoss.mail

import androidx.compose.ui.unit.IntSize
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.CountDownLatch

/**
 * An open PDF outlives the sandbox's process, which Android may end at any time, without ever
 * repeating the page that ended one.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class PdfSandboxRecoveryTest {
    private val app = ApplicationProvider.getApplicationContext<OtusMailApplication>()
    private val source = File(app.cacheDir, "ticket.pdf").apply { writeText("%PDF-1.4") }

    private fun opened(sandbox: FakeSandbox) = app.answering(sandbox) { checkNotNull(openPdf(app, source)) }

    private fun PdfPagedFile.draw(
        index: Int,
        sandbox: FakeSandbox,
    ) = app.answering(sandbox) { render(index, IntSize(10, 20)) }

    private fun bound() = shadowOf(app).boundServiceConnections.size

    @Test
    fun aSandboxThatDiedBetweenRendersIsReplaced() {
        val first = FakeSandbox(pages = 3)
        val second = FakeSandbox(pages = 3)
        val file = opened(first)
        assertNotNull(file.draw(0, first))

        first.dead = true

        assertNotNull(file.draw(1, second))
        assertNotNull(file.draw(2, second))
        assertEquals(listOf(1, 2), second.drawn)
        assertEquals("The first page shapes are kept", emptyList<Int>(), second.batches)
        assertEquals(1, bound())
        file.close()
        assertEquals(0, bound())
    }

    @Test
    fun aPageThatCrashedTheSandboxStaysBlankWhileOthersDraw() {
        val first = FakeSandbox(pages = 3) { die() }
        val second = FakeSandbox(pages = 3)
        val file = opened(first)

        assertNull(file.draw(1, first))
        assertEquals("Ended at once, so Android does not restart it", 0, bound())
        assertNull(file.draw(1, second))
        assertEquals(0, bound())
        assertNotNull(file.draw(2, second))
        assertNull(file.draw(1, second))
        assertEquals(listOf(2), second.drawn)
    }

    @Test
    fun aPageThatCrashesAfterItsCallerGaveUpStaysBlankToo() {
        val release = CountDownLatch(1)
        val first =
            FakeSandbox(pages = 2) {
                release.hold()
                die()
            }
        val second = FakeSandbox(pages = 2)
        val file = opened(first)

        app.answering(first) {
            val drawing = async(Dispatchers.Default) { file.render(0, IntSize(10, 20)) }
            while (first.drawn.isEmpty()) delay(1)
            drawing.cancel()
            release.countDown()
            drawing.join()
        }

        assertNull(file.draw(0, second))
        assertEquals(emptyList<Int>(), second.drawn)
    }

    @Test
    fun closingWhileTheFileReopensStartsNothingMore() {
        val release = CountDownLatch(1)
        val first = FakeSandbox(pages = 3)
        val second = FakeSandbox(pages = 3, onOpen = { release.hold() })
        val file = opened(first)
        first.dead = true

        val page =
            app.answering(second) {
                val drawing = async(Dispatchers.Default) { file.render(0, IntSize(10, 20)) }
                while (second.opening.count > 0) delay(1)
                file.close()
                release.countDown()
                drawing.await()
            }

        assertNull(page)
        assertEquals(emptyList<Int>(), second.drawn)
        val third = FakeSandbox(pages = 3)
        assertNull(file.draw(0, third))
        assertEquals(1L, third.opening.count)
        assertEquals(0, bound())
    }

    @Test
    fun aReopeningThatItsCallerGaveUpIsStartedAfresh() {
        val release = CountDownLatch(1)
        val first = FakeSandbox(pages = 3)
        val second = FakeSandbox(pages = 3, onOpen = { release.hold() })
        val file = opened(first)
        first.dead = true

        app.answering(second) {
            val drawing = async(Dispatchers.Default) { file.render(0, IntSize(10, 20)) }
            while (second.opening.count > 0) delay(1)
            drawing.cancel()
            release.countDown()
            drawing.join()
        }

        assertEquals(0, bound())
        assertNotNull(file.draw(0, FakeSandbox(pages = 3)))
        assertEquals(1, bound())
    }

    @Test
    fun aFileThatChangedOrIsGoneDrawsNothing() {
        val first = FakeSandbox(pages = 3)
        val file = opened(first)
        first.dead = true

        val changed = FakeSandbox(pages = 2)
        assertNull(file.draw(0, changed))
        assertEquals(emptyList<Int>(), changed.drawn)
        assertEquals(0, bound())

        source.delete()
        val after = FakeSandbox(pages = 3)
        assertNull(file.draw(0, after))
        assertEquals(1L, after.opening.count)
        assertEquals(0, bound())
    }
}
