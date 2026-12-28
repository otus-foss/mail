package com.otusfoss.mail.feature.contacts.domain

import com.otusfoss.core.jscontact.Card
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * A change made on the device that the server has not confirmed yet. Changes wait in order and
 * survive a restart, so an edit made offline is sent once there is a connection. [id] tells the
 * changes apart; a created card is known by `local:<id>` until the server names it.
 */
@Serializable
sealed interface ContactEdit {
    val id: String

    /** The card the change is about. */
    val key: CardKey

    /**
     * A change this one depends on, such as the merged card a merge saves: it is not sent while
     * that change still waits, or once the server refused it.
     */
    val waitsFor: String? get() = null

    /**
     * A new [card] in [book]. [sent] is the card as a try sent it, kept until the server answers,
     * since a lost answer may hide that the server stored it.
     */
    @Serializable
    @SerialName("create")
    data class Create(
        override val id: String,
        val book: BookKey,
        val card: Card,
        val sent: Card? = null,
    ) : ContactEdit {
        override val key: CardKey get() = CardKey(book.loginId, book.accountId, localId(id))
    }

    @Serializable
    @SerialName("update")
    data class Update(
        override val id: String,
        override val key: CardKey,
        val before: Card,
        val after: Card,
        override val waitsFor: String? = null,
    ) : ContactEdit

    /** Removes the card. */
    @Serializable
    @SerialName("delete")
    data class Delete(
        override val id: String,
        override val key: CardKey,
        override val waitsFor: String? = null,
    ) : ContactEdit

    companion object {
        fun localId(id: String): String = "$LOCAL_PREFIX$id"

        fun isLocal(cardId: String): Boolean = cardId.startsWith(LOCAL_PREFIX)

        private const val LOCAL_PREFIX = "local:"
    }
}

/** [ids] and the ids of the changes that wait for one of them, directly or through others. */
fun List<ContactEdit>.withWaiting(ids: Set<String>): Set<String> =
    fold(ids) { all, edit -> if (edit.waitsFor in all) all + edit.id else all }

/** The changes that are neither refused by the server nor waiting for one it refused. */
fun List<ContactEdit>.notRefused(refused: Map<String, ContactWriteFailure>): List<ContactEdit> {
    val stuck = withWaiting(refused.keys)
    return filterNot { it.id in stuck }
}
