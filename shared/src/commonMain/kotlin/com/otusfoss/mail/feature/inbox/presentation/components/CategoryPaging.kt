package com.otusfoss.mail.feature.inbox.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import com.otusfoss.mail.core.categories.domain.MailCategory
import com.otusfoss.mail.feature.inbox.presentation.InboxStatus

/**
 * How the list loads older pages while the [category] pill shows [shown] rows. A pill shows only
 * its share of the loaded mail, so a page can add nothing to it. See [IdlePaging]. Without a pill
 * every load goes through.
 */
@Composable
internal fun rememberCategoryPaging(
    category: MailCategory?,
    shown: Int,
    status: InboxStatus,
    onLoadMore: () -> Unit,
): () -> Unit {
    val paging = remember(category) { IdlePaging() }
    val current by rememberUpdatedState(shown)
    LaunchedEffect(paging, status.loadingMore) { if (!status.loadingMore) paging.settle(current) }
    return if (category == null) onLoadMore else ({ paging.load(current, onLoadMore) })
}
