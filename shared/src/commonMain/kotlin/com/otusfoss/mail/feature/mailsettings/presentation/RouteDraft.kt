package com.otusfoss.mail.feature.mailsettings.presentation

import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver

/**
 * What of the Load images through sheets survives a recreated screen, as after a theme change: whether
 * the own relay's form is open, the [address] typed in it, and whether the Always offer shows. The
 * token is left out on purpose, so it is never written to saved screen state; it is typed again.
 */
data class RouteDraft(
    val formOpen: Boolean = false,
    val address: String = "",
    val offersAlways: Boolean = false,
)

val RouteDraftSaver: Saver<RouteDraft, Any> =
    listSaver(
        save = { listOf(it.formOpen, it.address, it.offersAlways) },
        restore = { RouteDraft(it[0] as Boolean, it[1] as String, it[2] as Boolean) },
    )
