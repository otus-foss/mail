package com.otusfoss.mail.feature.folders.domain

/** The phone rule behind a folder's notification level on the folder page. */
fun folderNotifyId(folderId: String): String = "notify-$folderId"

/** The folder's notification level as its page shows it; null for the default. */
fun List<MailRule>.folderNotifyLevel(folderId: String): NotifyLevel? =
    firstOrNull { it.id == folderNotifyId(folderId) }
        ?.actions
        ?.filterIsInstance<RuleAction.Notify>()
        ?.firstOrNull()
        ?.level

/** These rules with the folder's notification level set to [level], or its rule removed for null. */
fun List<MailRule>.withFolderNotify(
    folderId: String,
    level: NotifyLevel?,
): List<MailRule> {
    val old = firstOrNull { it.id == folderNotifyId(folderId) }
    val others = filterNot { it.id == folderNotifyId(folderId) }
    val rule =
        level?.let {
            MailRule(
                id = folderNotifyId(folderId),
                rev = (old?.rev ?: 0) + 1,
                order = old?.order ?: orderKey(nextOrder()),
                condition = Condition.InFolder(folderId),
                actions = listOf(RuleAction.Notify(it)),
            )
        }
    return others + listOfNotNull(rule)
}
