package com.otusfoss.mail.core.settingsfile.domain

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/** Why a picked file cannot be imported. */
enum class SettingsFileProblem {
    /** The device could not read the file. */
    Unreadable,
    NotSettings,
    TooLarge,
    Damaged,

    /** A later version of Mail made it in a format this one does not know. */
    Newer,
}

/** What reading a file's text gave: the settings, or the problem that refuses the file. */
sealed interface SettingsFileRead {
    data class Valid(
        val file: SettingsFile,
    ) : SettingsFileRead

    data class Refused(
        val problem: SettingsFileProblem,
    ) : SettingsFileRead
}

/** The most bytes a settings file may have. */
const val MAX_SETTINGS_FILE_BYTES = 1024 * 1024

fun SettingsFile.encoded(): String = settingsJson.encodeToString(SettingsFile.serializer(), this)

/**
 * Reads [text] as a settings file. Fields and sections this version does not know are ignored; a
 * file past the limits, or in a later format, is refused before any section is read.
 */
fun readSettingsFile(text: String): SettingsFileRead {
    val root = if (text.length > MAX_SETTINGS_FILE_BYTES) null else text.removePrefix(BYTE_ORDER_MARK).parsed()
    val problem = if (root == null) problemOfUnparsed(text) else root.problem()
    return if (root == null || problem != null) {
        SettingsFileRead.Refused(problem ?: SettingsFileProblem.Damaged)
    } else {
        root.settings()
    }
}

/** Why [text], which was too long to parse or is no JSON, is refused. */
private fun problemOfUnparsed(text: String): SettingsFileProblem =
    when {
        text.length > MAX_SETTINGS_FILE_BYTES -> SettingsFileProblem.TooLarge
        SETTINGS_FORMAT in text -> SettingsFileProblem.Damaged
        else -> SettingsFileProblem.NotSettings
    }

private fun JsonElement.settings(): SettingsFileRead =
    try {
        val file = settingsJson.decodeFromJsonElement(SettingsFile.serializer(), this)
        // Two accounts under one id would give both accounts' settings to one of them.
        if (file.accounts.distinctBy { it.id }.size == file.accounts.size) {
            SettingsFileRead.Valid(file)
        } else {
            SettingsFileRead.Refused(SettingsFileProblem.Damaged)
        }
    } catch (expected: IllegalArgumentException) {
        // A field of the wrong type, or a missing one; SerializationException is one of these.
        SettingsFileRead.Refused(SettingsFileProblem.Damaged)
    }

private fun String.parsed(): JsonElement? =
    try {
        settingsJson.parseToJsonElement(this)
    } catch (expected: IllegalArgumentException) {
        null
    }

private fun JsonElement.problem(): SettingsFileProblem? {
    val fields = (this as? JsonObject).orEmpty()
    val version = (fields["version"] as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull ?: 0
    return when {
        (fields["format"] as? JsonPrimitive)?.contentOrNull != SETTINGS_FORMAT -> SettingsFileProblem.NotSettings
        version > SETTINGS_VERSION -> SettingsFileProblem.Newer
        version < 1 || nestsDeeperThan(MAX_DEPTH) -> SettingsFileProblem.Damaged
        holdsMoreThan(MAX_ENTRIES) -> SettingsFileProblem.TooLarge
        else -> null
    }
}

private val JsonElement.children: Collection<JsonElement>
    get() =
        when (this) {
            is JsonObject -> values
            is JsonArray -> this
            is JsonPrimitive -> emptyList()
        }

/** Stops at [levels], so a file nested thousands deep cannot exhaust the stack. */
private fun JsonElement.nestsDeeperThan(levels: Int): Boolean =
    children.any { levels == 0 || it.nestsDeeperThan(levels - 1) }

/** Whether any one list or object in here has more than [entries]. */
private fun JsonElement.holdsMoreThan(entries: Int): Boolean =
    children.size > entries || children.any { it.holdsMoreThan(entries) }

private val settingsJson =
    Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }

private const val MAX_DEPTH = 32
private const val MAX_ENTRIES = 10_000
private const val BYTE_ORDER_MARK = "\uFEFF"
