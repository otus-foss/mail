package com.otusfoss.mail.core.settings.data

import com.otusfoss.mail.core.mailbox.FolderKey
import com.otusfoss.mail.core.messages.domain.RemoteImages
import com.otusfoss.mail.core.settings.domain.InboxPill
import com.otusfoss.mail.core.settings.domain.MailBehavior
import com.otusfoss.mail.core.settings.domain.SidebarBehavior
import com.otusfoss.mail.core.settings.domain.SidebarPin
import com.otusfoss.mail.core.settings.domain.UNDO_SEND_CHOICES
import com.otusfoss.mail.core.settingsfile.domain.FileIds
import com.otusfoss.mail.core.settingsfile.domain.ImportTarget
import com.otusfoss.mail.core.settingsfile.domain.SettingsChange
import com.otusfoss.mail.core.settingsfile.domain.SettingsPart
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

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
            if (PILLS in section.keys) {
                behavior.withPills(behavior.list.pills.renamed(ids::folder))
            } else {
                behavior
            }
        return JsonObject(jsonOf(named).values.filterKeys { it in section.keys })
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
        return KeyValueMailBehaviorStore(jsonOf(this).with(saved, section.importKeys(saved)))
            .read()
            .let { file -> file.withPills(pills?.let { list.pills.replacedBy(it, target) } ?: list.pills) }
            .let { file -> if (SIDEBAR in section.keys) file.withViewsOf(this) else file }
            .withUndoSendOf(this)
            .staysAsClosedAs(this)
    }
}

private fun BehaviorSection.importKeys(saved: JsonObject): Set<String> {
    if (this != BehaviorSection.Reading) return keys
    // JsonValues accepts lists of lines. A highlight choice must be a single known string.
    return keys.filterTo(mutableSetOf()) { key ->
        when (key) {
            PHRASE_HIGHLIGHTS -> decodeHighlightLength(saved.scalarString(key)) != null
            HIGHLIGHT_AMOUNT -> decodeHighlightAmount(saved.scalarString(key)) != null
            else -> true
        }
    }
}

private fun JsonObject.scalarString(key: String): String? =
    (get(key) as? JsonPrimitive)?.takeIf { it.isString }?.content

/** [behavior] as the store keeps it. */
private fun jsonOf(behavior: MailBehavior): JsonValues =
    JsonValues().also { KeyValueMailBehaviorStore(it).write(behavior) }

private fun MailBehavior.withPills(pills: List<InboxPill>): MailBehavior = copy(list = list.copy(pills = pills))

/** Only filters and known folders travel between devices. Views stay on the device that saved them. */
private fun List<InboxPill>.renamed(rename: (FolderKey) -> FolderKey?): List<InboxPill> =
    mapNotNull { pill ->
        when (pill) {
            is InboxPill.View -> null
            is InboxPill.Folder -> rename(FolderKey(pill.accountId, pill.folderId))?.toPill()
            else -> pill
        }
    }

private fun FolderKey.toPill() = InboxPill.Folder(accountId, mailboxId)

/** Keep local views in both import modes. A settings file cannot supply their filters. */
private fun List<InboxPill>.replacedBy(
    file: List<InboxPill>,
    target: ImportTarget,
): List<InboxPill> {
    val folders = filterIsInstance<InboxPill.Folder>().associateBy { it }
    val imported = (file.renamed(target::folder) + target.kept(folders) { it.accountId }.values).distinct()
    return imported + filterIsInstance<InboxPill.View>()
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
