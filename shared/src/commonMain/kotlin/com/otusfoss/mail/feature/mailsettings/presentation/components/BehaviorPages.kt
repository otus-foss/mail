package com.otusfoss.mail.feature.mailsettings.presentation.components

/** The pages Mail behavior's rows open, at their top for null or with the named setting found. */
class BehaviorPages(
    val sidebar: (setting: String?) -> Unit,
    val pinned: (setting: String?) -> Unit,
    val filterPanel: (setting: String?) -> Unit,
    val actionBar: (setting: String?) -> Unit,
    val signatures: (setting: String?) -> Unit,
    val storage: (setting: String?) -> Unit,
)
