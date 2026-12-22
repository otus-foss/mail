package com.otusfoss.mail.feature.mailsettings.presentation.components

/**
 * The pages Mail behavior's rows open, at their top for null or with the named setting found.
 * [templateCount] is how many templates the Templates row counts.
 */
class BehaviorPages(
    val sidebar: (setting: String?) -> Unit,
    val pinned: (setting: String?) -> Unit,
    val filterPanel: (setting: String?) -> Unit,
    val actionBar: (setting: String?) -> Unit,
    val signatures: (setting: String?) -> Unit,
    val templates: (setting: String?) -> Unit,
    val templateCount: Int,
)
