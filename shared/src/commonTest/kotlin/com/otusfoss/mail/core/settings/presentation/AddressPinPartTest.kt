package com.otusfoss.mail.core.settings.presentation

import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.mail.core.messages.domain.MailScopeChoice
import com.otusfoss.mail.core.settings.domain.AddressPinStore
import com.otusfoss.mail.core.settingsfile.domain.FileAccount
import com.otusfoss.mail.core.settingsfile.domain.SettingsFile
import com.otusfoss.mail.core.settingsfile.domain.SettingsImportMode
import com.otusfoss.mail.core.storage.DeviceStore
import com.otusfoss.mail.testing.FileDevice
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime

class AddressPinPartTest {
    private val old = FileDevice("old")
    private val new = FileDevice("new")

    private fun pinned(vararg pins: Pair<String, String>) =
        AddressPinsState().also { state ->
            pins.forEach { (id, address) -> state.toggle(MailScopeChoice.Address(id, address)) }
        }

    @Test
    fun pinsMoveToTheAccountWithTheSameAddress() {
        val before = pinned(old.grace to "team@example.org", "gone" to "lost@example.org")
        val file = old.export(AddressPinPart(before))
        assertEquals(listOf("grace@example.org"), file.accounts.map { it.address })
        val here = pinned(new.grace to "me@example.org", new.ada to "ada@example.org")
        assertTrue(new.import(file, AddressPinPart(here)))
        assertEquals(
            mapOf(new.grace to listOf("me@example.org", "team@example.org"), new.ada to listOf("ada@example.org")),
            here.pins.byLogin(),
        )
        assertTrue(new.import(file, AddressPinPart(here), mode = SettingsImportMode.Replace))
        assertEquals(
            mapOf(new.ada to listOf("ada@example.org"), new.grace to listOf("team@example.org")),
            here.pins.byLogin(),
        )
    }

    @Test
    fun anAccountTheUserLeavesOutGetsNothing() {
        val file = old.export(AddressPinPart(pinned(old.ada to "team@example.org")))
        val here = pinned()
        assertTrue(new.import(file, AddressPinPart(here), logins = emptyMap()))
        assertEquals(emptyList(), here.pins.pins)
    }

    @Test
    fun aValueThatIsNoAddressIsSkipped() {
        val saved = listOf("a@example.org\nb@example.org", "no address", "c@example.org").map(::JsonPrimitive)
        val file =
            SettingsFile(
                accounts = listOf(FileAccount("1", "ada@example.org")),
                sections = mapOf("pinned_addresses" to JsonObject(mapOf("1" to JsonArray(saved)))),
            )
        val here = pinned()
        assertTrue(new.import(file, AddressPinPart(here)))
        assertEquals(mapOf(new.ada to listOf("c@example.org")), here.pins.byLogin())
    }

    @Test
    fun anAccountWhoseEntryCannotBeReadKeepsItsPinsOnReplace() {
        val here = pinned(new.ada to "team@example.org")
        val file = fileWith(JsonPrimitive("unreadable"))
        assertTrue(new.import(file, AddressPinPart(here), mode = SettingsImportMode.Replace))
        assertEquals(mapOf(new.ada to listOf("team@example.org")), here.pins.byLogin())
    }

    @Test
    fun aLongListIsAddedOnceAndWithoutAPause() {
        val addresses = List(10_000) { JsonPrimitive("$it@example.org") }
        val here = pinned(new.ada to "0@EXAMPLE.ORG")
        val took = measureTime { assertTrue(new.import(fileWith(JsonArray(addresses)), AddressPinPart(here))) }
        assertEquals(10_000, here.pins.pins.size)
        assertTrue(took < 3.seconds, "took $took")
    }

    @Test
    fun pinsTheDeviceCannotStoreFailTheImport() {
        val full =
            object : InMemoryStringMapStore() {
                override fun commit(values: Map<String, String>) = false
            }
        val here = AddressPinsState(DeviceStore(full, AddressPinStore))
        assertFalse(new.import(fileWith(JsonArray(listOf(JsonPrimitive("a@example.org")))), AddressPinPart(here)))
        assertEquals(emptyList(), here.pins.pins)
    }

    private fun fileWith(entry: JsonElement) =
        SettingsFile(
            accounts = listOf(FileAccount("1", "ada@example.org")),
            sections = mapOf("pinned_addresses" to JsonObject(mapOf("1" to entry))),
        )
}
