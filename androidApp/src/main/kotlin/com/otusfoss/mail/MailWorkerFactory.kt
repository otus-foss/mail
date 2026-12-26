package com.otusfoss.mail

import android.content.Context
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters

/** Tells [starts] about each background job before it runs, and leaves making its worker to WorkManager. */
internal class MailWorkerFactory(
    private val starts: () -> Unit,
) : WorkerFactory() {
    override fun createWorker(
        appContext: Context,
        workerClassName: String,
        workerParameters: WorkerParameters,
    ): ListenableWorker? {
        starts()
        return null
    }
}
