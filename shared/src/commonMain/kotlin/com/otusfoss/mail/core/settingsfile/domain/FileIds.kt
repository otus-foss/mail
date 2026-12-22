package com.otusfoss.mail.core.settingsfile.domain

import com.otusfoss.core.accounts.domain.ConnectedAccount
import com.otusfoss.core.accounts.domain.ownAddresses
import com.otusfoss.mail.core.mail.EmailAddressKey
import com.otusfoss.mail.core.mailbox.AccountFolders
import com.otusfoss.mail.core.mailbox.FolderKey
import com.otusfoss.mail.core.mailbox.ownFolderAt
import com.otusfoss.mail.core.mailbox.ownFolderPath

/**
 * Names accounts and folders for one export. Login and mailbox ids mean nothing on another device
 * and stay out of the file; each account and folder a part asks for gets a number instead.
 */
class FileIds(
    private val connected: List<ConnectedAccount>,
    private val folders: List<AccountFolders>,
) {
    private val used = linkedMapOf<String, MutableList<String>>()

    /** The accounts asked for so far, each with its folders. */
    val accounts: List<FileAccount>
        get() =
            used.entries.mapIndexed { index, (loginId, mailboxIds) ->
                FileAccount(
                    "${index + 1}",
                    connected.first { it.id == loginId }.mainAddress,
                    mailboxIds.withIndex().associate { (at, id) -> "${at + 1}" to pathOf(loginId, id).orEmpty() },
                )
            }

    /** The file's id for the account [loginId]; null when it is not connected. */
    fun account(loginId: String): String? {
        if (connected.none { it.id == loginId }) return null
        used.getOrPut(loginId) { mutableListOf() }
        return "${used.keys.indexOf(loginId) + 1}"
    }

    /** The file's ids for the user's own folder [key]; null when the account has no such folder. */
    fun folder(key: FolderKey): FolderKey? {
        if (pathOf(key.accountId, key.mailboxId) == null) return null
        val account = account(key.accountId) ?: return null
        val ids = used.getValue(key.accountId)
        if (key.mailboxId !in ids) ids += key.mailboxId
        return FolderKey(account, "${ids.indexOf(key.mailboxId) + 1}")
    }

    private fun pathOf(
        loginId: String,
        mailboxId: String,
    ): List<String>? = folders.firstOrNull { it.accountId == loginId }?.ownFolderPath(mailboxId)
}

/**
 * What an import writes to: [logins] says which account here each account of the file goes to, as
 * the user confirmed it, and [mode] what happens to the entries already here.
 */
class ImportTarget(
    private val file: SettingsFile,
    val logins: Map<String, String>,
    private val folders: List<AccountFolders>,
    val mode: SettingsImportMode,
) {
    /**
     * The folder here for the file's folder [key], found by its path in the account it goes to;
     * null when that account has none there.
     */
    fun folder(key: FolderKey): FolderKey? {
        val login = logins[key.accountId] ?: return null
        val path =
            file.accounts
                .firstOrNull { it.id == key.accountId }
                ?.folders
                ?.get(key.mailboxId) ?: return null
        return folders.firstOrNull { it.accountId == login }?.ownFolderAt(path)?.let { FolderKey(login, it.id) }
    }

    /** What stays of [entries] here, each keyed by an account's login id with [loginOf]. */
    fun <K, V> kept(
        entries: Map<K, V>,
        loginOf: (K) -> String,
    ): Map<K, V> =
        when (mode) {
            SettingsImportMode.Merge -> entries
            SettingsImportMode.Replace -> entries.filterKeys { loginOf(it) !in logins.values }
        }
}

/** The address that names this account in a settings file and on the import sheet. */
val ConnectedAccount.mainAddress: String
    get() = ownAddresses.firstOrNull() ?: name

/**
 * The account here that each of these accounts seems to be: the one with its address. It is only
 * a suggestion, which the user confirms.
 */
fun List<FileAccount>.suggestedLogins(connected: List<ConnectedAccount>): Map<String, String> =
    distinctBy { EmailAddressKey(it.address) }
        .mapNotNull { account ->
            connected
                .firstOrNull { here ->
                    here.ownAddresses.any { EmailAddressKey(it) == EmailAddressKey(account.address) }
                }?.let { account.id to it.id }
        }.distinctBy { it.second }
        .toMap()
