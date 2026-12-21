package com.otusfoss.mail

import android.content.Context
import com.otusfoss.mail.core.mailbox.FolderKey
import com.otusfoss.mail.core.mailbox.MailFolder
import com.otusfoss.mail.feature.folders.domain.FolderColors
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.LEGACY)
class FolderColorStoreTest {
    private val context = RuntimeEnvironment.getApplication()

    @Test
    fun colorsSurviveReopeningTheStore() {
        // Login ids hold a space and the session URL's colons.
        val ada = MailFolder("ada https://mail.example.org/jmap/session", "M1", "Clients")
        val bob = MailFolder("bob https://mail.example.com/jmap/session", "M1", "Clients")
        val saved = FolderColors().with(listOf(ada), "Red").with(listOf(bob), "Blue")
        testStores(context)
            .folders.colors
            .let(::checkNotNull)
            .write(saved.names)
        assertEquals(
            saved,
            testStores(context)
                .folders.colors
                .let(::checkNotNull)
                .read()
                .let(::FolderColors),
        )
    }

    @Test
    fun unreadableValuesReadAsTheDefault() {
        context
            .getSharedPreferences("otus_mail_folder_colors", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .putInt("M1:ada", 3)
            .putString("no separator", "Red")
            .putString("M2:ada", "")
            .putString("M3:ada", "Green")
            .apply()
        assertEquals(
            mapOf(FolderKey("ada", "M3") to "Green"),
            testStores(context)
                .folders.colors
                .let(::checkNotNull)
                .read(),
        )
    }
}
