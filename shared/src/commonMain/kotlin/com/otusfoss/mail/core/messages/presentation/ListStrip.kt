package com.otusfoss.mail.core.messages.presentation

import org.jetbrains.compose.resources.DrawableResource

/**
 * A one-line strip above a list's first row about something that is on, such as an automatic
 * reply. [action] ends it, and [id] tells it from the list's other strips.
 */
data class ListStrip(
    val id: String,
    val text: String,
    val icon: DrawableResource,
    val actionLabel: String,
    val action: () -> Unit,
)
