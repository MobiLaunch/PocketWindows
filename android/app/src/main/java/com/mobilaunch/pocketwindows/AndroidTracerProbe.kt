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
 * Executes the pinned Android-native zproot candidate against /system/bin/true.
 * This verifies the host tracer launch and basic ptrace loop; it does not run Wine
 * or establish that a Linux rootfs can execute guest binaries.
 */
internal object AndroidTracerProbe {
    private const val TIMEOUT_SECONDS = 20L
    private const val MAX_OUTPUT_BYTES = 64 * 1024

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

        val logFile = File(context.cacheDir, "zproot-smoke-test.log")
        logFile.delete()
        val process = try {
            ProcessBuilder(tracer.absolutePath, "--verbose", "/system/bin/true")
                .redirectErrorStream(true)
                .redirectOutput(logFile)
                .start()
        } catch (error: IOException) {
            return@withContext "Result: FAIL\nStage: execute tracer from nativeLibraryDir\n${error.javaClass.simpleName}: ${error.message}"
        }

        val completed = try {
            process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        } catch (error: InterruptedException) {
            Thread.currentThread().interrupt()
            process.destroyForcibly()
            return@withContext "Result: FAIL\nStage: wait for tracer\nInterrupted."
        }

        if (!completed) {
            process.destroyForcibly()
            runCatching { process.waitFor(2, TimeUnit.SECONDS) }
            val output = readBounded(logFile)
            logFile.delete()
            return@withContext buildString {
                append("Result: TIMEOUT\n")
                append("The tracer did not finish within $TIMEOUT_SECONDS seconds.\n")
                if (output.isNotBlank()) append("\nTracer output:\n$output")
            }
        }

        val exitCode = process.exitValue()
        val output = readBounded(logFile)
        logFile.delete()
        val childCompleted = output.contains("child exited with 0", ignoreCase = true)
        val passed = exitCode == 0 && childCompleted && loader.isFile
        buildString {
            append(if (passed) "Result: PASS\n" else "Result: FAIL\n")
            append("Tracer executable: ${tracer.absolutePath}\n")
            append("PT_INTERP loader packaged: ${loader.isFile}\n")
            append("Tracer exit code: $exitCode\n")
            append("Child success message observed: $childCompleted\n")
            append("Test program: /system/bin/true\n")
            append("This does not test a Linux rootfs, Box64, Wine, or Windows EXE execution.\n")
            if (output.isNotBlank()) append("\nTracer output:\n$output")
        }
    }

    fun share(context: Context, report: String) {
        val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(android.content.Intent.EXTRA_SUBJECT, "PocketWindows Android tracer smoke test")
            putExtra(android.content.Intent.EXTRA_TEXT, report)
        }
        context.startActivity(android.content.Intent.createChooser(intent, "Share tracer results"))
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
