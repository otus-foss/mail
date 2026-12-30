package com.otusfoss.mail.app

import com.otusfoss.core.jmap.login.InMemoryLoginStore
import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.mail.core.storage.DeviceStore
import com.otusfoss.mail.feature.inbox.domain.InboxFilters
import com.otusfoss.mail.feature.inbox.domain.SavedView
import com.otusfoss.mail.feature.inbox.domain.SavedViewStore
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class SavedViewRemovalTest {
    @Test
    fun removingAnAccountKeepsTheViewsThatNameIt() =
        runTest {
            val logins = InMemoryLoginStore()
            logins.save(JmapLogin("ada", "https://mail.example.org/jmap/session", "ada@example.org", "Ada"), "secret")
            val view = SavedView("v", "Ada's bills", InboxFilters(account = "ada"), query = "bill")
            val store = DeviceStore(InMemoryStringMapStore(), SavedViewStore)
            store.write(mapOf(view.id to view))

            MailServices(logins, stores = MailDeviceStores(views = store)).accounts.remove("ada")

            assertEquals(mapOf(view.id to view), store.read())
        }
}
