package com.mobilaunch.pocketwindows

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.UUID

class WindowsLibraryEntryValidatorTest {
    private fun exe(
        id: String = UUID.randomUUID().toString(),
        storedName: String = "$id.exe"
    ) = WindowsLibraryEntry(
        id = id,
        displayName = "sample.exe",
        storedName = storedName,
        sizeBytes = 4096,
        importedAt = 1,
        architecture = "x86-64",
        bitness = 64,
        subsystem = "Windows GUI",
        machine = 0x8664
    )

    @Test fun acceptsWellFormedExeMetadata() {
        assertTrue(WindowsLibraryEntryValidator.isValid(exe()))
    }

    @Test fun acceptsWellFormedMsiMetadata() {
        val id = UUID.randomUUID().toString()
        val entry = WindowsLibraryEntry(
            id = id,
            displayName = "installer.msi",
            storedName = "$id.msi",
            sizeBytes = 8192,
            importedAt = 1
        )
        assertTrue(WindowsLibraryEntryValidator.isValid(entry))
    }

    @Test fun rejectsTraversalAndUnexpectedStoredNames() {
        val id = UUID.randomUUID().toString()
        assertFalse(WindowsLibraryEntryValidator.isValid(exe(id, "../outside.exe")))
        assertFalse(WindowsLibraryEntryValidator.isValid(exe(id, "$id.msi")))
        assertFalse(WindowsLibraryEntryValidator.isValid(exe(id, "$id.exe/../../outside")))
    }

    @Test fun rejectsMalformedIdsAndMetadata() {
        assertFalse(WindowsLibraryEntryValidator.isValid(exe(id = "../../outside")))
        assertFalse(WindowsLibraryEntryValidator.isValid(exe().copy(sizeBytes = 0)))
        assertFalse(WindowsLibraryEntryValidator.isValid(exe().copy(bitness = 16)))
        assertFalse(WindowsLibraryEntryValidator.isValid(exe().copy(machine = -1)))
        assertFalse(WindowsLibraryEntryValidator.isValid(exe().copy(machine = 0x10000)))
        assertTrue(WindowsLibraryEntryValidator.isValid(exe().copy(machine = 0)))
        assertFalse(WindowsLibraryEntryValidator.isValid(exe().copy(importedAt = 0)))
    }

    @Test fun rejectsUnsupportedDisplayExtensions() {
        assertFalse(WindowsLibraryEntryValidator.isValid(exe().copy(displayName = "sample.txt")))
    }

    @Test fun resolvesOnlyDirectChildrenOfLibraryDirectory() {
        val directory = createTempDir(prefix = "pw-library-")
        try {
            val entry = exe()
            val resolved = WindowsLibraryEntryValidator.resolveFile(directory, entry)
            assertNotNull(resolved)
            assertEquals(directory.canonicalFile, resolved!!.parentFile)
            assertNull(WindowsLibraryEntryValidator.resolveFile(directory, entry.copy(storedName = "../outside.exe")))
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test fun rejectsSymlinkThatEscapesLibraryDirectory() {
        val directory = createTempDir(prefix = "pw-library-link-")
        val outside = File(directory.parentFile, "pw-outside-${UUID.randomUUID()}.exe")
        try {
            outside.writeBytes(byteArrayOf(1, 2, 3))
            val entry = exe()
            val link = File(directory, entry.storedName)
            java.nio.file.Files.createSymbolicLink(link.toPath(), outside.toPath())
            assertNull(WindowsLibraryEntryValidator.resolveFile(directory, entry))
        } finally {
            directory.deleteRecursively()
            outside.delete()
        }
    }
}
