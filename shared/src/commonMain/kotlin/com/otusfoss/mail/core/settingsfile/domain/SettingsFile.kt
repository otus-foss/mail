package com.otusfoss.mail.core.settingsfile.domain

import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/**
 * An exported settings file; see docs/settings-file.md. [sections] holds one object per kind of
 * setting, each written and read by the [SettingsPart] of that key. [accounts] lists only the
 * accounts whose own settings a section holds. [format] and [version] are written first, so a file
 * that was cut off still says what it was.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class SettingsFile(
    @EncodeDefault val format: String = SETTINGS_FORMAT,
    @EncodeDefault val version: Int = SETTINGS_VERSION,
    val accounts: List<FileAccount>,
    val sections: Map<String, JsonObject>,
)

/**
 * An account as the file names it: [id] and the ids of its [folders] mean something in this file
 * only. Each folder is its path of names from the top level down.
 */
@Serializable
data class FileAccount(
    val id: String,
    val address: String,
    val folders: Map<String, List<String>> = emptyMap(),
)

/** Marks a JSON file as Otus Mail settings. */
const val SETTINGS_FORMAT = "otus-mail-settings"

/**
 * Goes up when an older version can no longer read the file as it was meant. A new section or field
 * needs no new version.
 */
const val SETTINGS_VERSION = 1
