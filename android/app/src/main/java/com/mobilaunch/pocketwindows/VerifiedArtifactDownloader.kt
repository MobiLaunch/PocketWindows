package com.mobilaunch.pocketwindows

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.security.MessageDigest
import java.util.Locale

/** Downloads a pinned runtime artifact; publishes it only after size and SHA-256 verification. */
internal object VerifiedArtifactDownloader {
    private const val MAX_ARTIFACT_BYTES = 8L * 1024L * 1024L * 1024L

    data class Spec(val url: String, val fileName: String, val sizeBytes: Long, val sha256: String) {
        fun validate() {
            val uri = try { URI(url) } catch (_: Exception) {
                throw IllegalArgumentException("Artifact URL is invalid.")
            }
            require(uri.scheme.equals("https", true) && !uri.host.isNullOrBlank()) {
                "Runtime artifacts must use HTTPS."
            }
            require(fileName.isNotBlank() && fileName != "." && fileName != ".." &&
                fileName.none { it == '/' || it == '\\' }) {
                "Artifact filename must be a simple filename."
            }
            require(sizeBytes in 1..MAX_ARTIFACT_BYTES) { "Artifact size is outside the supported 1-byte to 8-GiB range." }
            require(sha256.matches(Regex("[0-9a-fA-F]{64}"))) {
                "Artifact manifest must contain a 64-character SHA-256 digest."
            }
        }
    }

    fun download(
        spec: Spec,
        directory: File,
        connectTimeoutMs: Int = 20_000,
        readTimeoutMs: Int = 60_000,
        onProgress: (downloaded: Long, total: Long) -> Unit = { _, _ -> },
        connectionFactory: (URL) -> HttpURLConnection = { url -> url.openConnection() as HttpURLConnection }
    ): File {
        spec.validate()
        require(directory.exists() || directory.mkdirs()) { "Could not create runtime directory." }
        require(directory.isDirectory) { "Runtime destination is not a directory." }

        val destination = File(directory, spec.fileName)
        val partial = File(directory, "${spec.fileName}.part")
        require(destination.canonicalFile.parentFile == directory.canonicalFile) {
            "Artifact destination escaped the runtime directory."
        }
        val existing = if (partial.isFile) partial.length() else 0L
        if (existing > spec.sizeBytes && !partial.delete()) {
            throw IOException("Could not discard an oversized partial artifact.")
        }
        if (existing == spec.sizeBytes) {
            if (sha256(partial).equals(spec.sha256, true)) {
                publishVerified(partial, destination)
                return destination
            }
            if (!partial.delete()) throw IOException("Could not discard an invalid complete partial artifact.")
        }
        val offset = if (existing < spec.sizeBytes) existing else 0L

        val connection = connectionFactory(URL(spec.url)).apply {
            requestMethod = "GET"
            connectTimeout = connectTimeoutMs
            readTimeout = readTimeoutMs
            instanceFollowRedirects = true
            setRequestProperty("Accept-Encoding", "identity")
            setRequestProperty("User-Agent", "PocketWindows-Runtime-Installer")
            if (offset > 0L) setRequestProperty("Range", "bytes=$offset-")
        }

        try {
            val status = connection.responseCode
            require(connection.url.protocol.equals("https", true)) {
                "Artifact server redirected to a non-HTTPS URL."
            }
            val append = when (status) {
                HttpURLConnection.HTTP_OK -> false
                HttpURLConnection.HTTP_PARTIAL -> {
                    val header = connection.getHeaderField("Content-Range")
                        ?: throw IOException("Server omitted Content-Range for a resumed download.")
                    val match = Regex("bytes ([0-9]+)-([0-9]+)/([0-9]+|\\*)").matchEntire(header)
                        ?: throw IOException("Server returned an invalid Content-Range.")
                    val start = match.groupValues[1].toLong()
                    val end = match.groupValues[2].toLong()
                    val total = match.groupValues[3]
                    if (start != offset || end < start || (total != "*" && total.toLong() != spec.sizeBytes)) {
                        throw IOException("Server returned a mismatched byte range.")
                    }
                    true
                }
                else -> throw IOException("Artifact download failed with HTTP $status.")
            }

            if (!append && partial.exists() && !partial.delete()) {
                throw IOException("Could not reset an incomplete artifact download.")
            }
            val initialBytes = if (append) offset else 0L
            connection.inputStream.use { input ->
                FileOutputStream(partial, append).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var downloaded = initialBytes
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        if (count == 0) continue
                        downloaded += count
                        if (downloaded > spec.sizeBytes) throw IOException("Artifact exceeded its manifest size.")
                        output.write(buffer, 0, count)
                        onProgress(downloaded, spec.sizeBytes)
                    }
                    output.fd.sync()
                }
            }
            if (partial.length() != spec.sizeBytes) {
                throw IOException("Artifact is incomplete: received ${partial.length()} of ${spec.sizeBytes} bytes.")
            }
            if (!sha256(partial).equals(spec.sha256, true)) {
                partial.delete()
                throw IOException("Artifact SHA-256 verification failed; the incomplete file was discarded.")
            }
            publishVerified(partial, destination)
            return destination
        } finally {
            connection.disconnect()
        }
    }

    private fun publishVerified(partial: File, destination: File) {
        try {
            java.nio.file.Files.move(
                partial.toPath(), destination.toPath(),
                java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                java.nio.file.StandardCopyOption.ATOMIC_MOVE
            )
        } catch (_: Exception) {
            java.nio.file.Files.move(
                partial.toPath(), destination.toPath(),
                java.nio.file.StandardCopyOption.REPLACE_EXISTING
            )
        }
    }

    internal fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(Locale.ROOT, it) }
    }
}
