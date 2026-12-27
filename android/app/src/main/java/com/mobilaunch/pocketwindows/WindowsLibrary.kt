package com.mobilaunch.pocketwindows

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.os.StatFs
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.FileInputStream
import java.io.IOException
import java.util.UUID

internal data class WindowsLibraryEntry(
    val id: String,
    val displayName: String,
    val storedName: String,
    val sizeBytes: Long,
    val importedAt: Long,
    val architecture: String = "",
    val bitness: Int = 0,
    val subsystem: String = "",
    val machine: Int = 0
) {
    val extension: String get() = displayName.substringAfterLast('.', "").lowercase()
}

internal object WindowsLibrary {
    private const val PREFS = "windows_library"
    private const val KEY_ENTRIES = "entries"
    private const val MIN_FREE_SPACE_RESERVE = 32L * 1024L * 1024L

    @Synchronized
    fun entries(context: Context): List<WindowsLibraryEntry> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_ENTRIES, "[]") ?: "[]"
        val array = runCatching { JSONArray(raw) }.getOrElse { JSONArray() }
        val loaded = buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val entry = WindowsLibraryEntry(
                    id = item.optString("id"),
                    displayName = item.optString("displayName"),
                    storedName = item.optString("storedName"),
                    sizeBytes = item.optLong("sizeBytes"),
                    importedAt = item.optLong("importedAt"),
                    architecture = item.optString("architecture"),
                    bitness = item.optInt("bitness"),
                    subsystem = item.optString("subsystem"),
                    machine = item.optInt("machine")
                )
                val storedFile = WindowsLibraryEntryValidator.resolveFile(libraryDirectory(context), entry)
                if (storedFile != null && storedFile.isFile) add(entry)
            }
        }
        if (loaded.size != array.length()) save(context, loaded)
        return loaded.sortedByDescending { it.importedAt }
    }

    @Synchronized
    fun importDocument(context: Context, uri: Uri): WindowsLibraryEntry {
        val resolver = context.contentResolver
        val displayName = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: throw IllegalArgumentException("The selected file has no readable name.")

        val extension = displayName.substringAfterLast('.', "").lowercase()
        if (extension !in setOf("exe", "msi")) {
            throw IllegalArgumentException("Choose a Windows .exe or .msi file.")
        }

        val directory = libraryDirectory(context)
        if (!directory.exists() && !directory.mkdirs()) {
            throw IllegalStateException("PocketWindows could not create its private library folder.")
        }
        val available = StatFs(directory.absolutePath).availableBytes
        if (available <= MIN_FREE_SPACE_RESERVE) {
            throw IllegalStateException("There is not enough free storage to import this file.")
        }

        val id = UUID.randomUUID().toString()
        val storedName = "$id.$extension"
        val destination = File(directory, storedName)
        var copied = 0L
        try {
            val input = resolver.openInputStream(uri)
                ?: throw IllegalStateException("Android could not open the selected file.")
            input.use { source ->
                FileOutputStream(destination).use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE * 4)
                    while (true) {
                        val count = source.read(buffer)
                        if (count < 0) break
                        copied += count
                        if (copied > available - MIN_FREE_SPACE_RESERVE) {
                            throw IllegalStateException("The file is larger than the available storage.")
                        }
                        output.write(buffer, 0, count)
                    }
                    output.fd.sync()
                }
            }
            if (copied == 0L) throw IllegalArgumentException("The selected file is empty.")
            val header = FileInputStream(destination).use { input ->
                ByteArray(8).also { bytes ->
                    var offset = 0
                    while (offset < bytes.size) {
                        val count = input.read(bytes, offset, bytes.size - offset)
                        if (count < 0) break
                        offset += count
                    }
                }
            }
            val peInfo = if (extension == "exe") {
                PeInspector.inspect(destination)
                    ?: throw IllegalArgumentException("The selected EXE has no valid Windows PE header.")
            } else null
            val validMsi = extension == "msi" && header.contentEquals(byteArrayOf(
                0xD0.toByte(), 0xCF.toByte(), 0x11, 0xE0.toByte(),
                0xA1.toByte(), 0xB1.toByte(), 0x1A, 0xE1.toByte()
            ))
            if (extension == "msi" && !validMsi) {
                throw IllegalArgumentException("The selected MSI does not have a valid Windows Installer compound-file header.")
            }
            val entry = WindowsLibraryEntry(
                id = id,
                displayName = displayName,
                storedName = storedName,
                sizeBytes = copied,
                importedAt = System.currentTimeMillis(),
                architecture = peInfo?.architecture ?: "",
                bitness = peInfo?.bitness ?: 0,
                subsystem = peInfo?.subsystem ?: "",
                machine = peInfo?.machine ?: 0
            )
            save(context, entries(context) + entry)
            return entry
        } catch (error: Exception) {
            destination.delete()
            throw error
        }
    }

    @Synchronized
    fun remove(context: Context, entry: WindowsLibraryEntry) {
        val storedFile = WindowsLibraryEntryValidator.resolveFile(libraryDirectory(context), entry)
            ?: throw IllegalArgumentException("The library entry has an invalid storage reference.")
        if (storedFile.exists() && !storedFile.delete()) {
            throw IOException("PocketWindows could not delete the imported file.")
        }
        save(context, entries(context).filterNot { it.id == entry.id })
    }

    fun file(context: Context, entry: WindowsLibraryEntry): File =
        WindowsLibraryEntryValidator.resolveFile(libraryDirectory(context), entry)
            ?: throw IllegalArgumentException("The library entry has an invalid storage reference.")

    private fun libraryDirectory(context: Context): File =
        File(context.filesDir, "windows-library")

    @Synchronized
    private fun save(context: Context, entries: List<WindowsLibraryEntry>) {
        val array = JSONArray()
        entries.forEach { entry ->
            array.put(JSONObject().apply {
                put("id", entry.id)
                put("displayName", entry.displayName)
                put("storedName", entry.storedName)
                put("sizeBytes", entry.sizeBytes)
                put("importedAt", entry.importedAt)
                put("architecture", entry.architecture)
                put("bitness", entry.bitness)
                put("subsystem", entry.subsystem)
                put("machine", entry.machine)
            })
        }
        val committed = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_ENTRIES, array.toString()).commit()
        if (!committed) throw IOException("PocketWindows could not save the Windows library index.")
    }
}
