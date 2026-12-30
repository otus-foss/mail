package com.otusfoss.mail.app

import androidx.compose.runtime.saveable.Saver
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.feature.contacts.domain.CardKey

/**
 * Saves the page as a list of strings: its name, then its arguments. [saved] names every kind of
 * page in a `when` without `else`, so a new page does not compile until it saves; [restored] reads
 * each name back and falls back to the Inbox for anything else.
 */
internal val MailPageSaver: Saver<MailPage, List<String>> =
    Saver(save = { saved(it) }, restore = { restored(it) })

/** Every page without arguments. MailPageSaverTest checks the list against the `Fixed` objects. */
internal val fixedPages: List<MailPage.Fixed> =
    listOf(
        MailPage.Inbox,
        MailPage.Settings,
        MailPage.EmailAccounts,
        MailPage.Appearance,
        MailPage.Notifications,
        MailPage.NotificationOverrides,
        MailPage.Behavior,
        MailPage.SidebarSettings,
        MailPage.FilterPanelSettings,
        MailPage.PinnedSettings,
        MailPage.ThemeSettings,
        MailPage.MailListSettings,
        MailPage.ActionBarSettings,
        MailPage.Storage,
        MailPage.Privacy,
        MailPage.AllowedSenders,
        MailPage.Folders,
        MailPage.Rules,
        MailPage.Changelog,
        MailPage.Contributors,
        MailPage.License,
        MailPage.OtherSoftware,
        MailPage.Signatures,
        MailPage.Templates,
        MailPage.OutOfOffice,
        MailPage.ReadLater,
        MailPage.Conversations,
        MailPage.Reminders,
        MailPage.Subscriptions,
        MailPage.Upcoming,
        MailPage.Contacts,
    )

/** A draft's request holds a whole message, so an app the system ended returns to the page that opened it. */
private fun saved(page: MailPage): List<String> =
    when (page) {
        is MailPage.Fixed -> listOf(page.toString())
        is MailPage.Compose -> saved(page.parent)
        is MailPage.WritingPage -> savedWriting(page)
        is MailPage.OutOfOfficeReply -> listOf(OUT_OF_OFFICE_REPLY, page.accountId)
        is MailPage.FolderDetail -> listOf(FOLDER_DETAIL, page.accountId, page.folderId, page.sharedIn.orEmpty())
        is MailPage.SoftwareLicense -> listOf(SOFTWARE_LICENSE, page.name)
        is MailPage.FolderMail -> savedFolderMail(page)
        is MailPage.View -> listOf(VIEW, page.id)
        is MailPage.ViewEditor -> listOf(VIEW_EDITOR, page.id)
        is MailPage.SubscriptionMail -> listOf(SUBSCRIPTION_MAIL, page.accountId, page.name) + page.addresses
        is MailPage.Contact -> listOf(CONTACT) + savedKey(page.key) + saved(page.parent)
        is MailPage.ContactEditor -> listOf(CONTACT_EDITOR) + savedKey(page.key) + saved(page.parent)
        is MailPage.PersonMail -> listOf(PERSON_MAIL, page.name, page.address) + saved(page.parent)
    }

private fun savedFolderMail(page: MailPage.FolderMail): List<String> =
    when (page) {
        is MailPage.Folder -> listOf(FOLDER, page.accountId, page.folderId)
        is MailPage.Combined -> listOf(COMBINED, page.role.wire)
        is MailPage.Shared -> listOf(SHARED) + page.key
    }

private fun savedWriting(page: MailPage.WritingPage): List<String> =
    when (page) {
        MailPage.Signatures, MailPage.Templates -> listOf(page.toString())
        is MailPage.SignatureEditor -> listOf(SIGNATURE_EDITOR, page.accountId, page.identityId)
        is MailPage.TemplateEditor -> listOf(TEMPLATE_EDITOR, page.templateId)
    }

private fun restored(saved: List<String>): MailPage {
    val name = saved.firstOrNull()
    val args = saved.drop(1)
    return when (name) {
        FOLDER, COMBINED, SHARED -> restoredFolderMail(name, args)
        FOLDER_DETAIL -> MailPage.FolderDetail(args[0], args[1], args[2].ifEmpty { null })
        SOFTWARE_LICENSE -> MailPage.SoftwareLicense(args[0])
        VIEW -> MailPage.View(args[0])
        VIEW_EDITOR -> MailPage.ViewEditor(args[0])
        SUBSCRIPTION_MAIL -> MailPage.SubscriptionMail(args[0], args[1], args.drop(2))
        CONTACT, CONTACT_EDITOR -> restoredContact(name, args)
        PERSON_MAIL -> MailPage.PersonMail(args[0], args[1], restored(args.drop(2)))
        SIGNATURE_EDITOR, TEMPLATE_EDITOR -> restoredWriting(name, args)
        OUT_OF_OFFICE_REPLY -> MailPage.OutOfOfficeReply(args[0])
        else -> fixedPages.firstOrNull { it.toString() == name } ?: MailPage.Inbox
    }
}

private fun restoredFolderMail(
    name: String,
    args: List<String>,
): MailPage =
    when (name) {
        FOLDER -> MailPage.Folder(args[0], args[1])
        COMBINED -> combinedPage(MailboxRole.of(args[0]))
        else -> MailPage.Shared(args)
    }

private fun restoredWriting(
    name: String,
    args: List<String>,
): MailPage =
    if (name == TEMPLATE_EDITOR) MailPage.TemplateEditor(args[0]) else MailPage.SignatureEditor(args[0], args[1])

/** The combined page of [role]; a role without one, such as the inbox, opens the Inbox. */
internal fun combinedPage(role: MailboxRole?): MailPage =
    role?.takeIf { it in MailboxRole.combined }?.let(MailPage::Combined) ?: MailPage.Inbox

private fun restoredContact(
    name: String,
    args: List<String>,
): MailPage {
    val key = restoredKey(args.take(KEY_PARTS))
    val parent = restored(args.drop(KEY_PARTS))
    return if (name == CONTACT && key != null) MailPage.Contact(key, parent) else MailPage.ContactEditor(key, parent)
}

/** The card's ids, blank without a card, so what follows them is always at the same place. */
private fun savedKey(key: CardKey?): List<String> =
    key?.let { listOf(it.loginId, it.accountId, it.cardId) } ?: List(KEY_PARTS) { "" }

private fun restoredKey(saved: List<String>): CardKey? =
    saved.takeIf { ids -> ids.any { it.isNotEmpty() } }?.let { (login, account, card) -> CardKey(login, account, card) }

private const val KEY_PARTS = 3

private const val FOLDER = "Folder"
private const val FOLDER_DETAIL = "FolderDetail"
private const val SOFTWARE_LICENSE = "SoftwareLicense"
private const val COMBINED = "Combined"
private const val SHARED = "Shared"
private const val VIEW = "View"
private const val VIEW_EDITOR = "ViewEditor"
private const val SUBSCRIPTION_MAIL = "SubscriptionMail"
private const val CONTACT = "Contact"
private const val CONTACT_EDITOR = "ContactEditor"
private const val PERSON_MAIL = "PersonMail"
private const val OUT_OF_OFFICE_REPLY = "OutOfOfficeReply"
private const val SIGNATURE_EDITOR = "SignatureEditor"
private const val TEMPLATE_EDITOR = "TemplateEditor"
