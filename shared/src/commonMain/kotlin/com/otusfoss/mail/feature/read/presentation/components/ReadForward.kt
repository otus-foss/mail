package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MessageContent
import com.otusfoss.mail.feature.read.domain.forwardOf
import com.otusfoss.mail.feature.read.presentation.PageBody
import kotlinx.coroutines.flow.first

/**
 * Opens a forward of [page], after its body has come where it is still on its way, so the forward
 * quotes all of it and carries its files. Turning to another page or leaving the view drops the wait.
 */
@Composable
internal fun rememberForward(
    parts: ReadParts,
    page: MailMessage,
): () -> Unit {
    var waiting by remember(page.id) { mutableStateOf(false) }
    val compose = parts.read.replies.onCompose
    LaunchedEffect(page.id, waiting) {
        if (!waiting) return@LaunchedEffect
        val content = parts.settledContent(page)
        waiting = false
        compose(forwardOf(page, content))
    }
    return {
        val content = parts.content(page)
        if (content == null) waiting = true else compose(forwardOf(page, content))
    }
}

/** [page]'s body once its load answers, loaded once more where that failed; null when it cannot come. */
private suspend fun ReadParts.settledContent(page: MailMessage): MessageContent? {
    val body = snapshotFlow { state.bodies.body(page) }.first { it != PageBody.Loading }
    return (body as? PageBody.Loaded)?.content ?: read.loads.content(page).first()
}
