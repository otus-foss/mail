package com.otusfoss.mail.feature.contacts.domain

import com.otusfoss.core.jscontact.JsContactJson
import com.otusfoss.mail.core.storage.StoreField
import com.otusfoss.mail.core.storage.StoreSpec
import com.otusfoss.mail.core.storage.TextCodec
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer

/**
 * The device's own contact data: changes waiting for the server, cards shown as one person,
 * duplicate pairs the user said are different people, each login's frequent scores, and the
 * photo each address in each login's mail was last given. Values are JSON text under fixed keys;
 * one that no longer reads counts as none rather than stopping the app.
 */
object ContactStore : StoreSpec<String, String>("contacts", TextCodec.Text, TextCodec.Text) {
    val EDITS = StoreField("edits", TextCodec.json(ListSerializer(ContactEdit.serializer()), JsContactJson))
    val LINKS = StoreField("links", KEY_SETS)
    val DISMISSED = StoreField("dismissed", KEY_SETS)
    val FREQUENT =
        StoreField(
            "frequent",
            TextCodec.json(MapSerializer(String.serializer(), FrequentScan.serializer()), JsContactJson),
        )

    val PHOTOS =
        StoreField(
            "photos",
            TextCodec.json(
                MapSerializer(String.serializer(), MapSerializer(String.serializer(), String.serializer())),
                JsContactJson,
            ),
        )

    /**
     * [saved] without [loginId]'s waiting changes, its cards among those shown as one and dismissed
     * pairs, its frequent scores, and its photos, so nothing of a removed account stays on the device.
     */
    fun forget(
        saved: Map<String, String>,
        loginId: String,
    ): Map<String, String> {
        fun others(field: StoreField<List<Set<CardKey>>>) =
            field.entry(
                field
                    .of(saved)
                    .orEmpty()
                    .map { set -> set.filterNot { it.loginId == loginId }.toSet() }
                    .filter { it.size > 1 },
            )
        val edits = EDITS.of(saved).orEmpty()
        val dropped = edits.filter { it.key.loginId == loginId }.map { it.id }.toSet()
        // A delete that waits for a dropped change goes with it, or a merge never saved loses the other card.
        val kept = edits.filterNot { it.id in dropped || (it as? ContactEdit.Delete)?.waitsFor in dropped }
        return saved +
            listOfNotNull(
                EDITS.entry(kept),
                others(LINKS),
                others(DISMISSED),
                FREQUENT.of(saved)?.takeIf { loginId in it }?.let { FREQUENT.entry(it - loginId) },
                PHOTOS.of(saved)?.takeIf { loginId in it }?.let { PHOTOS.entry(it - loginId) },
            )
    }
}

/** Sets of card keys as JSON, for [ContactLinks] and dismissed duplicates. */
private val KEY_SETS =
    TextCodec
        .json(ListSerializer(ListSerializer(CardKey.serializer())), JsContactJson)
        .map<List<Set<CardKey>>>({ lists -> lists.map { it.toSet() } }, { sets -> sets.map { it.toList() } })
