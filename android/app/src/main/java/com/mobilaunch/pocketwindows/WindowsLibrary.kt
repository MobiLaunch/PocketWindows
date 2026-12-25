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
import java.util.UUID

internal data class WindowsLibraryEntry(
    val id: String,
    val displayName: String,
    val storedName: String,
    val sizeBytes: Long,
    val importedAt: Long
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
                    importedAt = item.optLong("importedAt")
                )
                if (entry.id.isNotBlank() && entry.storedName.isNotBlank() &&
                    File(libraryDirectory(context), entry.storedName).isFile
                ) add(entry)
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
                ByteArray(8).also { input.read(it) }
            }
            val validHeader = when (extension) {
                "exe" -> header[0] == 'M'.code.toByte() && header[1] == 'Z'.code.toByte()
                "msi" -> header.contentEquals(byteArrayOf(
                    0xD0.toByte(), 0xCF.toByte(), 0x11, 0xE0.toByte(),
                    0xA1.toByte(), 0xB1.toByte(), 0x1A, 0xE1.toByte()
                ))
                else -> false
            }
            if (!validHeader) {
                throw IllegalArgumentException("The selected file does not have a valid Windows $extension file header.")
            }
            val entry = WindowsLibraryEntry(
                id = id,
                displayName = displayName,
                storedName = storedName,
                sizeBytes = copied,
                importedAt = System.currentTimeMillis()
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
        File(libraryDirectory(context), entry.storedName).delete()
        save(context, entries(context).filterNot { it.id == entry.id })
    }

    fun file(context: Context, entry: WindowsLibraryEntry): File =
        File(libraryDirectory(context), entry.storedName)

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
            })
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_ENTRIES, array.toString()).commit()
    }
}
