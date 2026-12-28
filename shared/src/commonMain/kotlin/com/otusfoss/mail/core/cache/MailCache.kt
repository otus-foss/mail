package com.otusfoss.mail.core.cache

/** The kinds of server objects Mail keeps on the device. Each login keeps its own. */
enum class CacheKind {
    /** Mailbox objects (RFC 8621, section 2), with their counts. */
    Mailbox,

    /** Email objects with every property a list row shows. */
    Email,

    /** Email objects with only what a conversation counts: people, date, keywords, and mailboxes. */
    Member,

    /** Thread objects (RFC 8621, section 3): the ids of a thread's emails. */
    Thread,

    /** The list headers of newsletter emails, as the Subscriptions page last read them from the server. */
    Newsletter,

    /**
     * Email objects of long conversations, as the Read view's pages read them. Their keywords and
     * mailboxes are those of the last read, so a page takes them from the server, or offline from
     * the [Member] copy.
     */
    Page,

    /** An email's text and HTML body values. Emails never change, so a body stays valid. */
    Body,

    /** The Inbox category the device sorted an email into, with its reasons and the classifier's version. */
    Category,

    /** AddressBook objects (RFC 9610, section 2), by account id and book id. */
    AddressBook,

    /** ContactCard objects (RFC 9610, section 3), by account id and card id. */
    ContactCard,

    /** What the date finder read in an email. It outlives the email's body. */
    Dates,
}

/**
 * What Mail keeps of each login's mail on the device, so lists open before the server answers and
 * stay readable offline. It stores server objects as JSON text under their id, and named values
 * such as sync states. It knows nothing of JMAP; callers encode and decode the objects.
 */
interface MailCache {
    /**
     * The objects of [kind] with [ids] that the cache holds, by id, all from one moment: a write that
     * lands meanwhile shows in each of them or in none.
     */
    suspend fun read(
        loginId: String,
        kind: CacheKind,
        ids: Collection<String>,
    ): Map<String, String>

    /**
     * Those of [ids] that [read] would give an object of [kind] for. It reads as few objects as it can,
     * so it is the way to ask about kinds as large as bodies.
     */
    suspend fun held(
        loginId: String,
        kind: CacheKind,
        ids: Collection<String>,
    ): Set<String>

    /** Every object of [kind] the cache holds for [loginId], by id. */
    suspend fun readAll(
        loginId: String,
        kind: CacheKind,
    ): Map<String, String>

    /**
     * The ids of the objects of [kind] the cache holds for [loginId], newest received first and those
     * without a received time last. It reads no object, so it is cheap for kinds as large as bodies.
     */
    suspend fun ids(
        loginId: String,
        kind: CacheKind,
    ): Set<String>

    /** The value saved under [key], such as an `Email` state; null when none is. */
    suspend fun value(
        loginId: String,
        key: String,
    ): String?

    /** Applies [changes] together: either all of them are saved or none is. */
    suspend fun write(
        loginId: String,
        changes: CacheWrite.() -> Unit,
    )

    /**
     * Removes [kind]'s objects received before their login's cutoff in [cutoffs], but not those that
     * their login's entry in [spared] says to leave.
     */
    suspend fun trim(
        kind: CacheKind,
        cutoffs: TrimCutoffs,
        spared: Map<String, SparedObject> = emptyMap(),
    )

    /** The bytes of each login's objects and values as stored, by login id. */
    suspend fun sizes(): Map<String, Long>

    /** Removes everything kept for [loginId], such as when the account is removed. */
    suspend fun forget(loginId: String)
}

/**
 * The received time in milliseconds before which [MailCache.trim] removes: [default] for a login
 * that [byLogin] does not name, else its own. A null keeps everything of that login.
 */
data class TrimCutoffs(
    val default: Long,
    val byLogin: Map<String, Long?> = emptyMap(),
) {
    fun of(loginId: String): Long? = if (loginId in byLogin) byLogin[loginId] else default
}

/** Whether [MailCache.trim] leaves an old object, by its id and JSON. */
typealias SparedObject = (id: String, json: String) -> Boolean

/** The changes of one [MailCache.write]. */
interface CacheWrite {
    /** Saves [json] as the object of [kind] with [id], replacing one saved before. */
    fun put(
        kind: CacheKind,
        id: String,
        json: String,
        receivedMillis: Long? = null,
    )

    fun remove(
        kind: CacheKind,
        ids: Collection<String>,
    )

    /** Removes every object of [kind]. */
    fun clear(kind: CacheKind)

    /** Saves [value] under [key]; null removes it. */
    fun putValue(
        key: String,
        value: String?,
    )
}
