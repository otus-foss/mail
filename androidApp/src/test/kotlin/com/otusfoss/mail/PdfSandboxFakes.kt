package com.otusfoss.mail

import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.RectF
import android.os.DeadObjectException
import android.os.Looper
import android.os.ParcelFileDescriptor
import androidx.core.graphics.createBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.robolectric.Shadows.shadowOf
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Answers as the sandbox's process would for a PDF of [pages] pages, with [page] as what it draws.
 * Once [dead], it answers no ping, like a process Android has ended.
 */
internal class FakeSandbox(
    private val pages: Int,
    private val onOpen: () -> Unit = {},
    private val page: FakeSandbox.(index: Int) -> Bitmap? = { createBitmap(10, 20) },
) : IPdfSandbox.Stub() {
    val opening = CountDownLatch(1)
    val batches = CopyOnWriteArrayList<Int>()
    val drawn = CopyOnWriteArrayList<Int>()

    @Volatile var dead = false

    /** Ends this process in the middle of a call. */
    fun die(): Nothing {
        dead = true
        throw DeadObjectException()
    }

    override fun pingBinder() = !dead

    override fun open(file: ParcelFileDescriptor): Int {
        opening.countDown()
        onOpen()
        return pages
    }

    override fun ratios(first: Int): FloatArray {
        batches += first
        return FloatArray(minOf(RATIO_BATCH, pages - first)) { 0.5f }
    }

    override fun render(
        index: Int,
        width: Int,
        height: Int,
        part: RectF?,
    ): Bitmap? {
        drawn += index
        return page(index)
    }
}

/** Waits for a latch as a stuck call would, but never for longer than a test may. */
internal fun CountDownLatch.hold() {
    await(HELD_SECONDS, TimeUnit.SECONDS)
}

/** Runs [block] with [sandbox] as what the next binding reaches. A wait that never ends fails here. */
internal fun <T> OtusMailApplication.answering(
    sandbox: FakeSandbox,
    block: suspend CoroutineScope.() -> T,
): T {
    shadowOf(this).setComponentNameAndServiceForBindService(
        ComponentName(this, PdfSandboxService::class.java),
        sandbox,
    )
    return runBlocking { withTimeout(DEADLINE_MILLIS) { async(Dispatchers.Default, block = block).awaitOnMain() } }
}

/** The binding reports back on the main thread, which the test holds. */
private suspend fun <T> Deferred<T>.awaitOnMain(): T {
    while (!isCompleted) {
        shadowOf(Looper.getMainLooper()).idle()
        delay(1)
    }
    return await()
}

private const val DEADLINE_MILLIS = 10_000L
private const val HELD_SECONDS = 10L
