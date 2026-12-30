package com.otusfoss.mail.feature.mailsettings.presentation.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.otusfoss.core.designsystem.shared.pages.components.Subpage
import com.otusfoss.core.designsystem.shared.pages.components.pageCardInset
import com.otusfoss.core.designsystem.shared.settings.components.PreviewCard
import com.otusfoss.core.designsystem.theme.tokens.layout.PageTokens
import com.otusfoss.core.designsystem.theme.tokens.settings.PreviewTokens
import com.otusfoss.core.settings.presentation.components.SettingSections
import com.otusfoss.mail.core.messages.domain.ActionBarMode
import com.otusfoss.mail.core.messages.domain.ActionBarPlace
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import com.otusfoss.mail.feature.mailsettings.presentation.components.ActionBarEditSheet
import com.otusfoss.mail.feature.mailsettings.presentation.components.ActionBarPreview
import com.otusfoss.mail.feature.mailsettings.presentation.components.actionBarSettings
import com.otusfoss.mail.feature.mailsettings.presentation.components.description
import com.otusfoss.mail.feature.mailsettings.presentation.components.title

/**
 * Chooses whether each screen has its own action bar or one bar is used everywhere. A card per
 * bar that mode shows previews it as saved, and tapping the card opens its editor, where Move to
 * buttons pick among [folders], the paths of every account's own folders, each icon in its
 * [folderColor].
 */
@Composable
fun ActionBarSettingsScreen(
    state: MailBehaviorState,
    folders: List<List<String>>,
    folderColor: (path: List<String>) -> String?,
    onBack: () -> Unit,
) {
    var editing by rememberSaveable { mutableStateOf<ActionBarPlace?>(null) }
    val mode = state.behavior.actions.barMode
    Subpage("Action bar", onBack) {
        SettingSections(actionBarSettings(state))
        Column(
            Modifier.pageCardInset().padding(top = PageTokens.rowGap),
            verticalArrangement = Arrangement.spacedBy(PreviewTokens.cardGap),
        ) {
            ActionBarPlace.entries.filter { it.adaptive == (mode == ActionBarMode.Adaptive) }.forEach { place ->
                PreviewCard(place.title, place.description, { editing = place }) {
                    ActionBarPreview(state.behavior.actions.savedLayout(place))
                }
            }
        }
    }
    editing?.let { place -> ActionBarEditSheet(state, place, folders, folderColor) { editing = null } }
}
