package com.otusfoss.mail.feature.folders.presentation

import com.otusfoss.core.designsystem.mail.folders.components.RuleChipLine
import com.otusfoss.core.designsystem.mail.folders.components.RuleChipValue
import com.otusfoss.core.designsystem.mail.folders.components.RuleSegment
import com.otusfoss.core.designsystem.mail.folders.components.RuleSegmentStyle
import com.otusfoss.mail.feature.folders.domain.CategoryPath

/** Names the user sees for folders, by id; null for a folder the account no longer has. */
typealias FolderNames = (String) -> String?

/** A chip that says [what] and, bright, its [value]. */
internal fun chip(
    what: String,
    value: String? = null,
): RuleChipLine = RuleChipLine(what, value?.let { words(lit(it)) } ?: words())

internal fun line(
    label: String,
    segments: List<RuleSegment>,
) = RuleChipLine(label, RuleChipValue(segments))

internal fun FolderNames.shown(folderId: String): String = invoke(folderId) ?: "A deleted folder"

internal val CategoryPath.text: String get() = listOfNotNull(group, subgroup).joinToString(" › ")

internal fun words(vararg segments: RuleSegment) = RuleChipValue(segments.toList())

internal fun faint(text: String) = RuleSegment(text, RuleSegmentStyle.Dim)

internal fun lit(text: String) = RuleSegment(text)
