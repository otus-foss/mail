package com.otusfoss.mail.core.settingsfile.domain

import kotlinx.serialization.json.JsonObject

/**
 * One section of a [SettingsFile]: the settings one feature owns, under [key]. [title] names them
 * on the import sheet. To add a kind of setting to the file, add a part.
 */
interface SettingsPart {
    val key: String
    val title: String

    /** The settings to save, with accounts and folders named by [ids]; null when there are none. */
    fun export(ids: FileIds): JsonObject?

    /**
     * The changes that bring [saved] here, made only once the user has confirmed them. What
     * [saved] leaves out, or this version cannot read, stays as it is. No change may send mail,
     * change anything on a server, or let Mail contact a host it does not contact now.
     */
    fun changes(
        saved: JsonObject,
        target: ImportTarget,
    ): List<SettingsChange>
}

/** One change to the settings here. [make] makes it and returns what undoes it. */
fun interface SettingsChange {
    fun make(): () -> Unit
}

/**
 * How an import treats lists the user fills, such as folder colors. Single settings take the file's
 * value either way.
 */
enum class SettingsImportMode {
    /** Keeps the entries here and adds the file's; the file wins where both have one. */
    Merge,

    /** Keeps only the file's entries. An account here that no account in the file goes to stays as it is. */
    Replace,
}

/** The file that holds what every part saves. */
fun List<SettingsPart>.export(ids: FileIds): SettingsFile {
    val sections = mapNotNull { part -> part.export(ids)?.let { part.key to it } }.toMap()
    return SettingsFile(accounts = ids.accounts, sections = sections)
}

/** The parts [file] has a section for. */
fun List<SettingsPart>.foundIn(file: SettingsFile): List<SettingsPart> = filter { it.key in file.sections }

/** Makes every change [file] asks for. False when one failed; the ones before it are then undone. */
fun List<SettingsPart>.import(
    file: SettingsFile,
    target: ImportTarget,
): Boolean {
    val undo = mutableListOf<() -> Unit>()
    return try {
        foundIn(file)
            .flatMap { it.changes(file.sections.getValue(it.key), target) }
            .forEach { undo += it.make() }
        true
    } catch (_: Exception) {
        undo.asReversed().forEach { runCatching(it) }
        false
    }
}
