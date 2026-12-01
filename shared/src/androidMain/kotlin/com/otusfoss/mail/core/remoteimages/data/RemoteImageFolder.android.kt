package com.otusfoss.mail.core.remoteimages.data

import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem

/**
 * The app's private files are out of backups and device transfers by the manifest's rules, which
 * also name this folder, so it only needs to exist.
 */
internal actual fun prepareRemoteImageRoot(root: Path) = SystemFileSystem.createDirectories(root)
