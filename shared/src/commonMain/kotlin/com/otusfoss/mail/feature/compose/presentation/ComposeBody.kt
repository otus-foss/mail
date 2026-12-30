package com.otusfoss.mail.feature.compose.presentation

import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.drop

/** Copies every change of the body into the draft, which saves it. Runs until cancelled. */
suspend fun ComposeState.followBody() {
    snapshotFlow { body.text to body.html }
        .drop(1)
        .collect { (text, html) -> edit { it.copy(body = text, html = html) } }
}
