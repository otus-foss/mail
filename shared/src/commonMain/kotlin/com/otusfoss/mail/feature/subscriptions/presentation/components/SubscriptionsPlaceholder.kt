package com.otusfoss.mail.feature.subscriptions.presentation.components

import androidx.compose.runtime.Composable
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_cloud_off
import com.otusfoss.core.designsystem.resources.symbol_newspaper
import com.otusfoss.core.designsystem.shared.feedback.components.EmptyState

/** The page without rows: still loading, unable to load, or with no newsletters. */
@Composable
internal fun SubscriptionsPlaceholder(
    loading: Boolean,
    failed: Boolean,
    onRetry: () -> Unit,
) {
    when {
        loading -> EmptyState("Loading subscriptions", null, Res.drawable.symbol_newspaper)
        failed -> EmptyState("Couldn't load subscriptions", null, Res.drawable.symbol_cloud_off, "Try again", onRetry)
        else -> EmptyState("No subscriptions", null, Res.drawable.symbol_newspaper)
    }
}
