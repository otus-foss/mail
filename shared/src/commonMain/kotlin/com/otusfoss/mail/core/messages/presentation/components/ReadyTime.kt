package com.otusfoss.mail.core.messages.presentation.components

import kotlinx.datetime.LocalDateTime
import org.jetbrains.compose.resources.DrawableResource

/** A ready-made time that a caller adds to a sheet that picks one: its [label], [icon], and the moment [at]. */
data class ReadyTime(
    val label: String,
    val icon: DrawableResource,
    val at: LocalDateTime,
)
