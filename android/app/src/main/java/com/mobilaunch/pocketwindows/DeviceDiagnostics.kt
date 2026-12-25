package com.mobilaunch.pocketwindows

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.StatFs
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

internal object DeviceDiagnostics {
    fun collect(context: Context): String {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memory = ActivityManager.MemoryInfo().also { activityManager.getMemoryInfo(it) }
        val display = context.resources.displayMetrics
        val storage = StatFs(context.filesDir.absolutePath)
        val features = JSONArray().apply {
            context.packageManager.systemAvailableFeatures
                .mapNotNull { it.name }
                .sorted()
                .forEach { put(it) }
        }
        val thermal = if (Build.VERSION.SDK_INT >= 29) {
            val power = context.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
            power.currentThermalStatus
        } else -1
        val vulkan = try {
            VulkanProbe.query()
        } catch (error: Throwable) {
            "Vulkan probe failed: ${error.javaClass.simpleName}: ${error.message}"
        }
        return JSONObject().apply {
            put("app", JSONObject().put("package", context.packageName)
                .put("versionName", context.packageManager.getPackageInfo(context.packageName, 0).versionName))
            put("device", JSONObject()
                .put("manufacturer", Build.MANUFACTURER)
                .put("model", Build.MODEL)
                .put("device", Build.DEVICE)
                .put("product", Build.PRODUCT)
                .put("hardware", Build.HARDWARE)
                .put("board", Build.BOARD)
                .put("androidRelease", Build.VERSION.RELEASE)
                .put("apiLevel", Build.VERSION.SDK_INT)
                .put("securityPatch", Build.VERSION.SECURITY_PATCH)
                .put("supportedAbis", JSONArray(Build.SUPPORTED_ABIS.toList()))
                .put("cpuCoreCount", Runtime.getRuntime().availableProcessors())
                .put("openGlesVersion", activityManager.deviceConfigurationInfo.glEsVersion)
                .put("displayWidthPx", display.widthPixels)
                .put("displayHeightPx", display.heightPixels)
                .put("densityDpi", display.densityDpi)
                .put("thermalStatus", thermal))
            put("memory", JSONObject()
                .put("totalBytes", memory.totalMem)
                .put("availableBytes", memory.availMem)
                .put("lowMemory", memory.lowMemory))
            put("storage", JSONObject()
                .put("availableBytes", storage.availableBytes)
                .put("totalBytes", storage.totalBytes))
            put("systemFeatures", features)
            put("vulkanReport", vulkan)
            put("privacyNote", "No serial number, account identifier, location, or installed-app list is included.")
        }.toString(2)
    }

    fun share(context: Context, report: String) {
        val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(android.content.Intent.EXTRA_SUBJECT, "PocketWindows device diagnostics")
            putExtra(android.content.Intent.EXTRA_TEXT, report)
        }
        context.startActivity(android.content.Intent.createChooser(intent, "Share diagnostics"))
    }
}
