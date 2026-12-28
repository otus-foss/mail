package com.otusfoss.mail

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.TouchInjectionScope
import com.otusfoss.core.designsystem.theme.tokens.rows.EntryTokens

/** A point on the avatar of the touched row, which selects the row. */
internal fun TouchInjectionScope.avatar() = Offset(EntryTokens.avatarSideWidth.toPx() / 2, centerY)
