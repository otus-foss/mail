package com.otusfoss.mail

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject

/**
 * Ada's address books for [FakeFolderServer]: `AddressBook/get`, and `ContactCard/query` and `/get`
 * over [cards], JSContact cards as JSON. It has no states to follow, so every load reads them all.
 */
class FakeContactBooks(
    val cards: MutableList<String> = demoCards(),
) {
    fun answer(
        method: String,
        arguments: JsonObject,
    ): JsonObject? =
        when (method) {
            "AddressBook/get" -> listResult("b1", BOOKS.map { Json.parseToJsonElement(it) })
            "AddressBook/changes", "ContactCard/changes" -> null
            "ContactCard/query" -> buildJsonObject { put("ids", parsed().map { it.id }.toJsonArray()) }
            "ContactCard/get" -> listResult("c1", parsed().filter { arguments.ids()?.contains(it.id) ?: true })
            else -> null
        }

    private fun parsed() = cards.map { Json.parseToJsonElement(it).jsonObject }

    companion object {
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
    setOf("AddressBook/get", "AddressBook/changes", "ContactCard/query", "ContactCard/get", "ContactCard/changes")
