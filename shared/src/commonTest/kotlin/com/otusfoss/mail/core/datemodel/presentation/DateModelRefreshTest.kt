package com.otusfoss.mail.core.datemodel.presentation

import com.otusfoss.mail.core.datemodel.domain.DateModelStore
import com.otusfoss.mail.core.datemodel.modelFile
import com.otusfoss.mail.core.datemodel.tinyModel
import com.otusfoss.mail.core.files.InMemoryDownloadFolder
import com.otusfoss.mail.core.remoteimages.data.TestNetwork
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class DateModelRefreshTest {
    @Test
    fun refreshWaitsForFreeNetworkAndReplacesCachedJudgeOnce() =
        runTest {
            val stored = InMemoryDownloadFolder()
            val network = TestNetwork(metered = true)
            modelFile(stored).download {}
            var checks = 0
            val file =
                object : DateModelStore by modelFile(stored) {
                    override val version get() = checks + 1

                    override suspend fun refresh() {
                        checks++
                    }

                    override suspend fun read() = modelFile(stored, tinyModel(version)).read()
                }
            val keeper = DateModelKeeper(file, network, backgroundScope)
            keeper.follow(wanted = true, asked = true)
            runCurrent()
            assertEquals(1, keeper.judge()?.version)
            network.metered = false
            network.dataSaver = true
            keeper.retry()
            runCurrent()
            assertEquals(0, checks)
            network.dataSaver = false
            repeat(2) {
                keeper.retry()
                runCurrent()
            }
            assertEquals(1, checks)
            assertEquals(2, keeper.version)
            assertEquals(2, keeper.judge()?.version)
        }
}
