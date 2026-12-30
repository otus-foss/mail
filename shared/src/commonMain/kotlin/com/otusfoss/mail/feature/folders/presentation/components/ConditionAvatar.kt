package com.otusfoss.mail.feature.folders.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import com.otusfoss.core.avatar.generatedAvatar
import com.otusfoss.core.designsystem.shared.people.components.ChipAvatar
import com.otusfoss.core.designsystem.shared.people.components.PersonAvatar
import com.otusfoss.mail.feature.folders.domain.AddressMatch
import com.otusfoss.mail.feature.folders.domain.RuleCondition

/** Who [condition] is about: a person's initials, or a domain's letter. Other conditions show nothing. */
@Composable
internal fun ConditionAvatar(
    condition: RuleCondition,
    size: Dp,
) {
    val avatar =
        when (val match = (condition as? RuleCondition.Address)?.match) {
            is AddressMatch.Exact -> generatedAvatar(match.address, match.address)
            is AddressMatch.Domain -> generatedAvatar(match.domain, "")
            is AddressMatch.LocalPart, null -> return
        }
    PersonAvatar(ChipAvatar(avatar.initials, avatar.colorIndex), size)
}
