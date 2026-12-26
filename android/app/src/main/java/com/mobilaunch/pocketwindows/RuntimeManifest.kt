package com.mobilaunch.pocketwindows

import java.net.URI

/**
 * Reviewed supply-chain contract for one runtime component.
 *
 * A manifest is descriptive only: passing validation does not mean that a
 * component has been downloaded, installed, or proven executable.
 */
internal data class RuntimeComponentManifest(
    val id: String,
    val version: String,
    val sourceUrl: String,
    val sourceRevision: String,
    val licenseId: String,
    val licenseUrl: String,
    val artifact: VerifiedArtifactDownloader.Spec,
    val installPath: String,
    val dependencies: List<String> = emptyList()
) {
    fun validate() {
        require(id.matches(Regex("[a-z0-9][a-z0-9-]{0,63}"))) { "Invalid runtime component id: $id" }
        require(version.isNotBlank()) { "Component $id has no version." }
        requireHttps(sourceUrl, "source URL")
        require(sourceRevision.matches(Regex("[0-9a-fA-F]{40,64}"))) {
            "Component $id must pin an immutable 40- to 64-character source revision."
        }
        require(licenseId.isNotBlank()) { "Component $id has no license identifier." }
        requireHttps(licenseUrl, "license URL")
        artifact.validate()
        require(isSafeRelativePath(installPath)) { "Component $id has an unsafe install path." }
        require(dependencies.distinct().size == dependencies.size) {
            "Component $id declares a duplicate dependency."
        }
        require(id !in dependencies) { "Component $id cannot depend on itself." }
        dependencies.forEach {
            require(it.matches(Regex("[a-z0-9][a-z0-9-]{0,63}"))) {
                "Component $id has an invalid dependency id."
            }
        }
    }

    private fun requireHttps(value: String, label: String) {
        val uri = try { URI(value) } catch (_: Exception) {
            throw IllegalArgumentException("Component $id has an invalid $label.")
        }
        require(uri.scheme.equals("https", true) && !uri.host.isNullOrBlank()) {
            "Component $id $label must use HTTPS."
        }
    }

    private fun isSafeRelativePath(value: String): Boolean {
        if (value.isBlank() || value.startsWith("/") || value.startsWith("\\\\")) return false
        if (value.contains('\\\\')) return false
        val segments = value.split('/')
        return segments.all { it.isNotBlank() && it != "." && it != ".." } &&
            !Regex("^[A-Za-z]:").containsMatchIn(value)
    }
}

internal data class RuntimeManifest(
    val schemaVersion: Int,
    val manifestVersion: String,
    val components: List<RuntimeComponentManifest>
) {
    fun validate(): List<RuntimeComponentManifest> {
        require(schemaVersion == 1) { "Unsupported runtime manifest schema: $schemaVersion" }
        require(manifestVersion.isNotBlank()) { "Runtime manifest version is required." }
        require(components.isNotEmpty()) { "Runtime manifest contains no components." }

        components.forEach { it.validate() }
        val byId = components.associateBy { it.id }
        require(byId.size == components.size) { "Runtime manifest contains duplicate component ids." }

        components.forEach { component ->
            component.dependencies.forEach { dependency ->
                require(dependency in byId) {
                    "Component ${component.id} references missing dependency $dependency."
                }
            }
        }

        // Topological order ensures dependencies are installed before dependants.
        val visited = mutableSetOf<String>()
        val visiting = mutableSetOf<String>()
        val ordered = mutableListOf<RuntimeComponentManifest>()
        fun visit(id: String) {
            if (id in visited) return
            require(id !in visiting) { "Runtime manifest contains a dependency cycle at $id." }
            visiting += id
            val component = byId.getValue(id)
            component.dependencies.forEach(::visit)
            visiting -= id
            visited += id
            ordered += component
        }
        components.forEach { visit(it.id) }
        return ordered
    }
}
