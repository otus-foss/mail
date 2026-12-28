package com.otusfoss.mail.core.datemodel.domain

import com.otusfoss.mail.core.dates.domain.DateJudge

/** The date model this build runs, once its file is on the device. */
interface DateModelStore {
    val version: Int

    suspend fun isHere(): Boolean

    /** Keep the installed model available until a compatible update passes validation. */
    suspend fun refresh()

    /**
     * Downloads the file and puts it in the place of an earlier model's, telling [onPercent] how much
     * has come. Any failure throws and leaves nothing behind. It is an [IllegalStateException] when the
     * server has no file or another one.
     */
    suspend fun download(onPercent: suspend (Int) -> Unit)

    /** The model, or null when its file is not here; an [IllegalArgumentException] when it is damaged. */
    suspend fun read(): DateJudge?

    suspend fun delete()
}
