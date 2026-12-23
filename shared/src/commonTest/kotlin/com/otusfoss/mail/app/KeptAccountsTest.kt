package com.otusfoss.mail.app

import com.otusfoss.mail.core.cache.CacheStorageException
import com.otusfoss.mail.core.mailbox.AccountFolders
import com.otusfoss.mail.feature.folders.domain.FolderStorageException
import com.otusfoss.mail.feature.folders.presentation.FakeFolders
import com.otusfoss.mail.feature.folders.presentation.folders
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class KeptAccountsTest {
    private class Kept(
        private val read: () -> List<AccountFolders>,
    ) : FakeFolders() {
        override suspend fun cachedAccounts() = read()
    }

    @Test
    fun storageThatFailsGivesNoFoldersInsteadOfThrowing() =
        runTest {
            val cause = IllegalStateException("locked")
            assertNull(Kept { throw FolderStorageException(cause) }.keptAccounts())
            assertNull(Kept { throw CacheStorageException(cause) }.keptAccounts())
            assertEquals(folders("work"), Kept { folders("work") }.keptAccounts())
        }
}
