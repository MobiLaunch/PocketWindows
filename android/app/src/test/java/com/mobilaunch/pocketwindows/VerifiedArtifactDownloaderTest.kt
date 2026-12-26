package com.mobilaunch.pocketwindows

import org.junit.Assert.assertThrows
import org.junit.Test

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
}
