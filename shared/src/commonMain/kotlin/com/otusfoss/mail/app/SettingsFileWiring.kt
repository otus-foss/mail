package com.otusfoss.mail.app

import com.otusfoss.core.accounts.domain.ConnectedAccount
import com.otusfoss.core.designsystem.shared.feedback.components.ToastMessage
import com.otusfoss.mail.core.cache.CacheStorageException
import com.otusfoss.mail.core.mailbox.AccountFolders
import com.otusfoss.mail.core.settings.data.behaviorParts
import com.otusfoss.mail.core.settings.presentation.AddressPinPart
import com.otusfoss.mail.core.settings.presentation.AddressPinsState
import com.otusfoss.mail.core.settings.presentation.AppearancePart
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import com.otusfoss.mail.core.settingsfile.domain.SettingsPart
import com.otusfoss.mail.feature.folders.domain.FolderRepository
import com.otusfoss.mail.feature.folders.domain.FolderStorageException
import com.otusfoss.mail.feature.folders.presentation.FolderColorPart
import com.otusfoss.mail.feature.mailsettings.presentation.SettingsFileAccounts
import com.otusfoss.mail.feature.mailsettings.presentation.SettingsFileDialogs
import com.otusfoss.mail.feature.mailsettings.presentation.SettingsFileState
import com.otusfoss.mail.feature.notifications.presentation.NotificationSettingsState
import com.otusfoss.mail.feature.notifications.presentation.PreviewPart

/**
 * What a settings file holds, in the order the import sheet names it; docs/settings-file.md lists
 * every store and why it is in the file or not.
 */
internal fun settingsParts(
    settings: SharedSettings,
    behavior: MailBehaviorState,
    folders: FolderStates,
    addressPins: AddressPinsState,
    notifications: NotificationSettingsState?,
): List<SettingsPart> =
    listOf(settings.part()) +
        behaviorParts({ behavior.behavior }, behavior::update) +
        listOfNotNull(
            notifications?.let(::PreviewPart),
            FolderColorPart(folders.colors),
            AddressPinPart(addressPins),
        )

private fun SharedSettings.part(): AppearancePart =
    AppearancePart(
        theme,
        listOfNotNull(
            appIcon?.let { "app_icon" to it },
            "animation" to animation,
            "font" to font,
            "date_format" to dateFormat,
        ).toMap(),
    )

/** The folders the device keeps, or null when its storage fails. */
internal suspend fun FolderRepository.keptAccounts(): List<AccountFolders>? =
    try {
        cachedAccounts()
    } catch (expected: FolderStorageException) {
        null
    } catch (expected: CacheStorageException) {
        null
    }

/** Export and import of [parts]; null where the platform cannot pick or save a file, which hides both rows. */
internal fun MailServices.settingsFileState(
    parts: List<SettingsPart>,
    folders: FolderStates,
    connected: () -> List<ConnectedAccount>,
): SettingsFileState? {
    val dialogs =
        pickers.attachmentFiles?.let { picker -> pickers.fileExport?.let { SettingsFileDialogs(picker, it) } }
            ?: return null
    return SettingsFileState(
        parts,
        SettingsFileAccounts(connected) { folders.all.accounts.ifEmpty { this.folders.keptAccounts() } },
        dialogs,
        work,
        notify = { moveToasts.toasts.show(ToastMessage(it)) },
    )
}
