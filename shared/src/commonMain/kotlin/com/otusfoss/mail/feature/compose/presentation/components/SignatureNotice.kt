package com.otusfoss.mail.feature.compose.presentation.components

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_error
import com.otusfoss.core.designsystem.shared.pages.components.PageNotice
import com.otusfoss.core.designsystem.shared.rows.components.CollapsibleValue
import com.otusfoss.core.designsystem.theme.tokens.layout.PageTokens
import com.otusfoss.mail.feature.compose.presentation.SignaturesState

/** Why the last change to a signature isn't there, until one works; it opens and closes its own room. */
@Composable
internal fun SignatureNotice(signatures: SignaturesState) {
    CollapsibleValue(signatures.notice) {
        PageNotice(Res.drawable.symbol_error, it, Modifier.padding(vertical = PageTokens.rowGap))
    }
}
