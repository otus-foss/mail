package com.otusfoss.mail.feature.notifications.presentation

import com.otusfoss.mail.core.settingsfile.domain.SettingsFile
import com.otusfoss.mail.core.settingsfile.domain.SettingsImportMode
import com.otusfoss.mail.feature.notifications.domain.InstantPush
import com.otusfoss.mail.feature.notifications.domain.NotificationPreviewStore
import com.otusfoss.mail.feature.notifications.domain.NotificationPreviews.Device
import com.otusfoss.mail.feature.notifications.domain.NotificationPreviews.Hidden
import com.otusfoss.mail.feature.notifications.domain.PreviewChoices
import com.otusfoss.mail.feature.notifications.domain.PushDeliveryStatus
import com.otusfoss.mail.feature.notifications.domain.PushDistributor
import com.otusfoss.mail.testing.FileDevice
import kotlinx.coroutines.CoroutineScope
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PreviewPartTest {
    private val old = FileDevice("old")
    private val new = FileDevice("new")

    private val before =
        PreviewChoices(
            Hidden,
            mapOf(old.ada to Device, "gone" to Hidden),
            mapOf(old.grace to mapOf("team@example.org" to Hidden)),
        )
    private val here =
        PreviewChoices(
            Device,
            mapOf(new.ada to Hidden, new.grace to Hidden),
            mapOf(new.grace to mapOf("me@example.org" to Hidden)),
        )

    private fun importedOver(
        choices: PreviewChoices,
        mode: SettingsImportMode,
    ): PreviewChoices? {
        val state = state(choices)
        assertTrue(new.import(old.export(PreviewPart(state(before))), PreviewPart(state), mode = mode))
        return state.previews
    }

    @Test
    fun choicesMoveToTheAccountWithTheSameAddress() {
        val expected =
            PreviewChoices(
                Hidden,
                mapOf(new.ada to Device),
                mapOf(new.grace to mapOf("team@example.org" to Hidden)),
            )
        assertEquals(expected, importedOver(PreviewChoices(), SettingsImportMode.Merge))
        assertEquals(expected, importedOver(here, SettingsImportMode.Replace))
    }

    @Test
    fun mergeKeepsTheChoicesTheFileDoesNotMake() {
        val expected =
            PreviewChoices(
                Hidden,
                mapOf(new.ada to Device, new.grace to Hidden),
                mapOf(new.grace to mapOf("me@example.org" to Hidden, "team@example.org" to Hidden)),
            )
        assertEquals(expected, importedOver(here, SettingsImportMode.Merge))
    }

    @Test
    fun aChoiceThisVersionDoesNotKnowKeepsTheOneHere() {
        listOf(JsonPrimitive("sender"), JsonNull).forEach { unknown ->
            val state = state(PreviewChoices(Hidden))
            val section = JsonObject(mapOf("previews" to unknown))
            val file = SettingsFile(accounts = emptyList(), sections = mapOf("previews" to section))
            assertTrue(new.import(file, PreviewPart(state)))
            assertEquals(Hidden, state.previews?.all)
        }
    }

    @Test
    fun replacingKeepsTheHiddenMailWhoseChoiceThisVersionDoesNotKnow() {
        val addressed =
            PreviewChoices(
                Device,
                mapOf(old.ada to Hidden),
                mapOf(old.grace to mapOf("me@example.org" to Hidden)),
            )
        val file = old.export(PreviewPart(state(addressed)))
        val unknown =
            file.copy(
                sections =
                    file.sections.mapValues { (_, section) ->
                        JsonObject(
                            section.mapValues { (key, value) ->
                                if (key ==
                                    "previews"
                                ) {
                                    value
                                } else {
                                    JsonPrimitive("sender")
                                }
                            },
                        )
                    },
            )
        val state = state(here)
        assertTrue(new.import(unknown, PreviewPart(state), mode = SettingsImportMode.Replace))
        val kept =
            PreviewChoices(Device, mapOf(new.ada to Hidden), mapOf(new.grace to mapOf("me@example.org" to Hidden)))
        assertEquals(kept, state.previews)
    }

    private fun state(choices: PreviewChoices) =
        NotificationSettingsState(NoPush, CoroutineScope(EmptyCoroutineContext), MemoryStore(choices))

    private class MemoryStore(
        private var saved: PreviewChoices,
    ) : NotificationPreviewStore {
        override fun read() = saved

        override fun write(choices: PreviewChoices) {
            saved = choices
        }
    }

    private object NoPush : InstantPush {
        override suspend fun distributors() = emptyList<PushDistributor>()

        override suspend fun current(): PushDistributor? = null

        override suspend fun use(distributor: PushDistributor?) = Unit

        override suspend fun statuses() = emptyMap<String, PushDeliveryStatus>()

        override suspend fun forget(loginId: String) = Unit
    }
}
