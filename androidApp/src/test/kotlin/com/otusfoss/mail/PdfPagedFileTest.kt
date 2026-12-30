package com.otusfoss.mail

import android.os.RemoteException
import androidx.compose.ui.unit.IntSize
import androidx.core.graphics.createBitmap
import androidx.test.core.app.ApplicationProvider
import com.otusfoss.mail.feature.read.presentation.MAX_SIDE
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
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
 * Mail's side of the PDF sandbox, against a stand-in for its process. Robolectric draws no PDF, so
 * the renderer itself is checked on a device. It cannot bind an isolated instance either, which
 * Android 10 added, so these run below it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class PdfPagedFileTest {
    private val app = ApplicationProvider.getApplicationContext<OtusMailApplication>()
    private val source = File(app.cacheDir, "ticket.pdf").apply { writeText("%PDF-1.4") }

    private fun unbound() = shadowOf(app).unboundServiceConnections.size

    @Test
    fun pagesArriveInBatchesAndCloseUnbinds() {
        val sandbox = FakeSandbox(pages = 600)

        val opened = app.answering(sandbox) { checkNotNull(openPdf(app, source)) }

        assertEquals(600, opened.pageRatios.size)
        assertEquals(listOf(0, 256, 512), sandbox.batches)
        assertNotNull(app.answering(sandbox) { opened.render(599, IntSize(10, 20)) })
        assertNull(app.answering(sandbox) { opened.render(600, IntSize(10, 20)) })
        assertEquals(0, unbound())
        opened.close()
        opened.close()
        assertEquals(1, unbound())
        assertNull(app.answering(sandbox) { opened.render(0, IntSize(10, 20)) })
    }

    @Test
    fun aFileWithoutPagesLeavesNothingBound() {
        assertNull(app.answering(FakeSandbox(pages = 0)) { openPdf(app, source) })

        assertEquals(1, unbound())
    }

    @Test
    fun aFailingOrLyingSandboxGivesNoPage() {
        val failing = FakeSandbox(pages = 1) { throw RemoteException("failed") }
        val huge = FakeSandbox(pages = 1) { createBitmap(MAX_SIDE + 1, 1) }

        listOf(failing, huge).forEach { sandbox ->
            val page = app.answering(sandbox) { openPdf(app, source)?.render(0, IntSize(10, 10)) }

            assertNull(page)
        }
    }

    @Test
    fun cancellingAnOpenThatHangsUnbinds() {
        val release = CountDownLatch(1)
        val sandbox = FakeSandbox(pages = 1, onOpen = { release.hold() })

        app.answering(sandbox) {
            val opening = async(Dispatchers.Default) { openPdf(app, source) }
            while (sandbox.opening.count > 0) delay(1)
            opening.cancel()
            // Unbinding ends the process, which fails the blocked call; here the test ends it.
            while (unbound() == 0) delay(1)
            release.countDown()
            opening.cancelAndJoin()
        }

        assertEquals(1, unbound())
    }
}
