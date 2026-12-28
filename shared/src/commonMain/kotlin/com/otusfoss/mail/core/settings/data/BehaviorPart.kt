package com.otusfoss.mail.core.settings.data

import com.otusfoss.mail.core.mailbox.FolderKey
import com.otusfoss.mail.core.messages.domain.ActionBarPlace
import com.otusfoss.mail.core.messages.domain.RemoteImages
import com.otusfoss.mail.core.settings.domain.InboxPill
import com.otusfoss.mail.core.settings.domain.MailBehavior
import com.otusfoss.mail.core.settings.domain.SidebarBehavior
import com.otusfoss.mail.core.settings.domain.SidebarPin
import com.otusfoss.mail.core.settings.domain.UNDO_SEND_CHOICES
import com.otusfoss.mail.core.settingsfile.domain.FileIds
import com.otusfoss.mail.core.settingsfile.domain.ImportTarget
import com.otusfoss.mail.core.settingsfile.domain.SettingsChange
import com.otusfoss.mail.core.settingsfile.domain.SettingsImportMode
import com.otusfoss.mail.core.settingsfile.domain.SettingsPart
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** The settings file's sections of [MailBehavior], which [read] gives and [update] saves. */
fun behaviorParts(
    read: () -> MailBehavior,
    update: ((MailBehavior) -> MailBehavior) -> Unit,
): List<SettingsPart> = BehaviorSection.entries.map { BehaviorPart(it, read, update) }

private class BehaviorPart(
    private val section: BehaviorSection,
    private val read: () -> MailBehavior,
    private val update: ((MailBehavior) -> MailBehavior) -> Unit,
) : SettingsPart {
    override val key: String get() = section.key
    override val title: String get() = section.title

    override fun export(ids: FileIds): JsonObject {
        val behavior = read()
        val named =
            if (PILLS in
                section.keys
            ) {
                behavior.withPills(behavior.list.pills.renamed(ids::folder))
            } else {
                behavior
            }
        // A file holds no views: neither their pins and sizes, nor a start page that is one.
        val startsOnView = behavior.sidebar.startPage is SidebarPin.View
        val keys = if (startsOnView) section.keys - START_PAGE else section.keys
        return JsonObject(jsonOf(named.withViewsOf(MailBehavior())).values.filterKeys { it in keys })
    }

    override fun changes(
        saved: JsonObject,
        target: ImportTarget,
    ): List<SettingsChange> =
        listOf(
            SettingsChange {
                val before = read()
                update { it.taking(saved, target) }
                val undo = { update { before } }
                undo
            },
        )

    private fun MailBehavior.taking(
        saved: JsonObject,
        target: ImportTarget,
    ): MailBehavior {
        val pills = JsonValues(saved).string(PILLS)?.takeIf { PILLS in section.keys }?.let(InboxPill::decode)
        return KeyValueMailBehaviorStore(jsonOf(this).with(known(saved), section.keys))
            .read()
            .let { file -> file.withPills(pills?.let { list.pills.replacedBy(it, target) } ?: list.pills) }
            .let { file -> if (SIDEBAR in section.keys) file.withViewsOf(this) else file }
            .withSendersOf(this, target.mode)
            .withUndoSendOf(this)
            .staysAsClosedAs(this)
    }

    /**
     * [saved] without the choices this version does not know, which would read as their default,
     * not as what is set here, and so could turn on a swipe to Trash or downloads on mobile data.
     */
    private fun MailBehavior.known(saved: JsonObject): Map<String, JsonElement> {
        val read = jsonOf(KeyValueMailBehaviorStore(jsonOf(this).with(saved, CHOICE_KEYS)).read()).values
        return saved.filter { (key, value) -> key !in CHOICE_KEYS || read[key] == value }
    }
}

/** The settings that hold one of a fixed set of choices, or a bar of them. */
private val CHOICE_KEYS =
    setOf(START_TO_END, END_TO_START, ACTION_BAR_MODE, PREFETCH, REMOTE_IMAGES, PHOTO_CLEANING, START_PAGE) +
        ActionBarPlace.entries.map(::barKey)

/** [behavior] as the store keeps it. */
private fun jsonOf(behavior: MailBehavior): JsonValues =
    JsonValues().also { KeyValueMailBehaviorStore(it).write(behavior) }

private fun MailBehavior.withPills(pills: List<InboxPill>): MailBehavior = copy(list = list.copy(pills = pills))

/** These pills with each folder's ids changed by [rename]; a folder it does not know loses its pill. */
private fun List<InboxPill>.renamed(rename: (FolderKey) -> FolderKey?): List<InboxPill> =
    mapNotNull { pill ->
        if (pill is InboxPill.Folder) {
            rename(FolderKey(pill.accountId, pill.folderId))?.let { InboxPill.Folder(it.accountId, it.mailboxId) }
        } else {
            pill
        }
    }

/** The file's pills in its order, then the folder pills that stay here. */
private fun List<InboxPill>.replacedBy(
    file: List<InboxPill>,
    target: ImportTarget,
): List<InboxPill> {
    val folders = filterIsInstance<InboxPill.Folder>().associateBy { it }
    return (file.renamed(target::folder) + target.kept(folders) { it.accountId }.values).distinct()
}

/**
 * These settings with the pinned saved views of [here] in place of the file's. A settings file holds
 * no views, so its pins of them name nothing on this device.
 */
private fun MailBehavior.withViewsOf(here: MailBehavior): MailBehavior {
    val own = here.sidebar.layout
    val file = sidebar.layout
    val layout =
        file.copy(
            pinned = file.pinned.filter { it !is SidebarPin.View } + own.pinned.filterIsInstance<SidebarPin.View>(),
            sizes = file.sizes.filterKeys { it !is SidebarPin.View } + own.sizes.filterKeys { it is SidebarPin.View },
        )
    val startPage = sidebar.startPage.takeUnless { it is SidebarPin.View } ?: here.sidebar.startPage
    return copy(sidebar = SidebarBehavior(layout, startPage))
}

private fun MailBehavior.withSendersOf(
    here: MailBehavior,
    mode: SettingsImportMode,
): MailBehavior {
    if (mode == SettingsImportMode.Replace) return this
    val senders = here.list.categories.senders + list.categories.senders
    return copy(list = list.copy(categories = list.categories.copy(senders = senders)))
}

/** A delay Settings does not offer could hold a message for days, so it is not taken. */
private fun MailBehavior.withUndoSendOf(here: MailBehavior): MailBehavior =
    if (write.undoSendSeconds in UNDO_SEND_CHOICES) {
        this
    } else {
        copy(write = write.copy(undoSendSeconds = here.write.undoSendSeconds))
    }

/**
 * These settings without what an import may not start by itself. Remote images and website icons
 * load at most what they load [here], and the date model stays off while it is not in use here, since
 * each makes Mail contact other servers. Read later stays off while it is off here, since turning it on
 * creates a folder on each account's server.
 */
private fun MailBehavior.staysAsClosedAs(here: MailBehavior): MailBehavior {
    val closed =
        copy(
            read =
                read.copy(
                    remoteImages = minOf(read.remoteImages, here.read.remoteImages, compareBy { it.reach }),
                    dateModel = read.dateModel && here.read.dateModel && (here.read.findDates || !read.findDates),
                ),
            avatars = avatars.copy(websiteIcons = avatars.websiteIcons && here.avatars.websiteIcons),
        )
    return if (readLater && here.readLater) closed else closed.withReadLater(false)
}

/** How many senders' servers this choice contacts, least first. */
private val RemoteImages.reach: Int
    get() =
        when (this) {
            RemoteImages.Never -> 0
            RemoteImages.Known -> 1
            RemoteImages.Always -> 2
        }
