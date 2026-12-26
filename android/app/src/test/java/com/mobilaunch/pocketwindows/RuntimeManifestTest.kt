package com.mobilaunch.pocketwindows

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class RuntimeManifestTest {
    private val revision = "1".repeat(40)
    private val digest = "a".repeat(64)

    private fun component(
        id: String,
        dependencies: List<String> = emptyList(),
        path: String = "runtime/$id"
    ) = RuntimeComponentManifest(
        id = id,
        version = "1.0.0",
        sourceUrl = "https://github.com/example/$id",
        sourceRevision = revision,
        licenseId = "MIT",
        licenseUrl = "https://opensource.org/license/mit",
        artifact = VerifiedArtifactDownloader.Spec(
            "https://downloads.example.invalid/$id.tar.zst",
            "$id.tar.zst",
            1024,
            digest
        ),
        installPath = path,
        dependencies = dependencies
    )

    @Test fun ordersDependenciesBeforeDependants() {
        val manifest = RuntimeManifest(
            1, "dev-1",
            listOf(component("wine", listOf("box64")), component("box64"), component("rootfs"))
        )
        assertEquals(listOf("box64", "wine", "rootfs"), manifest.validate().map { it.id })
    }

    @Test fun rejectsMissingDependency() {
        val manifest = RuntimeManifest(1, "dev-1", listOf(component("wine", listOf("box64"))))
        assertThrows(IllegalArgumentException::class.java) { manifest.validate() }
    }

    @Test fun rejectsDependencyCycle() {
        val manifest = RuntimeManifest(
            1, "dev-1",
            listOf(component("wine", listOf("box64")), component("box64", listOf("wine")))
        )
        assertThrows(IllegalArgumentException::class.java) { manifest.validate() }
    }

    @Test fun rejectsMutableSourceReference() {
        val invalid = component("box64").copy(sourceRevision = "main")
        assertThrows(IllegalArgumentException::class.java) { invalid.validate() }
    }

    @Test fun rejectsUnsafeInstallPaths() {
        listOf("../escape", "/absolute/path", "C:/windows", "runtime/../escape").forEach { path ->
            assertThrows(IllegalArgumentException::class.java) { component("wine", path = path).validate() }
        }
    }

    @Test fun rejectsDuplicateComponentIds() {
        val manifest = RuntimeManifest(1, "dev-1", listOf(component("box64"), component("box64")))
        assertThrows(IllegalArgumentException::class.java) { manifest.validate() }
    }
}
