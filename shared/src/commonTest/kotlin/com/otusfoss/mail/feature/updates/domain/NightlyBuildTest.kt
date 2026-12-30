package com.otusfoss.mail.feature.updates.domain

import com.otusfoss.core.settings.domain.ChangeGroup
import kotlin.test.Test
import kotlin.test.assertEquals

class NightlyBuildTest {
    @Test
    fun theCommitLinesOfEveryBuildGroupByArea() {
        val builds =
            listOf(
                NightlyBuild(142, "", listOf("- feat(sidebar): show the owl (#52)", "Changes since 141:")),
                NightlyBuild(141, "", listOf("  - perf(sidebar): draw less", "- ci(nightly): build main", "")),
            )
        assertEquals(listOf(ChangeGroup("Sidebar", listOf("Show the owl", "Draw less"))), builds.changes())
    }
}
