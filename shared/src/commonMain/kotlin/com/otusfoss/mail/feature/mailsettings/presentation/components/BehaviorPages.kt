package com.otusfoss.mail.feature.mailsettings.presentation.components

/** The pages Mail behavior's rows open, at their top for null or with the named setting found. */
class BehaviorPages(
    val sidebar: (setting: String?) -> Unit,
    val pinned: (setting: String?) -> Unit,
    val filterPanel: (setting: String?) -> Unit,
    val actionBar: (setting: String?) -> Unit,
    val signatures: (setting: String?) -> Unit,
    val storage: (setting: String?) -> Unit,
    /** Null while no account's server can reply automatically, which hides the row. */
    val outOfOffice: OutOfOfficeRow? = null,
)

/** The Out of office row: [summary] says who is away and until when, and [open] opens its page. */
class OutOfOfficeRow(
    val summary: String,
    val open: (setting: String?) -> Unit,
)
