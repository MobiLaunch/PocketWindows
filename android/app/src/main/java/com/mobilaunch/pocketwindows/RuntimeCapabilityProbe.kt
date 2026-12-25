package com.mobilaunch.pocketwindows

import android.content.Context
import android.os.Build
import android.os.Process
import java.io.File

/** Reports platform signals only; these checks do not prove that a VM can be launched. */
internal object RuntimeCapabilityProbe {
    fun collect(context: Context): String {
        val avf = context.packageManager.hasSystemFeature("android.software.virtualization_framework")
        val kvm = File("/dev/kvm")
        val cpuInfo = runCatching { File("/proc/cpuinfo").readText() }.getOrDefault("")
        val featureLine = cpuInfo.lineSequence()
            .firstOrNull { it.startsWith("Features") || it.startsWith("flags") }
            .orEmpty()
        val features = featureLine.substringAfter(':', "")
            .trim()
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()
        val architecture = System.getProperty("os.arch") ?: "unknown"
        val socModel = if (Build.VERSION.SDK_INT >= 31) Build.SOC_MODEL else "not exposed"
        return buildString {
            appendLine("Runtime capability discovery")
            appendLine("Process is 64-bit: \${Process.is64Bit()}")
            appendLine("Runtime architecture: $architecture")
            appendLine("Supported ABIs: \${Build.SUPPORTED_ABIS.joinToString()}")
            appendLine("SoC model: $socModel")
            appendLine("Android virtualization framework advertised: $avf")
            appendLine("KVM device node exists: \${kvm.exists()}")
            appendLine("KVM device node readable by app: \${kvm.canRead()}")
            appendLine("KVM device node writable by app: \${kvm.canWrite()}")
            appendLine("CPU feature tokens readable: \${features.size}")
            if (features.isNotEmpty()) appendLine("CPU features: \${features.joinToString()}")
            appendLine("VM launchability: NOT ESTABLISHED by these checks")
            appendLine("AVF feature advertisement does not grant this app permission to create virtual machines.")
        }
    }
}