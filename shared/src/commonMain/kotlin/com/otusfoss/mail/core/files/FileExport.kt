package com.otusfoss.mail.core.files

/** Saves a file where the user chooses, in the system's save dialog. */
fun interface FileExport {
    /** True once [bytes] are in the file the user chose, false when that failed; null when the user chose none. */
    suspend fun export(
        name: String,
        bytes: ByteArray,
    ): Boolean?
}
