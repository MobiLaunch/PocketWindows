package com.mobilaunch.pocketwindows

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Base64
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class UpdateManifest(
    val versionCode: Long,
    val versionName: String,
    val commit: String,
    val apkAssetId: Long,
    val sha256: String
)

internal data class UpdateCheck(
    val currentVersionCode: Long,
    val latest: UpdateManifest
) {
    val updateAvailable: Boolean get() = latest.versionCode > currentVersionCode
}

internal object UpdateManager {
    private const val OWNER = "MobiLaunch"
    private const val REPO = "PocketWindows"
    private const val CHANNEL_PREFIX = "pocketwindows-dev-"
    private const val KEY_ALIAS = "pocketwindows.update.token"
    private const val PREFS = "pocketwindows_secure"
    private const val TOKEN_KEY = "github_pat"

    fun hasToken(context: Context): Boolean = loadToken(context) != null

    fun saveToken(context: Context, token: String) {
        require(token.startsWith("github_pat_") || token.startsWith("ghp_")) {
            "Enter a GitHub fine-grained or classic personal access token."
        }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.iv + cipher.doFinal(token.toByteArray(Charsets.UTF_8))
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(TOKEN_KEY, Base64.encodeToString(encrypted, Base64.NO_WRAP))
            .apply()
    }

    fun clearToken(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(TOKEN_KEY).apply()
    }

    private fun loadToken(context: Context): String? {
        val encoded = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(TOKEN_KEY, null) ?: return null
        return try {
            val bytes = Base64.decode(encoded, Base64.NO_WRAP)
            val iv = bytes.copyOfRange(0, 12)
            val payload = bytes.copyOfRange(12, bytes.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(payload), Charsets.UTF_8)
        } catch (_: Exception) {
            clearToken(context)
            null
        }
    }

    private fun getOrCreateKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (store.containsAlias(KEY_ALIAS)) return store.getKey(KEY_ALIAS, null) as SecretKey
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    suspend fun checkForUpdate(context: Context): UpdateCheck = withContext(Dispatchers.IO) {
        val token = loadToken(context) ?: throw IOException("Add a GitHub read-only token first.")
        val releases = org.json.JSONArray(
            String(
                openGitHub(
                    "https://api.github.com/repos/$OWNER/$REPO/releases?per_page=100",
                    token,
                    "application/vnd.github+json"
                ),
                Charsets.UTF_8
            )
        )
        val release = (0 until releases.length())
            .map { releases.getJSONObject(it) }
            .filter {
                it.optBoolean("prerelease") &&
                    it.optString("tag_name").startsWith(CHANNEL_PREFIX)
            }
            .maxByOrNull {
                it.optString("tag_name").removePrefix(CHANNEL_PREFIX).toLongOrNull() ?: 0L
            } ?: throw IOException("No PocketWindows development release has been published yet.")
        val assets = release.getJSONArray("assets")
        var manifestAssetId: Long? = null
        for (index in 0 until assets.length()) {
            val asset = assets.getJSONObject(index)
            if (asset.optString("name") == "pocketwindows-update.json") {
                manifestAssetId = asset.getLong("id")
                break
            }
        }
        val assetId = manifestAssetId ?: throw IOException("The development release has no update manifest yet.")
        val manifestJson = JSONObject(String(downloadAssetBytes(assetId, token), Charsets.UTF_8))
        val apkAssetId = findAssetId(assets, manifestJson.getString("apkAsset"))
        val manifest = UpdateManifest(
            versionCode = manifestJson.getLong("versionCode"),
            versionName = manifestJson.getString("versionName"),
            commit = manifestJson.optString("commit", "unknown"),
            apkAssetId = apkAssetId,
            sha256 = manifestJson.getString("sha256").lowercase()
        )
        if (!manifest.sha256.matches(Regex("[a-f0-9]{64}"))) {
            throw IOException("The update manifest contains an invalid SHA-256 digest.")
        }
        val current = if (Build.VERSION.SDK_INT >= 28) {
            context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0).versionCode.toLong()
        }
        UpdateCheck(current, manifest)
    }

    private fun findAssetId(assets: org.json.JSONArray, name: String): Long {
        for (index in 0 until assets.length()) {
            val asset = assets.getJSONObject(index)
            if (asset.optString("name") == name) return asset.getLong("id")
        }
        throw IOException("The development release is missing $name.")
    }

    suspend fun downloadAndVerify(context: Context, manifest: UpdateManifest): File = withContext(Dispatchers.IO) {
        val token = loadToken(context) ?: throw IOException("GitHub token is no longer available.")
        val directory = File(context.cacheDir, "updates").apply { mkdirs() }
        val apk = File(directory, "pocketwindows-update.apk")
        downloadAssetToFile(manifest.apkAssetId, token, apk)
        val digest = MessageDigest.getInstance("SHA-256")
        val actual = apk.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        }
        if (actual != manifest.sha256) {
            apk.delete()
            throw IOException("Update integrity check failed: SHA-256 did not match.")
        }
        verifyPackageAndSigner(context, apk, manifest.versionCode)
        apk
    }

    @Suppress("DEPRECATION")
    private fun verifyPackageAndSigner(context: Context, apk: File, expectedVersion: Long) {
        val flags = if (Build.VERSION.SDK_INT >= 28) android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES else android.content.pm.PackageManager.GET_SIGNATURES
        val candidate = context.packageManager.getPackageArchiveInfo(apk.absolutePath, flags)
            ?: throw IOException("Downloaded file is not a valid Android package.")
        if (candidate.packageName != context.packageName) throw IOException("Update package ID does not match PocketWindows.")
        val candidateVersion = if (Build.VERSION.SDK_INT >= 28) candidate.longVersionCode else candidate.versionCode.toLong()
        if (candidateVersion != expectedVersion) throw IOException("APK version does not match the signed update manifest.")

        val installed = context.packageManager.getPackageInfo(context.packageName, flags)
        val installedSignatures = if (Build.VERSION.SDK_INT >= 28) {
            installed.signingInfo?.apkContentsSigners
        } else {
            installed.signatures
        } ?: throw IOException("Could not read the installed app signing certificate.")
        val candidateSignatures = if (Build.VERSION.SDK_INT >= 28) {
            candidate.signingInfo?.apkContentsSigners
        } else {
            candidate.signatures
        } ?: throw IOException("Could not read the downloaded app signing certificate.")
        val installedDigests = installedSignatures.map { sha256(it.toByteArray()) }.toSet()
        val candidateDigests = candidateSignatures.map { sha256(it.toByteArray()) }.toSet()
        if (installedDigests != candidateDigests) {
            throw IOException("This build uses a new development signing key. Install this update once manually; future in-app updates will work.")
        }
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    fun canInstallPackages(context: Context): Boolean =
        Build.VERSION.SDK_INT < 26 || context.packageManager.canRequestPackageInstalls()

    fun openInstallPermissionSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    fun launchInstaller(context: Context, apk: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
        val intent = Intent(Intent.ACTION_INSTALL_PACKAGE).apply {
            data = uri
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            putExtra(Intent.EXTRA_RETURN_RESULT, true)
        }
        context.startActivity(intent)
    }

    private fun githubJson(url: String, token: String): JSONObject =
        JSONObject(String(openGitHub(url, token, "application/vnd.github+json"), Charsets.UTF_8))

    private fun downloadAssetBytes(assetId: Long, token: String): ByteArray =
        openGitHub("https://api.github.com/repos/$OWNER/$REPO/releases/assets/$assetId", token, "application/octet-stream")

    private fun downloadAssetToFile(assetId: Long, token: String, destination: File) {
        var currentUrl = "https://api.github.com/repos/$OWNER/$REPO/releases/assets/$assetId"
        var includeAuthorization = true
        repeat(5) {
            val connection = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 20_000
                readTimeout = 120_000
                instanceFollowRedirects = false
                setRequestProperty("Accept", "application/octet-stream")
                setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                if (includeAuthorization) setRequestProperty("Authorization", "Bearer $token")
                setRequestProperty("User-Agent", "PocketWindows-Dev-Updater")
            }
            val status = connection.responseCode
            if (status in 200..299) {
                val contentLength = connection.contentLengthLong
                if (contentLength > 250L * 1024L * 1024L) {
                    connection.disconnect()
                    throw IOException("Update package exceeds the 250 MiB safety limit.")
                }
                try {
                    connection.inputStream.use { input ->
                        FileOutputStream(destination).use { output ->
                            val buffer = ByteArray(128 * 1024)
                            var total = 0L
                            while (true) {
                                val count = input.read(buffer)
                                if (count < 0) break
                                total += count
                                if (total > 250L * 1024L * 1024L) {
                                    throw IOException("Update package exceeds the 250 MiB safety limit.")
                                }
                                output.write(buffer, 0, count)
                            }
                        }
                    }
                } finally {
                    connection.disconnect()
                }
                return
            }
            if (status in 300..399) {
                val redirect = connection.getHeaderField("Location") ?: throw IOException("GitHub returned an empty redirect.")
                connection.disconnect()
                currentUrl = redirect
                includeAuthorization = false
            } else {
                val detail = connection.errorStream?.bufferedReader()?.use { it.readText() }?.take(500).orEmpty()
                connection.disconnect()
                throw IOException("GitHub download failed (HTTP $status). ${detail.ifBlank { "Check the token and repository access." }}")
            }
        }
        throw IOException("GitHub download redirected too many times.")
    }

    private fun openGitHub(url: String, token: String, accept: String): ByteArray {
        var currentUrl = url
        var includeAuthorization = true
        repeat(5) {
            val connection = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 20_000
                readTimeout = 60_000
                instanceFollowRedirects = false
                setRequestProperty("Accept", accept)
                setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                if (includeAuthorization) setRequestProperty("Authorization", "Bearer $token")
                setRequestProperty("User-Agent", "PocketWindows-Dev-Updater")
            }
            val status = connection.responseCode
            if (status in 200..299) {
                return connection.inputStream.use { it.readBytes() }.also { connection.disconnect() }
            }
            if (status in 300..399) {
                val redirect = connection.getHeaderField("Location") ?: throw IOException("GitHub returned an empty redirect.")
                connection.disconnect()
                currentUrl = redirect
                includeAuthorization = false
            } else {
                val detail = connection.errorStream?.bufferedReader()?.use { it.readText() }?.take(500).orEmpty()
                connection.disconnect()
                throw IOException("GitHub request failed (HTTP $status). ${detail.ifBlank { "Check the token and repository access." }}")
            }
        }
        throw IOException("GitHub download redirected too many times.")
    }
}
