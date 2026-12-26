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

    @Test fun artifactRedirectAcceptsHttpsCdnAndRelativeLocations() {
        assertEquals(
            "https://objects.example.invalid/download?id=1",
            UpdateManager.resolveHttpsRedirect(
                "https://api.github.com/repos/MobiLaunch/PocketWindows/actions/artifacts/1/zip",
                "https://objects.example.invalid/download?id=1"
            )
        )
        assertEquals(
            "https://api.github.com/repos/MobiLaunch/PocketWindows/actions/artifacts/1/file.zip",
            UpdateManager.resolveHttpsRedirect(
                "https://api.github.com/repos/MobiLaunch/PocketWindows/actions/artifacts/1/zip",
                "file.zip"
            )
        )
    }

    @Test fun artifactRedirectRejectsHttpDowngrade() {
        try {
            UpdateManager.resolveHttpsRedirect(
                "https://api.github.com/repos/MobiLaunch/PocketWindows/actions/artifacts/1/zip",
                "http://objects.example.invalid/download"
            )
            throw AssertionError("Expected an insecure redirect to be rejected")
        } catch (expected: java.io.IOException) {
            assertEquals("GitHub returned an unsafe artifact redirect URL.", expected.message)
        }
    }

    @Test fun artifactRedirectRejectsCredentialBearingUrl() {
        try {
            UpdateManager.resolveHttpsRedirect(
                "https://api.github.com/repos/MobiLaunch/PocketWindows/actions/artifacts/1/zip",
                "https://token@objects.example.invalid/download"
            )
            throw AssertionError("Expected a credential-bearing redirect to be rejected")
        } catch (expected: java.io.IOException) {
            assertEquals("GitHub returned an unsafe artifact redirect URL.", expected.message)
        }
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
