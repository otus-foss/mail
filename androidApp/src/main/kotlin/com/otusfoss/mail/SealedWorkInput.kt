package com.otusfoss.mail

import androidx.work.Data
import com.otusfoss.core.storage.TextCipher

/**
 * WorkManager keeps a work's input in a database of its own, unencrypted, also for a while after
 * the work ended. What a reader of that file must not learn goes in sealed, under [key].
 */
internal fun Data.Builder.putSealed(
    key: String,
    text: String,
    cipher: TextCipher,
): Data.Builder = putByteArray(key, cipher.sealBytes(text.encodeToByteArray(), key))

/** The text [putSealed] put under [key]; null when there is none, or it does not open. */
internal fun Data.sealed(
    key: String,
    cipher: TextCipher,
): String? = getByteArray(key)?.let { cipher.openBytes(it, key) }?.decodeToString()
