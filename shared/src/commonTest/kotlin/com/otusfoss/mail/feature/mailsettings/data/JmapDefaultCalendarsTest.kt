package com.otusfoss.mail.feature.mailsettings.data

import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.FakeCalendarServer
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class JmapDefaultCalendarsTest {
    private fun repository(server: FakeCalendarServer) = JmapDefaultCalendars(server.connections)

    @Test
    fun itOffersTheCalendarsEventsCanGoToWithTheServersDefault() =
        runTest {
            val read = assertNotNull(repository(FakeCalendarServer()).read(ADA_LOGIN.id))

            assertEquals(listOf("home", "work"), read.calendars.map { it.id })
            assertEquals("work", read.chosen?.id)
            assertTrue(read.isSet)
        }

    @Test
    fun withoutADefaultTheFirstCalendarTakesEventsAndIsNotSet() =
        runTest {
            val calendar = """{"id": "solo", "name": "Solo", "myRights": {"mayWriteAll": true}}"""

            val read = assertNotNull(repository(FakeCalendarServer(calendars = calendar)).read(ADA_LOGIN.id))

            assertEquals("solo", read.chosen?.id)
            assertFalse(read.isSet)
        }

    @Test
    fun aPickIsSentAsTheAccountsDefault() =
        runTest {
            val server = FakeCalendarServer()

            val now = assertNotNull(repository(server).set(ADA_LOGIN.id, "home"))

            val sent = server.calls.single { it.first == "Calendar/set" }.second
            assertEquals(JsonPrimitive("home"), sent["onSuccessSetIsDefault"])
            assertEquals("home", now.chosen?.id)
            assertEquals("home", server.defaultCalendar)
        }

    @Test
    fun aServerThatKeepsItsDefaultSaysSoThroughItsCalendars() =
        runTest {
            val server = FakeCalendarServer().apply { refused = setOf("Calendar/set") }

            val now = assertNotNull(repository(server).set(ADA_LOGIN.id, "home"))

            assertEquals("work", now.chosen?.id)
        }

    @Test
    fun aServerOutOfReachIsNotRead() =
        runTest {
            val server = FakeCalendarServer().apply { down = true }

            assertNull(repository(server).read(ADA_LOGIN.id))
            assertNull(repository(server).set(ADA_LOGIN.id, "home"))
        }
}
