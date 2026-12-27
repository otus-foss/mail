package com.otusfoss.mail.core.settings.presentation

import com.otusfoss.mail.core.mail.EmailAddressKey
import com.otusfoss.mail.core.messages.domain.MailScopeChoice
import com.otusfoss.mail.core.settings.domain.AddressPins
import com.otusfoss.mail.core.settingsfile.domain.FileIds
import com.otusfoss.mail.core.settingsfile.domain.ImportTarget
import com.otusfoss.mail.core.settingsfile.domain.SettingsChange
import com.otusfoss.mail.core.settingsfile.domain.SettingsPart
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** The settings file's section of the addresses pinned in "Show mail from", by account. */
class AddressPinPart(
    private val state: AddressPinsState,
) : SettingsPart {
    override val key = "pinned_addresses"
    override val title = "Pinned addresses"

    override fun export(ids: FileIds): JsonObject? =
        state.pins
            .byLogin()
            .mapNotNull { (loginId, addresses) ->
                ids.account(loginId)?.let { it to JsonArray(addresses.map(::JsonPrimitive)) }
            }.takeIf { it.isNotEmpty() }
            ?.let { JsonObject(it.toMap()) }

    override fun changes(
        saved: JsonObject,
        target: ImportTarget,
    ): List<SettingsChange> {
        val pins = saved.flatMap { (id, addresses) -> target.logins[id]?.let { pinsOf(it, addresses) }.orEmpty() }
        // An entry that is not a list cannot be read, so that account keeps its pins.
        val unread = saved.filterValues { it !is JsonArray }.keys.mapNotNull(target.logins::get)
        return listOf(
            SettingsChange {
                val before = state.pins
                state.update(onlyStored = true) { here ->
                    val kept = target.kept(here.byLogin()) { it }.keys + unread
                    AddressPins(
                        (here.pins.filter { it.accountId in kept } + pins)
                            .distinctBy { it.accountId to EmailAddressKey(it.address) },
                    )
                }
                val undo = { state.update { before } }
                undo
            },
        )
    }

    private fun pinsOf(
        loginId: String,
        addresses: Any,
    ): List<MailScopeChoice.Address> =
        (addresses as? JsonArray)
            .orEmpty()
            .mapNotNull { (it as? JsonPrimitive)?.content }
            .filter { address -> '@' in address && address.none(Char::isWhitespace) }
            .map { MailScopeChoice.Address(loginId, it) }
}
