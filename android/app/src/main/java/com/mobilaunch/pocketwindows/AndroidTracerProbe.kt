package com.mobilaunch.pocketwindows

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Runs two deliberately small gates:
 * 1. Android-native tracer against /system/bin/true.
 * 2. A static ARM64 Linux guest executable that opens a marker through the
 *    configured rootfs, proving the tracer rewrites an absolute guest path.
 *
 * This is not a chroot, VM, general Linux compatibility test, Box64, or Wine.
 */
internal object AndroidTracerProbe {
    private const val TIMEOUT_SECONDS = 20L
    private const val MAX_OUTPUT_BYTES = 64 * 1024
    private const val ROOTFS_NAME = "linux-rootfs-smoke-v1"
    private const val GUEST_MARKER = "ROOTFS_PATH_TRANSLATION_PASS"

    suspend fun run(context: Context): String = withContext(Dispatchers.IO) {
        val nativeDir = File(context.applicationInfo.nativeLibraryDir)
        val tracer = File(nativeDir, "libzproot.so")
        val loader = File(nativeDir, "libzproot_loader.so")
        if (!tracer.isFile) {
            return@withContext "Result: NOT RUN\nThe Android-native tracer is not packaged in this build."
        }
        if (!tracer.canExecute()) {
            return@withContext "Result: BLOCKED\nThe tracer exists in nativeLibraryDir but is not executable."
        }

        val report = StringBuilder()
        report.append("Stage 1 — Android-native tracer\n")
        report.append("Tracer executable: ${tracer.absolutePath}\n")
        report.append("PT_INTERP loader packaged: ${loader.isFile}\n")
        val host = runProcess(
            context = context,
            logName = "zproot-android-smoke.log",
            timeoutSeconds = TIMEOUT_SECONDS,
            command = listOf(tracer.absolutePath, "/system/bin/true")
        )
        report.append("Tracer exit code: ${host.exitCode}\n")
        val hostChildPassed = host.output.contains("child exited with 0", ignoreCase = true)
        report.append("Child success message observed: $hostChildPassed\n")
        if (host.timedOut || host.exitCode != 0 || !hostChildPassed || !loader.isFile) {
            report.append("Stage 1 result: FAIL\n")
            report.append("This stage runs Android's /system/bin/true; it is not a Linux guest test.\n")
            if (host.output.isNotBlank()) report.append("\nTracer output:\n${host.output}")
            return@withContext "Result: FAIL\n$report"
        }
        report.append("Stage 1 result: PASS\n")

        val rootfs = File(context.filesDir, ROOTFS_NAME)
        // Keep the executable in nativeLibraryDir; app-private writable data is
        // not a safe or portable location for freshly written executable code.
        val guest = File(nativeDir, "libpw_rootfs_smoke.so")
        try {
            installRootfsFixture(context, rootfs)
        } catch (error: Exception) {
            report.append("Stage 2 result: FAIL\n")
            report.append("Could not stage the bundled rootfs fixture: ${error.javaClass.simpleName}: ${error.message}\n")
            return@withContext "Result: FAIL\n$report"
        }

        report.append("\nStage 2 — Linux guest rootfs path translation\n")
        report.append("Rootfs: ${rootfs.absolutePath}\n")
        report.append("Guest executable: ${guest.absolutePath}\n")
        report.append("Guest executable packaged in nativeLibraryDir: ${guest.isFile && guest.canExecute()}\n")
        report.append("Guest executable is static ARM64: verified by CI ELF checks\n")
        if (!guest.isFile || !guest.canExecute()) {
            report.append("Stage 2 result: NOT RUN — static guest fixture is not executable.\n")
            return@withContext "Result: FAIL\n$report"
        }

        val guestRun = runProcess(
            context = context,
            logName = "zproot-rootfs-smoke.log",
            timeoutSeconds = TIMEOUT_SECONDS,
            command = listOf(
                tracer.absolutePath,
                "--rootfs",
                rootfs.absolutePath,
                "./${guest.name}"
            ),
            workingDirectory = nativeDir
        )
        val markerPassed = guestRun.output.contains(GUEST_MARKER)
        val childExited = guestRun.output.contains("child exited with 0", ignoreCase = true)
        val guestPassed = !guestRun.timedOut && guestRun.exitCode == 0 && markerPassed && childExited
        report.append("Tracer exit code: ${guestRun.exitCode}\n")
        report.append("Guest marker observed: $markerPassed\n")
        report.append("Tracer observed guest exit 0: $childExited\n")
        report.append("Stage 2 result: ${if (guestPassed) "PASS" else "FAIL"}\n")
        if (guestRun.output.isNotBlank()) report.append("\nTracer and guest output:\n${guestRun.output}")
        report.append("\nA PASS proves this static ARM64 guest opened a file through zproot path rewriting. It does not test glibc, a dynamic PT_INTERP handoff, Box64, Wine, or Windows EXE execution.")
        val allPassed = guestPassed
        "Result: ${if (allPassed) "PASS" else "FAIL"}\n$report"
    }

    private data class ProcessResult(
        val exitCode: Int,
        val timedOut: Boolean,
        val output: String
    )

    private fun runProcess(
        context: Context,
        logName: String,
        timeoutSeconds: Long,
        command: List<String>,
        workingDirectory: File? = null
    ): ProcessResult {
        val logFile = File(context.cacheDir, logName)
        if (logFile.exists() && !logFile.delete()) {
            throw IOException("Could not clear previous test log.")
        }
        val process = try {
            ProcessBuilder(command)
                .apply { if (workingDirectory != null) directory(workingDirectory) }
                .redirectErrorStream(true)
                .redirectOutput(logFile)
                .start()
        } catch (error: IOException) {
            return ProcessResult(-1, false, "Could not start process: ${error.javaClass.simpleName}: ${error.message}")
        }

        val completed = try {
            process.waitFor(timeoutSeconds, TimeUnit.SECONDS)
        } catch (error: InterruptedException) {
            Thread.currentThread().interrupt()
            process.destroyForcibly()
            runCatching { process.waitFor(2, TimeUnit.SECONDS) }
            return ProcessResult(-1, true, "Interrupted while waiting for process.")
        }
        if (!completed) {
            process.destroyForcibly()
            runCatching { process.waitFor(2, TimeUnit.SECONDS) }
        }
        val exitCode = if (completed) process.exitValue() else -1
        val output = readBounded(logFile)
        logFile.delete()
        return ProcessResult(exitCode, !completed, output)
    }

    private fun installRootfsFixture(context: Context, rootfs: File) {
        val etc = File(rootfs, "etc")
        require(etc.canonicalFile.parentFile == rootfs.canonicalFile)
        if (!etc.exists() && !etc.mkdirs()) throw IOException("Could not create rootfs /etc.")

        copyAssetAtomically(
            context,
            "rootfs-smoke/etc/pocketwindows-rootfs-marker",
            File(etc, "pocketwindows-rootfs-marker")
        )
        val marker = File(etc, "pocketwindows-rootfs-marker")
        if (!marker.isFile || marker.length() == 0L) {
            throw IOException("The rootfs marker is missing or empty.")
        }
    }

    private fun copyAssetAtomically(context: Context, assetPath: String, destination: File) {
        val temporary = File(destination.parentFile, "${destination.name}.tmp")
        try {
            context.assets.open(assetPath).use { input ->
                temporary.outputStream().buffered().use { output -> input.copyTo(output) }
            }
            if (destination.exists() && !destination.delete()) {
                throw IOException("Could not replace staged asset ${destination.name}.")
            }
            if (!temporary.renameTo(destination)) {
                throw IOException("Could not publish staged asset ${destination.name}.")
            }
        } finally {
            temporary.delete()
        }
    }

    fun share(context: Context, report: String) {
        val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(android.content.Intent.EXTRA_SUBJECT, "PocketWindows Linux rootfs smoke test")
            putExtra(android.content.Intent.EXTRA_TEXT, report)
        }
        context.startActivity(android.content.Intent.createChooser(intent, "Share runtime test results"))
    }

    private fun readBounded(file: File): String {
        if (!file.isFile) return ""
        return try {
            FileInputStream(file).use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(4096)
                var remaining = MAX_OUTPUT_BYTES
                while (remaining > 0) {
                    val count = input.read(buffer, 0, minOf(buffer.size, remaining))
                    if (count < 0) break
                    output.write(buffer, 0, count)
                    remaining -= count
                }
                output.toString(Charsets.UTF_8.name())
            }
        } catch (error: IOException) {
            "Could not read tracer log: ${error.message}"
        }
    }
}
