package com.otusfoss.mail

import android.content.res.XmlResourceParser
import androidx.test.core.app.ApplicationProvider
import com.otusfoss.mail.core.remoteimages.data.REMOTE_IMAGES_FOLDER
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.xmlpull.v1.XmlPullParser

/** Backups and device transfers leave out every domain, and the relay route's cached images by name. */
@RunWith(RobolectricTestRunner::class)
class BackupRulesTest {
    private val resources = ApplicationProvider.getApplicationContext<OtusMailApplication>().resources

    @Test
    fun fullBackupsLeaveOutTheImageCache() {
        val excluded = exclusions(resources.getXml(R.xml.backup_rules))
        assertEquals(setOf("full-backup-content"), excluded.keys)
        assertRemoteImagesLeftOut(excluded.getValue("full-backup-content"))
    }

    @Test
    fun cloudBackupsAndDeviceTransfersLeaveOutTheImageCache() {
        val excluded = exclusions(resources.getXml(R.xml.data_extraction_rules))
        assertEquals(setOf("cloud-backup", "device-transfer"), excluded.keys)
        excluded.values.forEach(::assertRemoteImagesLeftOut)
    }

    private fun assertRemoteImagesLeftOut(rules: List<Pair<String, String>>) {
        assertTrue(rules.toString(), "file" to "$REMOTE_IMAGES_FOLDER/" in rules)
        assertTrue(rules.toString(), "file" to "." in rules)
        assertTrue(rules.toString(), "root" to "." in rules)
    }

    /**
     * Each section's `exclude` rules as domain and path pairs. An `include` fails the test, since
     * it would let the app's files into a backup.
     */
    private fun exclusions(parser: XmlResourceParser): Map<String, List<Pair<String, String>>> =
        parser.use {
            buildMap<String, MutableList<Pair<String, String>>> {
                var section = ""
                while (parser.next() != XmlPullParser.END_DOCUMENT) {
                    if (parser.eventType != XmlPullParser.START_TAG) continue
                    assertFalse("include in $section", parser.name == "include")
                    if (parser.name in SECTIONS) section = parser.name
                    if (parser.name == "exclude") getOrPut(section) { mutableListOf() } += parser.domainAndPath()
                }
            }
        }

    private fun XmlResourceParser.domainAndPath(): Pair<String, String> =
        getAttributeValue(null, "domain") to getAttributeValue(null, "path")

    private companion object {
        val SECTIONS = setOf("full-backup-content", "cloud-backup", "device-transfer")
    }
}
