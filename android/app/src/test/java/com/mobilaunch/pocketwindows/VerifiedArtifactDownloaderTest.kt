package com.mobilaunch.pocketwindows

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

class VerifiedArtifactDownloaderTest {
    private val digest = "a".repeat(64)

    @Test fun acceptsPinnedHttpsArtifact() {
        VerifiedArtifactDownloader.Spec(
            "https://example.invalid/runtime.tar.zst", "runtime.tar.zst", 1024, digest
        ).validate()
    }

    @Test fun rejectsPlainHttp() {
        val spec = VerifiedArtifactDownloader.Spec(
            "http://example.invalid/runtime.tar.zst", "runtime.tar.zst", 1024, digest
        )
        assertThrows(IllegalArgumentException::class.java) { spec.validate() }
    }

    @Test fun rejectsPathTraversalFilename() {
        val spec = VerifiedArtifactDownloader.Spec(
            "https://example.invalid/runtime.tar.zst", "../runtime.tar.zst", 1024, digest
        )
        assertThrows(IllegalArgumentException::class.java) { spec.validate() }
    }

    @Test fun rejectsInvalidDigestAndSize() {
        val invalidDigest = VerifiedArtifactDownloader.Spec(
            "https://example.invalid/runtime.tar.zst", "runtime.tar.zst", 1024, "not-a-digest"
        )
        assertThrows(IllegalArgumentException::class.java) { invalidDigest.validate() }
        assertThrows(IllegalArgumentException::class.java) {
            invalidDigest.copy(sha256 = digest, sizeBytes = 0).validate()
        }
    }

    @Test fun downloadsAndPublishesOnlyVerifiedBytes() {
        val bytes = "PocketWindows runtime fixture".toByteArray()
        val directory = createTempDir(prefix = "pw-download-")
        try {
            val spec = spec(bytes)
            val file = VerifiedArtifactDownloader.download(
                spec, directory,
                connectionFactory = { url -> FakeConnection(url, HttpURLConnection.HTTP_OK, bytes, emptyMap()) }
            )
            assertArrayEquals(bytes, file.readBytes())
            assertFalse(File(directory, "${spec.fileName}.part").exists())
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test fun resumesFromExistingPartialFileAndValidatesRange() {
        val bytes = "PocketWindows resumable artifact".toByteArray()
        val directory = createTempDir(prefix = "pw-resume-")
        try {
            val spec = spec(bytes)
            val partial = File(directory, "${spec.fileName}.part")
            val offset = 9
            partial.writeBytes(bytes.copyOfRange(0, offset))
            var fakeConnection: FakeConnection? = null
            val result = VerifiedArtifactDownloader.download(
                spec, directory,
                connectionFactory = { url ->
                    FakeConnection(
                        url,
                        HttpURLConnection.HTTP_PARTIAL,
                        bytes.copyOfRange(offset, bytes.size),
                        mapOf("Content-Range" to "bytes $offset-${bytes.size - 1}/${bytes.size}")
                    ).also { fakeConnection = it }
                }
            )
            assertEquals("bytes=$offset-", fakeConnection?.requestProperty("Range"))
            assertArrayEquals(bytes, result.readBytes())
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test fun verifiesAndPublishesCompletePartialWithoutNetworkRequest() {
        val bytes = "PocketWindows already-complete artifact".toByteArray()
        val directory = createTempDir(prefix = "pw-complete-partial-")
        try {
            val spec = spec(bytes)
            File(directory, "${spec.fileName}.part").writeBytes(bytes)
            var networkRequested = false
            val result = VerifiedArtifactDownloader.download(
                spec, directory,
                connectionFactory = { url ->
                    networkRequested = true
                    throw AssertionError("A complete partial file should not require a network request: $url")
                }
            )
            assertFalse(networkRequested)
            assertArrayEquals(bytes, result.readBytes())
            assertFalse(File(directory, "${spec.fileName}.part").exists())
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test fun digestMismatchNeverPublishesFinalArtifact() {
        val bytes = "tampered payload".toByteArray()
        val directory = createTempDir(prefix = "pw-integrity-")
        try {
            val spec = spec(bytes).copy(sha256 = "0".repeat(64))
            assertThrows(java.io.IOException::class.java) {
                VerifiedArtifactDownloader.download(
                    spec, directory,
                    connectionFactory = { url ->
                        FakeConnection(url, HttpURLConnection.HTTP_OK, bytes, emptyMap())
                    }
                )
            }
            assertFalse(File(directory, spec.fileName).exists())
            assertFalse(File(directory, "${spec.fileName}.part").exists())
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test fun rejectsIncorrectResumeRangeWithoutAppending() {
        val bytes = "partial response validation".toByteArray()
        val directory = createTempDir(prefix = "pw-range-")
        try {
            val spec = spec(bytes)
            val partial = File(directory, "${spec.fileName}.part")
            partial.writeBytes(bytes.copyOfRange(0, 4))
            assertThrows(java.io.IOException::class.java) {
                VerifiedArtifactDownloader.download(
                    spec, directory,
                    connectionFactory = { url ->
                        FakeConnection(
                            url, HttpURLConnection.HTTP_PARTIAL, bytes.copyOfRange(4, bytes.size),
                            mapOf("Content-Range" to "bytes 3-${bytes.size - 1}/${bytes.size}")
                        )
                    }
                )
            }
            assertEquals(4L, partial.length())
            assertFalse(File(directory, spec.fileName).exists())
        } finally {
            directory.deleteRecursively()
        }
    }

    private fun spec(bytes: ByteArray) = VerifiedArtifactDownloader.Spec(
        "https://example.invalid/runtime.tar.zst",
        "runtime.tar.zst",
        bytes.size.toLong(),
        sha256(bytes)
    )

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private class FakeConnection(
        url: URL,
        private val status: Int,
        private val payload: ByteArray,
        private val headers: Map<String, String>
    ) : HttpURLConnection(url) {
        private val requested = mutableMapOf<String, String>()
        override fun disconnect() = Unit
        override fun usingProxy() = false
        override fun connect() = Unit
        override fun getResponseCode(): Int = status
        override fun getHeaderField(name: String): String? =
            headers.entries.firstOrNull { it.key.equals(name, true) }?.value
        override fun getInputStream() = ByteArrayInputStream(payload)
        override fun setRequestProperty(key: String, value: String) { requested[key] = value }
        fun requestProperty(name: String): String? = requested[name]
    }
}
