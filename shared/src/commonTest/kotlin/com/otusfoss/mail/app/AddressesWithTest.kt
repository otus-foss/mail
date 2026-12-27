package com.otusfoss.mail.app

import com.otusfoss.core.accounts.domain.AccountRepository
import com.otusfoss.core.accounts.domain.ConnectedAccount
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** The user's own addresses, which keep a reply check from counting the user's mail as a reply. */
class AddressesWithTest {
    private val personal = ConnectedAccount("personal", "Personal", "ada@example.org", "example.org")
    private val work = ConnectedAccount("work", "Work", "ada@work.example", "work.example")

    @Test
    fun anyLoginWithoutItsAddressesLeavesThemUnknown() =
        runTest {
            assertNotNull(accounts(work).addressesWith("personal"))
            assertNull(accounts(work.copy(addressesMissing = true)).addressesWith("personal"))
        }

    private fun accounts(other: ConnectedAccount) =
        object : AccountRepository by MailServices().accounts {
            override suspend fun accounts() = listOf(personal, other)
        }
}
