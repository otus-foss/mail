package com.otusfoss.mail

import androidx.activity.ComponentActivity
import androidx.test.core.app.ApplicationProvider
import com.otusfoss.mail.core.files.PickedFile
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner

/** The pickers live as long as the process, so they let go of an activity that ends. */
@RunWith(RobolectricTestRunner::class)
class PickerLifetimeTest {
    private val app = ApplicationProvider.getApplicationContext<OtusMailApplication>()

    @Test
    fun noPickerKeepsADestroyedActivity() {
        val files = AndroidAttachmentFiles(app)
        val export = AndroidFileExport(app)
        val photos = AndroidPhotoPicker(app)
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).create()
        files.attach(activity.get())
        export.attach(activity.get())
        photos.attach(activity.get())

        activity.destroy()

        // A picker that still held its launcher would wait here for a dialog that cannot answer.
        runBlocking {
            withTimeout(5_000) {
                assertEquals(emptyList<PickedFile>(), files.pick())
                assertEquals(false, export.export("settings.json", ByteArray(0)))
                assertNull(photos.pick())
            }
        }
    }
}
