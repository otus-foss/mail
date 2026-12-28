package com.otusfoss.mail.core.text.presentation.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.material.LocalTextStyle
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import com.otusfoss.core.designsystem.shared.controls.elements.openLink
import com.otusfoss.core.designsystem.theme.colors.OtusColors
import com.otusfoss.mail.core.text.textLinks

/**
 * [text] whose web and mail addresses open on a tap, underlined as in HTML mail. Without [opens] they only look so,
 * for a place that takes no taps: a link would still open after a short drag over it.
 */
@Composable
internal fun LinkedText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    opens: Boolean = true,
) {
    val uriHandler = LocalUriHandler.current
    val color = OtusColors.accentLight
    Text(
        remember(text, color, uriHandler, opens) {
            linked(text, color, { url: String -> openLink(uriHandler::openUri, url) }.takeIf { opens })
        },
        modifier.keepHeldLinksClosed(),
        style = style,
    )
}

private fun linked(
    text: String,
    color: Color,
    open: ((String) -> Unit)?,
): AnnotatedString {
    val look = SpanStyle(color, textDecoration = TextDecoration.Underline)
    return buildAnnotatedString {
        append(text)
        textLinks(text).forEach { (range, url) ->
            if (open == null) {
                addStyle(look, range.first, range.last + 1)
            } else {
                addLink(LinkAnnotation.Url(url, TextLinkStyles(look)) { open(url) }, range.first, range.last + 1)
            }
        }
    }
}

/**
 * A link counts every release as a tap, so it would also open for someone who holds it to look at it
 * first. In HTML mail a held link stays closed too.
 */
private fun Modifier.keepHeldLinksClosed(): Modifier =
    pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            waitForUpOrCancellation(PointerEventPass.Initial)
                ?.takeIf { it.uptimeMillis - down.uptimeMillis >= viewConfiguration.longPressTimeoutMillis }
                ?.consume()
        }
    }
