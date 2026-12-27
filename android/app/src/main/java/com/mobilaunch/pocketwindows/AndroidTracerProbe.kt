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
 * Runs five deliberately small gates:
 * 1. Android-native tracer against /system/bin/true.
 * 2. A static ARM64 Linux guest that exercises absolute-path rewriting.
 * 3. A freestanding PT_INTERP interpreter-to-guest handoff.
 * 4. A real musl dynamic linker/libc guest.
 * 5. A real glibc dynamic linker/libc guest that also opens an absolute
 *    guest-rootfs path.
 *
 * These gates validate specific ARM64 Linux runtime behavior; they do not
 * prove Box64, Wine, or Windows EXE execution. This is not a chroot or VM.
 */
internal object AndroidTracerProbe {
    private const val TIMEOUT_SECONDS = 30L
    private const val MAX_OUTPUT_BYTES = 64 * 1024
    private const val ROOTFS_NAME = "linux-rootfs-smoke-v3"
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
        report.append("\nStage 2 proves static guest path translation only; it does not test dynamic linking or Windows execution.")

        val patchedGuest = File(nativeDir, "libpw_pt_interp_guest_patched.so")
        val originalDynamicGuest = File(rootfs, "usr/bin/pw-pt-interp-guest")
        val testInterpreter = File(rootfs, "lib/ld-pw-interp-test.so")
        report.append("\nStage 3 — dynamic PT_INTERP interpreter-to-guest handoff\n")
        report.append("Pre-patched guest packaged in nativeLibraryDir: ${patchedGuest.isFile && patchedGuest.canExecute()}\n")
        report.append("Original guest present in rootfs: ${originalDynamicGuest.isFile}\n")
        report.append("Freestanding ET_DYN interpreter present in rootfs: ${testInterpreter.isFile}\n")
        report.append("Kernel PT_INTERP path: /proc/self/cwd/libzproot_loader.so\n")
        if (!loader.canExecute() || !patchedGuest.isFile || !patchedGuest.canExecute() ||
            !originalDynamicGuest.isFile || !testInterpreter.isFile
        ) {
            report.append("Stage 3 result: NOT RUN — one or more packaged loader fixtures are missing or not executable.\n")
            return@withContext "Result: FAIL\n$report"
        }

        val interpRun = runProcess(
            context = context,
            logName = "zproot-pt-interp-smoke.log",
            timeoutSeconds = TIMEOUT_SECONDS,
            command = listOf(
                tracer.absolutePath,
                "--rootfs",
                rootfs.absolutePath,
                "--loader",
                loader.absolutePath,
                "--patched",
                "./${patchedGuest.name}",
                "/usr/bin/pw-pt-interp-guest"
            ),
            workingDirectory = nativeDir
        )
        val interpreterEntryPassed = interpRun.output.contains("PT_INTERP_INTERPRETER_ENTRY_PASS")
        val guestEntryPassed = interpRun.output.contains("DYNAMIC_GUEST_ENTRY_PASS")
        val interpChildExited = interpRun.output.contains("child exited with 0", ignoreCase = true)
        val interpPassed = !interpRun.timedOut && interpRun.exitCode == 0 &&
            interpreterEntryPassed && guestEntryPassed && interpChildExited
        report.append("Tracer exit code: ${interpRun.exitCode}\n")
        report.append("Interpreter entry marker observed: $interpreterEntryPassed\n")
        report.append("Dynamic guest entry marker observed: $guestEntryPassed\n")
        report.append("Tracer observed guest exit 0: $interpChildExited\n")
        report.append("Stage 3 result: ${if (interpPassed) "PASS" else "FAIL"}\n")
        if (interpRun.output.isNotBlank()) report.append("\nPT_INTERP output:\n${interpRun.output}")
        report.append("\nA Stage 3 PASS proves the kernel resolved the runtime PT_INTERP path, zproot mapped the freestanding ET_DYN interpreter from the app-private rootfs, and that interpreter transferred control to the dynamic guest's own entry point. The guest then exited cleanly. It does not prove libc initialization or shared-library relocation.")

        val muslGuest = File(nativeDir, "libpw_musl_dynamic_guest_patched.so")
        val originalMuslGuest = File(rootfs, "usr/bin/pw-musl-dynamic-guest")
        val muslLoader = File(rootfs, "lib/ld-musl-aarch64.so.1")
        val muslLibc = File(rootfs, "lib/libc.so")
        val muslPathConfig = File(rootfs, "etc/ld-musl-aarch64.path")
        report.append("\nStage 4 — real musl dynamic linker and libc\n")
        report.append("Pre-patched musl guest executable: ${muslGuest.isFile && muslGuest.canExecute()}\n")
        report.append("Original musl guest staged in rootfs: ${originalMuslGuest.isFile}\n")
        report.append("Musl dynamic linker staged in rootfs: ${muslLoader.isFile}\n")
        report.append("Musl shared libc staged in rootfs: ${muslLibc.isFile}\n")
        report.append("Musl library path configuration staged: ${muslPathConfig.isFile}\n")
        if (!muslGuest.isFile || !muslGuest.canExecute() || !originalMuslGuest.isFile ||
            !muslLoader.isFile || !muslLibc.isFile || !muslPathConfig.isFile
        ) {
            report.append("Stage 4 result: NOT RUN — one or more real musl runtime files are missing.\n")
            return@withContext "Result: FAIL\n$report"
        }

        val muslRun = runProcess(
            context = context,
            logName = "zproot-musl-dynamic-smoke.log",
            timeoutSeconds = TIMEOUT_SECONDS,
            command = listOf(
                tracer.absolutePath,
                "--rootfs",
                rootfs.absolutePath,
                "--loader",
                loader.absolutePath,
                "--patched",
                "./${muslGuest.name}",
                "/usr/bin/pw-musl-dynamic-guest"
            ),
            workingDirectory = nativeDir
        )
        val muslMarkerPassed = muslRun.output.contains("MUSL_DYNAMIC_LIBC_PASS")
        val muslChildExited = muslRun.output.contains("child exited with 0", ignoreCase = true)
        val muslPassed = !muslRun.timedOut && muslRun.exitCode == 0 &&
            muslMarkerPassed && muslChildExited
        report.append("Tracer exit code: ${muslRun.exitCode}\n")
        report.append("Musl libc marker observed: $muslMarkerPassed\n")
        report.append("Tracer observed musl guest exit 0: $muslChildExited\n")
        report.append("Stage 4 result: ${if (muslPassed) "PASS" else "FAIL"}\n")
        if (muslRun.output.isNotBlank()) report.append("\nMusl loader and guest output:\n${muslRun.output}")
        report.append("\nA Stage 4 PASS proves the real musl interpreter initialized, resolved its shared libc, and ran the C guest's malloc/string/stdio path. It does not prove glibc or Windows execution.")

        val glibcGuest = File(nativeDir, "libpw_glibc_dynamic_guest_patched.so")
        val originalGlibcGuest = File(rootfs, "usr/bin/pw-glibc-dynamic-guest")
        val glibcLoader = File(rootfs, "lib/ld-linux-aarch64.so.1")
        val glibcLibc = File(rootfs, "lib/libc.so.6")
        val glibcLibgcc = File(rootfs, "lib/libgcc_s.so.1")
        val glibcMarkerFile = File(rootfs, "etc/pocketwindows-glibc-marker")
        report.append("\nStage 5 — real glibc dynamic linker, libc, and rootfs path\n")
        report.append("Pre-patched glibc guest executable: ${glibcGuest.isFile && glibcGuest.canExecute()}\n")
        report.append("Original glibc guest staged in rootfs: ${originalGlibcGuest.isFile}\n")
        report.append("glibc dynamic linker staged in rootfs: ${glibcLoader.isFile}\n")
        report.append("glibc shared libc staged in rootfs: ${glibcLibc.isFile}\n")
        report.append("libgcc runtime staged in rootfs: ${glibcLibgcc.isFile}\n")
        report.append("Absolute-path marker staged in rootfs: ${glibcMarkerFile.isFile}\n")
        if (!glibcGuest.isFile || !glibcGuest.canExecute() || !originalGlibcGuest.isFile ||
            !glibcLoader.isFile || !glibcLibc.isFile || !glibcLibgcc.isFile || !glibcMarkerFile.isFile
        ) {
            report.append("Stage 5 result: NOT RUN — one or more glibc runtime files are missing.\n")
            return@withContext "Result: FAIL\n$report"
        }

        val glibcRun = runProcess(
            context = context,
            logName = "zproot-glibc-dynamic-smoke.log",
            timeoutSeconds = TIMEOUT_SECONDS,
            command = listOf(
                tracer.absolutePath,
                "--rootfs",
                rootfs.absolutePath,
                "--loader",
                loader.absolutePath,
                "--patched",
                "./${glibcGuest.name}",
                "/usr/bin/pw-glibc-dynamic-guest",
                "--check-rootfs-file"
            ),
            workingDirectory = nativeDir
        )
        val glibcMarkerPassed = glibcRun.output.contains("GLIBC_DYNAMIC_LIBC_PASS")
        val glibcPathPassed = glibcRun.output.contains("GLIBC_ROOTFS_PATH_PASS")
        val glibcChildExited = glibcRun.output.contains("child exited with 0", ignoreCase = true)
        val glibcPassed = !glibcRun.timedOut && glibcRun.exitCode == 0 &&
            glibcMarkerPassed && glibcPathPassed && glibcChildExited
        report.append("Tracer exit code: ${glibcRun.exitCode}\n")
        report.append("glibc libc marker observed: $glibcMarkerPassed\n")
        report.append("Absolute guest-rootfs file opened: $glibcPathPassed\n")
        report.append("Tracer observed glibc guest exit 0: $glibcChildExited\n")
        report.append("Stage 5 result: ${if (glibcPassed) "PASS" else "FAIL"}\n")
        if (glibcRun.output.isNotBlank()) report.append("\nglibc loader and guest output:\n${glibcRun.output}")
        report.append("\nA Stage 5 PASS proves glibc dynamic startup, shared libc loading, and absolute rootfs file translation for this guest. It is the host-runtime prerequisite for a Linux ARM64 Box64 build; it does not prove Box64, Wine, or Windows EXE execution.")

        val allPassed = guestPassed && interpPassed && muslPassed && glibcPassed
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
        if (!rootfs.exists() && !rootfs.mkdirs()) throw IOException("Could not create the rootfs fixture.")
        val etc = ensureRootfsDirectory(rootfs, "etc")
        val usrBin = ensureRootfsDirectory(rootfs, "usr/bin")
        val lib = ensureRootfsDirectory(rootfs, "lib")

        copyAssetAtomically(
            context,
            "rootfs-smoke/etc/pocketwindows-rootfs-marker",
            File(etc, "pocketwindows-rootfs-marker")
        )
        copyAssetAtomically(
            context,
            "pt-interp-smoke/usr/bin/pw-pt-interp-guest",
            File(usrBin, "pw-pt-interp-guest")
        )
        copyAssetAtomically(
            context,
            "pt-interp-smoke/lib/ld-pw-interp-test.so",
            File(lib, "ld-pw-interp-test.so")
        )
        copyAssetAtomically(
            context,
            "musl-smoke/usr/bin/pw-musl-dynamic-guest",
            File(usrBin, "pw-musl-dynamic-guest")
        )
        copyAssetAtomically(
            context,
            "musl-smoke/lib/ld-musl-aarch64.so.1",
            File(lib, "ld-musl-aarch64.so.1")
        )
        copyAssetAtomically(
            context,
            "musl-smoke/lib/libc.so",
            File(lib, "libc.so")
        )
        copyAssetAtomically(
            context,
            "musl-smoke/etc/ld-musl-aarch64.path",
            File(etc, "ld-musl-aarch64.path")
        )
        copyAssetAtomically(
            context,
            "glibc-smoke/usr/bin/pw-glibc-dynamic-guest",
            File(usrBin, "pw-glibc-dynamic-guest")
        )
        copyAssetAtomically(
            context,
            "glibc-smoke/lib/ld-linux-aarch64.so.1",
            File(lib, "ld-linux-aarch64.so.1")
        )
        copyAssetAtomically(
            context,
            "glibc-smoke/lib/libc.so.6",
            File(lib, "libc.so.6")
        )
        copyAssetAtomically(
            context,
            "glibc-smoke/lib/libgcc_s.so.1",
            File(lib, "libgcc_s.so.1")
        )
        copyAssetAtomically(
            context,
            "glibc-smoke/etc/pocketwindows-glibc-marker",
            File(etc, "pocketwindows-glibc-marker")
        )
        val marker = File(etc, "pocketwindows-rootfs-marker")
        if (!marker.isFile || marker.length() == 0L) {
            throw IOException("The rootfs marker is missing or empty.")
        }
        val requiredFixtures = listOf(
            File(usrBin, "pw-pt-interp-guest"),
            File(lib, "ld-pw-interp-test.so"),
            File(usrBin, "pw-musl-dynamic-guest"),
            File(lib, "ld-musl-aarch64.so.1"),
            File(lib, "libc.so"),
            File(etc, "ld-musl-aarch64.path"),
            File(usrBin, "pw-glibc-dynamic-guest"),
            File(lib, "ld-linux-aarch64.so.1"),
            File(lib, "libc.so.6"),
            File(lib, "libgcc_s.so.1"),
            File(etc, "pocketwindows-glibc-marker")
        )
        if (requiredFixtures.any { !it.isFile || it.length() == 0L }) {
            throw IOException("One or more PT_INTERP or musl rootfs fixtures are missing or empty.")
        }
    }

    private fun ensureRootfsDirectory(rootfs: File, relativePath: String): File {
        val root = rootfs.canonicalFile
        val directory = File(root, relativePath).canonicalFile
        if (!directory.path.startsWith(root.path + File.separator)) {
            throw IOException("Rootfs fixture path escaped its root.")
        }
        if (!directory.exists() && !directory.mkdirs()) {
            throw IOException("Could not create rootfs directory $relativePath.")
        }
        if (!directory.isDirectory) throw IOException("Rootfs path $relativePath is not a directory.")
        return directory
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
            putExtra(android.content.Intent.EXTRA_SUBJECT, "PocketWindows Linux, PT_INTERP, and musl runtime smoke tests")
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
