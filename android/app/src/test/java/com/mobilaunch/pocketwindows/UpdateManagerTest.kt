package com.mobilaunch.pocketwindows

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayInputStream
import java.net.HttpURLConnection
import java.net.URL

class UpdateManagerTest {
    @Test fun artifactDownloadUsesGitHubApiMediaTypeAndAuthorization() {
        val connection = RecordingConnection(URL("https://api.github.com/repos/MobiLaunch/PocketWindows/actions/artifacts/1/zip"))
        UpdateManager.configureArtifactDownloadRequest(connection, "test-token", includeAuthorization = true)

        assertEquals("application/vnd.github+json", connection.requestProperty("Accept"))
        assertEquals("Bearer test-token", connection.requestProperty("Authorization"))
        assertEquals("2022-11-28", connection.requestProperty("X-GitHub-Api-Version"))
        assertEquals("PocketWindows-Dev-Updater", connection.requestProperty("User-Agent"))
        assertEquals("GET", connection.requestMethod)
        assertEquals(false, connection.instanceFollowRedirects)
    }

    @Test fun artifactRedirectRequestDoesNotForwardAuthorization() {
        val connection = RecordingConnection(URL("https://example.invalid/temporary-artifact.zip"))
        UpdateManager.configureArtifactDownloadRequest(connection, "test-token", includeAuthorization = false)

        assertEquals("application/vnd.github+json", connection.requestProperty("Accept"))
        assertNull(connection.requestProperty("Authorization"))
    }

    private class RecordingConnection(url: URL) : HttpURLConnection(url) {
        private val headers = mutableMapOf<String, String>()
        override fun disconnect() = Unit
        override fun usingProxy() = false
        override fun connect() = Unit
        override fun setRequestProperty(key: String, value: String) { headers[key] = value }
        fun requestProperty(name: String): String? =
            headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value
    }
}
