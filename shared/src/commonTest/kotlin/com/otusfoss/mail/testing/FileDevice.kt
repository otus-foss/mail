package com.otusfoss.mail.testing

import com.otusfoss.core.accounts.domain.ConnectedAccount
import com.otusfoss.mail.core.mailbox.AccountFolders
import com.otusfoss.mail.core.mailbox.MailFolder
import com.otusfoss.mail.core.settingsfile.domain.FileIds
import com.otusfoss.mail.core.settingsfile.domain.ImportTarget
import com.otusfoss.mail.core.settingsfile.domain.SettingsFile
import com.otusfoss.mail.core.settingsfile.domain.SettingsImportMode
import com.otusfoss.mail.core.settingsfile.domain.SettingsPart
import com.otusfoss.mail.core.settingsfile.domain.export
import com.otusfoss.mail.core.settingsfile.domain.import
import com.otusfoss.mail.core.settingsfile.domain.suggestedLogins

/** A device with Ada's and Grace's accounts. [prefix] starts every id, since no two devices share one. */
internal class FileDevice(
    private val prefix: String,
    private val folders: List<String> = listOf("Clients", "Receipts"),
) {
    val ada = login("ada")
    val grace = login("grace")
    val connected = listOf(account(ada, "ada@example.org"), account(grace, "grace@example.org"))
    val accounts = listOf(ada, grace).map(::foldersOf)

    fun login(name: String) = "$prefix $name"

    /** The id of the folder [name], and "2024" is one inside Clients. */
    fun folderId(name: String) = "$prefix-$name"

    /** What [parts] export here. */
    fun export(vararg parts: SettingsPart): SettingsFile = parts.toList().export(FileIds(connected, accounts))

    /**
     * Imports [file] into [parts], with each of its accounts going to [logins], the one with its
     * address by default.
     */
    fun import(
        file: SettingsFile,
        vararg parts: SettingsPart,
        mode: SettingsImportMode = SettingsImportMode.Merge,
        logins: Map<String, String> = file.accounts.suggestedLogins(connected),
    ): Boolean = parts.toList().import(file, ImportTarget(file, logins, accounts, mode))

    private fun account(
        id: String,
        address: String,
    ) = ConnectedAccount(id, address.substringBefore('@'), address, "https://mail.example.org")

    private fun foldersOf(login: String): AccountFolders {
        val top = folders.map { MailFolder(login, folderId(it), it) }
        val nested = MailFolder(login, folderId("2024"), "2024", parentId = folderId("Clients"))
        return AccountFolders(login, login, if ("Clients" in folders) top + nested else top)
    }
}
