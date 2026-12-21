package com.otusfoss.mail.app

import com.otusfoss.mail.feature.inbox.domain.category.SenderDirectory
import com.otusfoss.mail.resources.Res

/** The curated sender list Inbox categories start from; see docs/categories.md. */
internal suspend fun senderCategories(): SenderDirectory =
    SenderDirectory.parse(Res.readBytes("files/sender_categories.txt").decodeToString())
