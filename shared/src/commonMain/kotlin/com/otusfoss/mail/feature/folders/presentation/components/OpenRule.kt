package com.otusfoss.mail.feature.folders.presentation.components

import com.otusfoss.mail.feature.folders.presentation.RuleDraft

/** The rule the editor has open: its account and draft. */
class OpenRule(
    val accountId: String,
    val draft: RuleDraft,
)
