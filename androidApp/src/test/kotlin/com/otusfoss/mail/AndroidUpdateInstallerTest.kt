package com.otusfoss.mail

import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class)
class AndroidUpdateInstallerTest {
    private val app = ApplicationProvider.getApplicationContext<OtusMailApplication>()

    @Test
    fun theDownloadNamesNoModelOrAndroidVersion() {
        val request = mutableListOf<String>()
        ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { server ->
            val answer =
                thread {
                    server.accept().use { client ->
                        val lines = client.getInputStream().bufferedReader()
                        request += generateSequence { lines.readLine()?.ifEmpty { null } }
                        client.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: 3\r\n\r\napk".toByteArray())
                    }
                }
            val download = "http://${server.inetAddress.hostAddress}:${server.localPort}/otus.apk"
            // No APK has this checksum, so nothing installs.
            runCatching { runBlocking { AndroidUpdateInstaller(app).install(download, sha256 = "0") {} } }
                .exceptionOrNull()
                .let { assertEquals(IOException::class.java, it?.javaClass) }
            answer.join()
        }
        assertEquals(listOf("User-Agent: Mozilla/5.0"), request.filter { it.startsWith("User-Agent:") })
    }
}
