package com.mobilaunch.pocketwindows

import java.io.File
import java.util.UUID

/**
 * Validates persisted library metadata before it is ever used to resolve a file.
 * The stored filename is derived from the UUID and extension, never trusted as
 * an arbitrary path read from SharedPreferences.
 */
internal object WindowsLibraryEntryValidator {
    fun isValid(entry: WindowsLibraryEntry): Boolean {
        val canonicalId = runCatching { UUID.fromString(entry.id).toString() }.getOrNull()
            ?: return false
        if (canonicalId != entry.id) return false

        val extension = entry.displayName.substringAfterLast('.', "").lowercase()
        if (extension !in setOf("exe", "msi")) return false
        if (entry.storedName != "${entry.id}.$extension") return false
        if (entry.displayName.isBlank() || entry.sizeBytes <= 0L || entry.importedAt <= 0L) return false

        return when (extension) {
            "exe" -> entry.bitness in setOf(32, 64) &&
                entry.architecture.isNotBlank() &&
                entry.machine in 1..0xFFFF
            "msi" -> entry.bitness == 0 &&
                entry.architecture.isEmpty() &&
                entry.subsystem.isEmpty() &&
                entry.machine == 0
            else -> false
        }
    }

    /**
     * Returns null for malformed metadata or any path that resolves outside
     * the library directory (including a symlink target outside that directory).
     */
    fun resolveFile(directory: File, entry: WindowsLibraryEntry): File? {
        if (!isValid(entry)) return null
        return runCatching {
            val root = directory.canonicalFile
            val candidate = File(root, entry.storedName).canonicalFile
            candidate.takeIf { it.parentFile == root && it.name == entry.storedName }
        }.getOrNull()
    }
}
