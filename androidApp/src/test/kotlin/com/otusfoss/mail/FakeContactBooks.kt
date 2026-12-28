package com.otusfoss.mail

import kotlinx.io.IOException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Ada's address books for [FakeFolderServer]: `AddressBook/get`, and `ContactCard/query` and `/get`
 * over [cards], JSContact cards as JSON. It has no states to follow, so every load reads them all.
 * With [studio] cards, Jordan shares the Studio book that holds them, which Ada can only read.
 */
class FakeContactBooks(
    val cards: MutableList<String> = demoCards(),
    private val studio: List<String> = emptyList(),
) {
    /** When set, no book takes changes anymore, as when a share turns read only. */
    var readOnly = false

    /** When set, requests about contacts fail as they do without a connection. */
    var offline = false

    /** The `update` patches of every `ContactCard/set`, which are answered but not applied. */
    val updates = mutableListOf<JsonObject>()

    /** Jordan's account in Ada's session. */
    val sharedAccount: String get() = if (studio.isEmpty()) "" else STUDIO_ACCOUNT

    fun answer(
        method: String,
        arguments: JsonObject,
    ): JsonObject? {
        if (offline) throw IOException("No connection")
        val inStudio = arguments["accountId"]?.jsonPrimitive?.content == STUDIO_ID
        val books = if (inStudio) listOf(STUDIO_BOOK) else BOOKS
        val cards = (if (inStudio) studio else cards).map { Json.parseToJsonElement(it).jsonObject }
        return when (method) {
            "AddressBook/get" -> listResult("b1", books.map { Json.parseToJsonElement(it.withRights()) })
            "AddressBook/changes", "ContactCard/changes" -> null
            "ContactCard/query" -> buildJsonObject { put("ids", cards.map { it.id }.toJsonArray()) }
            "ContactCard/get" -> listResult("c1", cards.filter { arguments.ids()?.contains(it.id) ?: true })
            "ContactCard/set" -> buildJsonObject { updates += arguments.getValue("update").jsonObject }
            else -> null
        }
    }

    private fun String.withRights() = if (readOnly) replace("\"mayWrite\": true", "\"mayWrite\": false") else this

    companion object {
        private const val STUDIO_ID = "j1"
        private const val STUDIO_ACCOUNT = """, "$STUDIO_ID": {"name": "Jordan", "isPersonal": false,
              "accountCapabilities": {"urn:ietf:params:jmap:contacts": {}}}"""
        private const val STUDIO_BOOK =
            """{"id": "s", "name": "Studio", "isSubscribed": true,
            "myRights": {"mayRead": true, "mayWrite": false, "mayShare": false, "mayDelete": false}}"""
        private val BOOKS =
            listOf(
                """{"id": "p", "name": "Personal", "isDefault": true, "isSubscribed": true,
                "myRights": {"mayRead": true, "mayWrite": true, "mayShare": false, "mayDelete": false}}""",
                """{"id": "w", "name": "Work", "sortOrder": 1, "isSubscribed": true,
                "myRights": {"mayRead": true, "mayWrite": true, "mayShare": false, "mayDelete": false}}""",
            )

        /** A JSContact card in [book] named [name], with [fields] such as `"emails": {...}` added. */
        fun card(
            id: String,
            name: String,
            book: String = "p",
            fields: String = "",
        ): String =
            """{"@type": "Card", "version": "1.0", "id": "$id", "uid": "urn:uuid:$id",
            "addressBookIds": {"$book": true}, "name": {"full": "$name"}${if (fields.isEmpty()) "" else ", $fields"}}"""

        private fun email(address: String) = """"emails": {"e1": {"address": "$address"}}"""

        fun demoCards(): MutableList<String> =
            mutableListOf(
                card(
                    "grace",
                    "Grace Hopper",
                    "w",
                    """"emails": {"e1": {"address": "grace@navy.example", "contexts": {"work": true}},
                    "e2": {"address": "grace@home.example", "contexts": {"private": true}}},
                    "phones": {"p1": {"number": "+1 202 555 0147", "features": {"mobile": true}}},
                    "organizations": {"o1": {"name": "US Navy"}}, "titles": {"t1": {"name": "Rear Admiral"}},
                    "notes": {"n1": {"note": "Met at the compiler workshop."}}""",
                ),
                card("alan", "Alan Turing", fields = email("alan@bletchley.example")),
                card("charles", "Charles Babbage", fields = email("charles@engines.example")),
                card("edsger", "Edsger Dijkstra", "w", email("edsger@eindhoven.example")),
                card("katherine", "Katherine Johnson", fields = email("katherine@nasa.example")),
                card("linus", "Linus Torvalds", "w", email("linus@kernel.example")),
                card("margaret", "Margaret Hamilton", fields = email("margaret@apollo.example")),
                card("barbara", "Barbara Liskov", "w", email("barbara@mit.example")),
                card(
                    "team",
                    "Compiler team",
                    "w",
                    """"kind": "group", "members": {"urn:uuid:grace": true, "urn:uuid:edsger": true,
                    "urn:uuid:barbara": true}""",
                ),
            )
    }
}

/** The methods a [FakeContactBooks] answers. */
internal val CONTACT_METHODS =
    setOf(
        "AddressBook/get",
        "AddressBook/changes",
        "ContactCard/query",
        "ContactCard/get",
        "ContactCard/changes",
        "ContactCard/set",
    )
