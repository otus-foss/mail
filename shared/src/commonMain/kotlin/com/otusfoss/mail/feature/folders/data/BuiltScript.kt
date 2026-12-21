package com.otusfoss.mail.feature.folders.data

import com.otusfoss.mail.feature.folders.domain.RuleFailure

/** A script ready to store, or why it cannot be written. */
internal sealed interface BuiltScript {
    class Ready(
        val bytes: ByteArray,
        val target: SieveScriptObject?,
        /** The state the script was read in. */
        val state: String,
        /** Storing it replaces edits another app made to the block. */
        val editedElsewhere: Boolean,
    ) : BuiltScript

    class Refused(
        val reason: RuleFailure,
    ) : BuiltScript
}
