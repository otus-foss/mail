package com.otusfoss.mail.core.remoteimages.data

import kotlinx.io.files.Path

/**
 * Makes sure [root] exists, kept out of backups, with the platform's file protection, before an
 * image goes in. It runs again in each process rather than trusting an earlier run, and throws an
 * `IOException` when the folder cannot be marked, so no image is written into a folder a backup
 * would copy.
 */
internal expect fun prepareRemoteImageRoot(root: Path)

/** The folder that keeps the relay route's images, in Android's private files or iOS's Application Support. */
const val REMOTE_IMAGES_FOLDER: String = "remote-images"
