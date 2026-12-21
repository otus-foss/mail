package com.otusfoss.mail.feature.read.presentation

import com.otusfoss.mail.core.remoteimages.domain.MessageImages
import com.otusfoss.mail.core.remoteimages.domain.RemoteImageCache

/**
 * What the Read view shows remote images with on the relay route: the [images] of each message,
 * their states and the load the user asks for, and the [cache] that holds the downloaded ones.
 * Without [images], every image counts as never queued; without [cache], none counts as cached.
 * Showing a page only observes them: nothing here downloads unless the user asks.
 */
class ReadRelay(
    val images: MessageImages? = null,
    val cache: RemoteImageCache? = null,
)
