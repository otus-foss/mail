package com.otusfoss.mail.feature.notifications.presentation

import com.otusfoss.mail.core.settingsfile.domain.FileIds
import com.otusfoss.mail.core.settingsfile.domain.ImportTarget
import com.otusfoss.mail.core.settingsfile.domain.SettingsChange
import com.otusfoss.mail.core.settingsfile.domain.SettingsPart
import com.otusfoss.mail.feature.notifications.domain.NotificationPreviews
import com.otusfoss.mail.feature.notifications.domain.PreviewChoices
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * The settings file's section of what alerts show, for all mail and per account and address, in
 * the form the store keeps it but with the file's account ids. Null [NotificationSettingsState.previews]
 * leaves it out, where alerts never show message content.
 */
class PreviewPart(
    private val state: NotificationSettingsState,
) : SettingsPart {
    override val key = "previews"
    override val title = "Notifications"

    override fun export(ids: FileIds): JsonObject? =
        state.previews
            ?.withLogins(ids::account)
            ?.encode()
            ?.let { saved -> JsonObject(saved.mapValues { (_, choice) -> JsonPrimitive(choice) }) }

    override fun changes(
        saved: JsonObject,
        target: ImportTarget,
    ): List<SettingsChange> {
        val here = state.previews ?: return emptyList()
        // A choice this version does not know keeps the one here, rather than reading as the default.
        val choices =
            saved
                .mapNotNull { (key, value) ->
                    (value as? JsonPrimitive)?.takeIf { it.isString }?.let { key to it.content }
                }.toMap()
                .filterValues { NotificationPreviews.decodeOrNull(it) != null }
        val file = PreviewChoices.decode(mapOf(PreviewChoices.ALL to here.all.storageValue) + choices)
        val unread =
            PreviewChoices.decode(
                (saved.keys - choices.keys).associateWith { NotificationPreviews.default.storageValue },
            )
        return listOf(
            SettingsChange {
                val before = state.previews ?: here
                state.choosePreviews {
                    it.taking(file.withLogins(target.logins::get), unread.withLogins(target.logins::get), target)
                }
                val undo = { state.choosePreviews { before } }
                undo
            },
        )
    }
}

/** These choices with each login id changed by [rename], without the logins it does not know. */
private fun PreviewChoices.withLogins(rename: (String) -> String?): PreviewChoices =
    PreviewChoices(all, logins.renamed(rename), addresses.renamed(rename))

private fun <V> Map<String, V>.renamed(rename: (String) -> String?): Map<String, V> =
    mapNotNull { (loginId, value) -> rename(loginId)?.let { it to value } }.toMap()

/**
 * These choices with those of [file]. A login or address whose choice in the file is [unread], since
 * this version does not know it, keeps the one here, so mail hidden here stays hidden.
 */
private fun PreviewChoices.taking(
    file: PreviewChoices,
    unread: PreviewChoices,
    target: ImportTarget,
): PreviewChoices {
    val kept = target.kept(addresses) { it }
    return copy(
        all = file.all,
        logins = target.kept(logins) { it } + logins.filterKeys { it in unread.logins } + file.logins,
        addresses =
            (addresses.keys + file.addresses.keys)
                .associateWith { loginId ->
                    val unreadHere = unread.addresses[loginId].orEmpty()
                    kept[loginId].orEmpty() +
                        addresses[loginId].orEmpty().filterKeys { it in unreadHere } +
                        file.addresses[loginId].orEmpty()
                }.filterValues { it.isNotEmpty() },
    )
}
