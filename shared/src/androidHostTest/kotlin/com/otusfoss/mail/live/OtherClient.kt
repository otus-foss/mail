package com.otusfoss.mail.live

import com.otusfoss.core.jmap.GetMethod
import com.otusfoss.core.jmap.JmapAuth
import com.otusfoss.core.jmap.JmapCapability
import com.otusfoss.core.jmap.JmapConnection
import com.otusfoss.core.jmap.JmapIds
import com.otusfoss.core.jmap.JmapType
import com.otusfoss.core.jmap.QueryMethod
import com.otusfoss.core.jmap.SetMethod
import com.otusfoss.core.jmap.filterCondition
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import kotlin.random.Random
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * Another mail client of [username]: it puts mail in place and reads back what the server holds,
 * without going through any code of the app under test.
 */
internal class OtherClient(
    val server: LiveServer,
    val username: String,
) {
    val connection = JmapConnection(liveClient(), server.url, JmapAuth.Basic(username, server.password))

    suspend fun account(capability: String = JmapCapability.MAIL): String =
        requireNotNull(connection.session().accountFor(capability)) { "$username has no $capability account" }

    /** What the server says of [capability] for the account that offers it; null when none does. */
    suspend fun capability(capability: String): JsonObject? {
        val session = connection.session()
        return session.accountFor(capability)?.let { session.accounts.getValue(it).capabilityObjects[capability] }
    }

    suspend fun mailboxes(accountId: String? = null): List<JsonObject> =
        connection.call(GetMethod(MAILBOX, accountId ?: account())).list

    /** The mailbox with [role], such as `inbox`. */
    suspend fun mailbox(role: String): String =
        mailboxes().firstOrNull { it.text("role") == role }?.text("id") ?: error("No $role mailbox on ${server.name}")

    /** The mailbox with [role], made when the server gives a new account none. */
    suspend fun mailboxOrNew(
        role: String,
        name: String,
    ): String = mailboxes().firstOrNull { it.text("role") == role }?.text("id") ?: newFolder(name, role)

    /** A folder for one test's own mail. */
    suspend fun newFolder(
        name: String = unique("live"),
        role: String? = null,
    ): String {
        val folder =
            buildJsonObject {
                put("name", name)
                put("isSubscribed", true)
                if (role != null) put("role", role)
            }
        val result = connection.call(SetMethod(MAILBOX, account(), create = mapOf("n" to folder)))
        return requireNotNull(result.createdId("n")) { "Folder not created: ${result.firstError}" }
    }

    /** Creates [mails] in [mailboxId] in one request per 3, so low server limits also take them. */
    suspend fun create(
        mailboxId: String,
        mails: List<SeedMail>,
    ): List<String> =
        mails.chunked(SEED_BATCH).flatMap { chunk ->
            val objects = chunk.withIndex().associate { (at, mail) -> "m$at" to mail.toJson(mailboxId) }
            val result = connection.call(SetMethod(EMAIL, account(), create = objects))
            objects.keys.map { key ->
                requireNotNull(result.createdId(key)) { "Mail not created: ${result.firstError}" }
            }
        }

    suspend fun create(
        mailboxId: String,
        mail: SeedMail,
    ): String = create(mailboxId, listOf(mail)).single()

    suspend fun emails(
        ids: List<String>,
        properties: List<String> = EMAIL_PROPERTIES,
    ): List<JsonObject> =
        ids.chunked(SEED_BATCH).flatMap { chunk ->
            connection.call(GetMethod(EMAIL, account(), JmapIds.Of(chunk), properties)).list
        }

    suspend fun email(id: String): JsonObject? = emails(listOf(id)).firstOrNull()

    suspend fun mailboxIds(emailId: String): Set<String> = requireNotNull(email(emailId)).names("mailboxIds")

    /** Every email in [mailboxId]. */
    suspend fun emailsIn(mailboxId: String): List<JsonObject> {
        val filter = filterCondition("inMailbox", JsonPrimitive(mailboxId))
        return emails(connection.call(QueryMethod(EMAIL, account(), filter)).ids)
    }

    suspend fun emailIds(accountId: String? = null): List<String> =
        connection.call(QueryMethod(EMAIL, accountId ?: account())).ids

    suspend fun update(
        id: String,
        patch: JsonObject,
    ) {
        val result = connection.call(SetMethod(EMAIL, account(), update = mapOf(id to patch)))
        check(id in result.updated) { "Not updated: ${result.firstError}" }
    }

    suspend fun destroy(id: String) {
        val result = connection.call(SetMethod(EMAIL, account(), destroy = listOf(id)))
        check(id in result.destroyed) { "Not destroyed: ${result.firstError}" }
    }

    /** The first email with [subject] in [mailboxId], waiting for delivery. */
    suspend fun arrival(
        subject: String,
        mailboxId: String? = null,
        within: Duration = 30.seconds,
    ): JsonObject {
        val inbox = mailboxId ?: mailbox("inbox")
        return requireNotNull(eventually(within) { emailsIn(inbox).firstOrNull { it.text("subject") == subject } }) {
            "\"$subject\" did not arrive for $username"
        }
    }
}

/** A message another client stores, as it would save a received one. */
internal data class SeedMail(
    val subject: String,
    val body: String = "Hello from the other client.",
    val from: String = "grace@example.org",
    val to: String = "ada@example.org",
    val keywords: Set<String> = emptySet(),
    val receivedAt: Instant = Clock.System.now(),
    val html: String? = null,
    val messageId: String = "${unique("seed")}@example.org",
    val replyTo: String? = null,
    val attachment: SeedFile? = null,
    val listId: String? = null,
) {
    fun toJson(mailboxId: String): JsonObject =
        buildJsonObject {
            putJsonObject("mailboxIds") { put(mailboxId, true) }
            putJsonObject("keywords") { keywords.forEach { put(it, true) } }
            putJsonArray("from") { addJsonObject { put("email", from) } }
            putJsonArray("to") { addJsonObject { put("email", to) } }
            put("subject", subject)
            put("receivedAt", Instant.fromEpochSeconds(receivedAt.epochSeconds).toString())
            putJsonArray("messageId") { add(JsonPrimitive(messageId)) }
            listId?.let { put("header:List-Id:asText", "<$it>") }
            replyTo?.let { original ->
                putJsonArray("inReplyTo") { add(JsonPrimitive(original)) }
                putJsonArray("references") { add(JsonPrimitive(original)) }
            }
            putJsonObject("bodyValues") {
                putJsonObject("t") { put("value", body) }
                html?.let { putJsonObject("h") { put("value", it) } }
            }
            putJsonArray("textBody") { addJsonObject { part("t", "text/plain") } }
            html?.let { putJsonArray("htmlBody") { addJsonObject { part("h", "text/html") } } }
            attachment?.let { file ->
                putJsonArray("attachments") {
                    addJsonObject {
                        put("blobId", file.blobId)
                        put("type", file.type)
                        put("name", file.name)
                        put("disposition", "attachment")
                    }
                }
            }
        }

    private fun kotlinx.serialization.json.JsonObjectBuilder.part(
        id: String,
        type: String,
    ) {
        put("partId", id)
        put("type", type)
    }
}

/** An uploaded blob to attach. */
internal data class SeedFile(
    val blobId: String,
    val name: String,
    val type: String,
)

/** An `Email/set` patch that adds or removes one keyword. */
internal fun keywordPatch(
    keyword: String,
    on: Boolean,
): JsonObject = buildJsonObject { put("keywords/$keyword", if (on) JsonPrimitive(true) else JsonNull) }

internal fun unique(prefix: String): String = "$prefix-${Random.nextInt(0, Int.MAX_VALUE).toString(36)}"

internal fun JsonObject.text(key: String): String? = (get(key) as? JsonPrimitive)?.takeIf { it.isString }?.content

/** The names set to true in an object such as `keywords` or `mailboxIds`. */
internal fun JsonObject.names(key: String): Set<String> = get(key)?.jsonObject?.keys.orEmpty()

/** The addresses of an address list such as `to`. */
internal fun JsonObject.addresses(key: String): List<String> =
    (get(key) as? kotlinx.serialization.json.JsonArray)
        ?.jsonArray
        ?.mapNotNull { it.jsonObject["email"]?.jsonPrimitive?.content }
        .orEmpty()

internal val EMAIL = JmapType("Email", JmapCapability.MAIL, JsonObject.serializer())
internal val MAILBOX = JmapType("Mailbox", JmapCapability.MAIL, JsonObject.serializer())

private const val SEED_BATCH = 3
private val EMAIL_PROPERTIES =
    listOf("id", "mailboxIds", "keywords", "subject", "from", "to", "messageId", "inReplyTo", "threadId")
