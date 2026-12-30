package com.otusfoss.mail

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Build
import android.os.DeadObjectException
import android.os.IBinder
import androidx.core.net.toUri
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * One binding to [PdfSandboxService], until [close]. From Android 10 on, each has a process of its
 * own; before that, two bindings open at once share one. A call that finds the process dead, or gets
 * no answer in time, ends the binding.
 */
internal class PdfSandboxConnection(
    private val context: Context,
) : ServiceConnection {
    private val connected = CompletableDeferred<IPdfSandbox?>()
    private val closed = AtomicBoolean()

    /** True once [close] ran, whether the caller asked or the process died or stopped answering. */
    val isClosed: Boolean get() = closed.get()

    fun bind() {
        val intent = Intent(context, PdfSandboxService::class.java)
        val binding = "pdf${bindings.incrementAndGet()}"
        val bound =
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    context.bindIsolatedService(intent, Context.BIND_AUTO_CREATE, binding, { it.run() }, this)
                } else {
                    // Android asks the service for a new binder when the intent's data differs.
                    context.bindService(intent.setData("sandbox:$binding".toUri()), this, Context.BIND_AUTO_CREATE)
                }
            }.getOrDefault(false)
        if (!bound) close()
    }

    override fun onServiceConnected(
        name: ComponentName,
        service: IBinder,
    ) {
        connected.complete(IPdfSandbox.Stub.asInterface(service))
    }

    /** The process died under a file. Unbinding keeps Android from starting it again. */
    override fun onServiceDisconnected(name: ComponentName) = close()

    override fun onBindingDied(name: ComponentName) = close()

    override fun onNullBinding(name: ComponentName) = close()

    /** Whether the process still answers. Android may report its death only later. */
    suspend fun isAlive(): Boolean = call { it.asBinder().pingBinder() } == true

    /** What the sandbox answers to [ask]; null when it is closed or dead, or answers too late. */
    suspend fun <T : Any> call(ask: (IPdfSandbox) -> T?): T? {
        val sandbox = withTimeoutOrNull(ANSWER_MILLIS) { connected.await() }
        if (sandbox == null || closed.get()) {
            close()
            return null
        }
        // A binder call blocks its thread and cannot be cancelled. Its deadline has to outlive a
        // caller that gave up, or a hung render would never end.
        return withContext(NonCancellable + Dispatchers.IO) {
            val deadline =
                launch {
                    delay(ANSWER_MILLIS)
                    close()
                }
            val answer = runCatching { ask(sandbox) }
            deadline.cancel()
            if (answer.exceptionOrNull() is DeadObjectException) close()
            answer.getOrNull()
        }
    }

    /** Unbinds, which ends the sandbox's process even in the middle of a call. */
    fun close() {
        if (!closed.compareAndSet(false, true)) return
        connected.complete(null)
        // Throws when the binding was refused.
        runCatching { context.unbindService(this) }
    }

    private companion object {
        /** Far longer than a real page takes. */
        const val ANSWER_MILLIS = 20_000L
        val bindings = AtomicInteger()
    }
}
