package com.otusfoss.mail.core.settings.data

import com.otusfoss.mail.core.messages.domain.ActionBarPlace

/**
 * A settings file's section of Mail behavior settings: the stored [keys] it holds, under [key].
 * A stored key in no section stays out of the file, and `BehaviorPartTest` lists those with the
 * reason, so a new setting needs a decision.
 */
internal enum class BehaviorSection(
    val key: String,
    val title: String,
    val keys: Set<String>,
) {
    Inbox(
        "inbox",
        "Inbox",
        setOf(
            READ_LATER,
            PILLS,
            INBOX,
            FILTERS,
            QUICK_VIEW,
            LIST,
        ),
    ),
    Sidebar("sidebar", "Sidebar", setOf(SIDEBAR, START_PAGE, LETTERS_AT_END)),
    Actions(
        "actions",
        "Actions",
        setOf(START_TO_END, END_TO_START, ACTION_BAR_MODE) + ActionBarPlace.entries.map(::barKey),
    ),
    Reading(
        "reading",
        "Reading",
        setOf(
            MARK_READ_ON_OPEN,
            SHOW_QUOTES,
            SHOW_CHANGES,
            PHRASE_HIGHLIGHTS,
            HIGHLIGHT_AMOUNT,
            PREFETCH,
            FIND_DATES,
            DATE_MODEL,
        ),
    ),
    Writing("writing", "Writing", setOf(SIGNATURE_IN_REPLIES, UNDO_SEND_SECONDS)),
    Privacy(
        "privacy",
        "Privacy",
        setOf(
            REMOTE_IMAGES,
            PHOTO_CLEANING,
            WEBSITE_ICONS,
            ALL_ACCOUNT_PHOTOS,
            SCREEN_SECURITY,
            INCOGNITO_KEYBOARD,
        ),
    ),
    Alerts("alerts", "Notifications", setOf(NOTIFICATION_ACTIONS, UPDATE_TOASTS)),
}
