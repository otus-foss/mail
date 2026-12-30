package com.otusfoss.mail.core.files

/** The platform's file handling for attachments and other files the app makes. */
interface SavedFiles {
    /** Saves [bytes] to the device's downloads as [name]; false when it failed. */
    suspend fun save(
        name: String,
        type: String,
        bytes: ByteArray,
    ): Boolean

    /** Copies a downloaded [file] out of the app, to the device's downloads or where the user chooses. */
    suspend fun save(file: StoredFile): SaveOutcome

    /**
     * Opens a downloaded [file] in the user's default app for its type, or lets the user pick one where
     * there is no default; false when none can.
     */
    suspend fun open(file: StoredFile): Boolean
}

/** Where a saved file went, or why it went nowhere. */
enum class SaveOutcome { Downloads, ChosenPlace, Canceled, Failed }

/**
 * A downloaded attachment on the device. [path] is where its bytes lie, for the platform's file
 * handling; [kept] says whether the user keeps it offline.
 */
data class StoredFile(
    val path: String,
    val name: String,
    val type: String,
    val size: Long,
    val kept: Boolean,
)
