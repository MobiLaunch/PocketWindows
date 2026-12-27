package com.mobilaunch.pocketwindows

import android.os.Bundle
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Ink = Color(0xFF0B111A)
private val Panel = Color(0xFF151E2A)
private val Raised = Color(0xFF202C3B)
private val Mint = Color(0xFF91E7C1)
private val Lavender = Color(0xFFB9C8FF)
private val Muted = Color(0xFFB0BDCE)
private val SoftOutline = Color(0xFF344356)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = Mint,
                secondary = Lavender,
                background = Ink,
                surface = Panel,
                surfaceVariant = Raised,
                onPrimary = Ink,
                onBackground = Color(0xFFF2F5F8),
                onSurface = Color(0xFFF2F5F8),
                onSurfaceVariant = Muted,
                outline = SoftOutline,
                surfaceTint = Mint
            ),
                shapes = Shapes(
                    extraSmall = RoundedCornerShape(10.dp),
                    small = RoundedCornerShape(14.dp),
                    medium = RoundedCornerShape(20.dp),
                    large = RoundedCornerShape(26.dp),
                    extraLarge = RoundedCornerShape(30.dp)
                )
            ) { PocketWindowsApp() }
        }
    }
}

@Composable
private fun PocketWindowsApp() {
    var tab by remember { mutableIntStateOf(0) }
    Scaffold(
        containerColor = Ink,
        bottomBar = {
            NavigationBar(
                containerColor = Panel,
                contentColor = Color(0xFFF2F5F8),
                tonalElevation = 8.dp,
                windowInsets = WindowInsets.navigationBars
            ) {
                NavigationBarItem(
                    selected = tab == 0,
                    onClick = { tab = 0 },
                    icon = { Icon(Icons.Rounded.Apps, contentDescription = null) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Ink,
                        selectedTextColor = Mint,
                        indicatorColor = Mint,
                        unselectedIconColor = Muted,
                        unselectedTextColor = Muted
                    ),
                    label = { Text("Library", fontWeight = FontWeight.SemiBold) }
                )
                NavigationBarItem(
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    icon = { Icon(Icons.Rounded.Memory, contentDescription = null) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Ink,
                        selectedTextColor = Mint,
                        indicatorColor = Mint,
                        unselectedIconColor = Muted,
                        unselectedTextColor = Muted
                    ),
                    label = { Text("Runtime", fontWeight = FontWeight.SemiBold) }
                )
                NavigationBarItem(
                    selected = tab == 2,
                    onClick = { tab = 2 },
                    icon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Ink,
                        selectedTextColor = Mint,
                        indicatorColor = Mint,
                        unselectedIconColor = Muted,
                        unselectedTextColor = Muted
                    ),
                    label = { Text("Settings", fontWeight = FontWeight.SemiBold) }
                )
            }
        }
    ) { padding ->
        when (tab) {
            0 -> LibraryScreen(Modifier.padding(padding))
            1 -> RuntimeScreen(Modifier.padding(padding))
            else -> SettingsScreen(Modifier.padding(padding))
        }
    }
}

@Composable
private fun LibraryScreen(modifier: Modifier = Modifier) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var entries by remember { mutableStateOf(WindowsLibrary.entries(context)) }
    var importing by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var pendingRemoval by remember { mutableStateOf<WindowsLibraryEntry?>(null) }

    val importPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            importing = true
            message = null
            scope.launch {
                try {
                    val entry = withContext(Dispatchers.IO) {
                        WindowsLibrary.importDocument(context, uri)
                    }
                    entries = withContext(Dispatchers.IO) { WindowsLibrary.entries(context) }
                    message = "Imported ${entry.displayName}"
                } catch (error: Exception) {
                    message = error.message ?: "The selected file could not be imported."
                } finally {
                    importing = false
                }
            }
        }
    }

    Column(
        modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(
                "POCKETWINDOWS",
                color = Mint,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp
            )
            Text("Your Windows library.", fontSize = 27.sp, fontWeight = FontWeight.Bold)
            Text("Keep your Windows installers and apps together.", color = Muted)
        }

        Button(
            onClick = {
                importPicker.launch(arrayOf(
                    "application/x-msdownload",
                    "application/vnd.microsoft.portable-executable",
                    "application/x-msi",
                    "application/octet-stream",
                    "*/*"
                ))
            },
            enabled = !importing,
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            shape = RoundedCornerShape(18.dp),
            contentPadding = PaddingValues(vertical = 15.dp)
        ) {
            Icon(if (importing) Icons.Rounded.HourglassTop else Icons.Rounded.Add, null)
            Spacer(Modifier.width(9.dp))
            Text(if (importing) "Importing file…" else "Import Windows file")
        }

        Text(
            "EXE and MSI files are copied into PocketWindows private storage. Importing does not execute or install them.",
            color = Muted,
            fontSize = 12.sp,
            lineHeight = 17.sp
        )

        message?.let { Text(it, color = if (it.startsWith("Imported") || it.startsWith("Removed") || it.startsWith("Token saved") || it.startsWith("PocketWindows is up to date") || it.startsWith("Verified")) Mint else Color(0xFFFF9B9B), fontSize = 12.sp) }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Imported files", fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            if (entries.isNotEmpty()) {
                Text(entries.size.toString(), color = Muted, fontSize = 13.sp)
            }
        }

        if (entries.isEmpty()) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        Modifier.size(84.dp).background(
                            Brush.linearGradient(listOf(Mint.copy(alpha = .20f), Lavender.copy(alpha = .20f))),
                            CircleShape
                        ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.FolderOpen, null, tint = Mint, modifier = Modifier.size(34.dp))
                    }
                    Text("Your library is empty", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Import a Windows EXE or MSI to add it here.",
                        color = Muted,
                        fontSize = 13.sp
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 12.dp)
            ) {
                items(entries, key = { it.id }) { entry ->
                    LibraryEntryCard(entry = entry, onRemove = { pendingRemoval = entry })
                }
            }
        }
    }

    pendingRemoval?.let { entry ->
        AlertDialog(
            onDismissRequest = { pendingRemoval = null },
            title = { Text("Remove file?") },
            text = { Text("${entry.displayName} will be deleted from PocketWindows storage.") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        withContext(Dispatchers.IO) { WindowsLibrary.remove(context, entry) }
                        entries = withContext(Dispatchers.IO) { WindowsLibrary.entries(context) }
                        pendingRemoval = null
                        message = "Removed ${entry.displayName}"
                    }
                }) { Text("Remove", color = Color(0xFFFF9B9B)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingRemoval = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun LibraryEntryCard(entry: WindowsLibraryEntry, onRemove: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Panel),
        shape = RoundedCornerShape(20.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 15.dp, top = 13.dp, bottom = 13.dp, end = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(48.dp).background(Color(0xFF292F43), RoundedCornerShape(13.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (entry.extension == "msi") Icons.Rounded.InstallDesktop else Icons.Rounded.Apps,
                    contentDescription = null,
                    tint = Mint
                )
            }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(entry.displayName, fontWeight = FontWeight.SemiBold, maxLines = 2)
                Text(
                    if (entry.extension == "exe" && entry.bitness > 0) {
                        "${entry.bitness}-bit ${entry.architecture} · ${entry.subsystem} · ${formatBytes(entry.sizeBytes)}"
                    } else {
                        "${entry.extension.uppercase()} · ${formatBytes(entry.sizeBytes)}"
                    },
                    color = Muted,
                    fontSize = 12.sp
                )
            }
            IconButton(onClick = onRemove, modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove file", tint = Muted)
            }
        }
    }
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024L * 1024L -> String.format("%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
    bytes >= 1024L * 1024L -> String.format("%.1f MB", bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> String.format("%.0f KB", bytes / 1024.0)
    else -> "$bytes B"
}

@Composable
private fun RuntimeScreen(modifier: Modifier = Modifier) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var report by remember { mutableStateOf<String?>(null) }
    var running by remember { mutableStateOf(false) }
    var diagnosticsError by remember { mutableStateOf<String?>(null) }
    var tracerProbeRunning by remember { mutableStateOf(false) }
    var tracerProbeReport by remember { mutableStateOf<String?>(null) }
    var surfaceStatus by remember { mutableStateOf("Waiting for the Android window surface…") }
    var surfaceView by remember { mutableStateOf<SurfaceView?>(null) }
    var surfaceCallback by remember { mutableStateOf<SurfaceHolder.Callback?>(null) }
    var surfaceTestStarted by remember { mutableStateOf(false) }

    DisposableEffect(surfaceView, surfaceCallback) {
        val view = surfaceView
        val callback = surfaceCallback
        onDispose {
            if (view != null && callback != null) view.holder.removeCallback(callback)
        }
    }

    Column(
        modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 20.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Runtime", fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Windows execution", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                Text(
                    "The Runtime screen can verify Android child tracing, static Linux rootfs path translation, and an isolated dynamic PT_INTERP loader-mapping experiment. A PASS on that experiment is not glibc or general dynamic-linker support. Box64 and Wine are not integrated yet, so imported Windows files still cannot be launched in this build.",
                    color = Muted,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
            }
        }

        Text("Linux rootfs execution", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
        Text(
            "Run three bounded checks: launch the tracer against Android's /system/bin/true, run a static ARM64 guest through app-private rootfs path rewriting, then test whether a pre-patched dynamic ELF can enter the packaged PT_INTERP loader through /proc/self/cwd. The final stage uses a tiny freestanding interpreter stub; it is not glibc, Box64, Wine, or Windows execution.",
            color = Muted,
            fontSize = 13.sp,
            lineHeight = 18.sp
        )
        Button(
            enabled = !tracerProbeRunning,
            onClick = {
                tracerProbeRunning = true
                tracerProbeReport = null
                scope.launch {
                    try {
                        tracerProbeReport = AndroidTracerProbe.run(context)
                    } catch (error: Exception) {
                        tracerProbeReport = "Result: FAIL\n${error.javaClass.simpleName}: ${error.message}"
                    } finally {
                        tracerProbeRunning = false
                    }
                }
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
        ) {
            Icon(Icons.Rounded.Terminal, null)
            Spacer(Modifier.width(8.dp))
            Text(if (tracerProbeRunning) "Testing tracer…" else "Run Linux rootfs smoke test")
        }
        if (tracerProbeReport != null) {
            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        tracerProbeReport!!,
                        color = Color(0xFFE1E5F2),
                        fontSize = 11.sp,
                        lineHeight = 16.sp
                    )
                    OutlinedButton(
                        onClick = { AndroidTracerProbe.share(context, tracerProbeReport!!) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                    ) {
                        Icon(Icons.Rounded.Share, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Share tracer results")
                    }
                }
            }
        }

        Text("Device diagnostics", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
        Text(
            "Collect CPU, memory, storage, Android ABI, OpenGL ES, thermal, display, and Vulkan information. Also test ptrace only against a child process PocketWindows creates itself.",
            color = Muted,
            fontSize = 13.sp,
            lineHeight = 18.sp
        )
        Button(
            enabled = !running,
            onClick = {
                running = true
                diagnosticsError = null
                scope.launch {
                    try {
                        report = withContext(Dispatchers.IO) {
                            DeviceDiagnostics.collect(context, surfaceStatus)
                        }
                    } catch (error: Exception) {
                        diagnosticsError = error.message ?: error.javaClass.simpleName
                    } finally {
                        running = false
                    }
                }
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
        ) {
            Icon(Icons.Rounded.Memory, null)
            Spacer(Modifier.width(8.dp))
            Text(if (running) "Collecting…" else "Collect device diagnostics")
        }
        diagnosticsError?.let { Text("Diagnostics failed: $it", color = Color(0xFFFF9B9B), fontSize = 12.sp) }
        if (report != null) {
            OutlinedButton(
                onClick = { DeviceDiagnostics.share(context, report!!) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
            ) {
                Icon(Icons.Rounded.Share, null)
                Spacer(Modifier.width(8.dp))
                Text("Share diagnostics")
            }
            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) {
                Text(
                    report!!,
                    Modifier.fillMaxWidth().padding(14.dp),
                    color = Color(0xFFE1E5F2),
                    fontSize = 11.sp,
                    lineHeight = 16.sp
                )
            }
        }

        HorizontalDivider(color = Color(0xFF343B50))
        Text("Vulkan presentation", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
        Text(
            "A live native-window test creates a swapchain, acquires an image, clears a frame when supported, and presents it.",
            color = Muted,
            fontSize = 13.sp,
            lineHeight = 18.sp
        )
        Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) {
            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AndroidView(
                    factory = { viewContext ->
                        SurfaceView(viewContext).also { view ->
                            surfaceView = view
                            val callback = object : SurfaceHolder.Callback {
                                override fun surfaceCreated(holder: SurfaceHolder) {
                                    if (surfaceTestStarted) return
                                    surfaceTestStarted = true
                                    surfaceStatus = "Testing surface and presentation…"
                                    scope.launch {
                                        val result = withContext(Dispatchers.IO) {
                                            runCatching { VulkanProbe.testSurface(holder.surface) }
                                                .getOrElse { "Surface test failed: ${it.javaClass.simpleName}: ${it.message}" }
                                        }
                                        surfaceStatus = result
                                    }
                                }

                                override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = Unit

                                override fun surfaceDestroyed(holder: SurfaceHolder) {
                                    surfaceTestStarted = false
                                    surfaceStatus = "Surface closed. Reopen Runtime to test again."
                                }
                            }
                            surfaceCallback = callback
                            view.holder.addCallback(callback)
                        }
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).height(180.dp)
                )
                Text(
                    surfaceStatus,
                    color = if (surfaceStatus.contains("passed", ignoreCase = true)) Mint else Muted,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
            }
        }
    }
}

@Composable
private fun SettingsScreen(modifier: Modifier = Modifier) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var tokenInput by remember { mutableStateOf("") }
    var tokenSaved by remember { mutableStateOf(UpdateManager.hasToken(context)) }
    var checking by remember { mutableStateOf(false) }
    var update by remember { mutableStateOf<UpdateCheck?>(null) }
    var stagedApk by remember { mutableStateOf<java.io.File?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var messageIsError by remember { mutableStateOf(false) }

    Column(
        modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 20.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Settings", fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Text("Development updates", fontWeight = FontWeight.SemiBold, fontSize = 19.sp)
        Text(
            "Check the private GitHub development channel. PocketWindows verifies the APK hash and signing certificate before asking Android to install an update.",
            color = Muted,
            fontSize = 13.sp,
            lineHeight = 19.sp
        )
        Text(
            if (tokenSaved) "A GitHub read-only token is saved on this device."
            else "Add a GitHub read-only token to access private development builds.",
            color = Muted,
            fontSize = 12.sp
        )
        OutlinedTextField(
            value = tokenInput,
            onValueChange = { tokenInput = it },
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            label = { Text("GitHub personal access token") },
            placeholder = { Text("github_pat_…") },
            singleLine = true,
            visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation()
        )
        Text(
            "Use a fine-grained token for MobiLaunch/PocketWindows with Actions: Read-only. It is encrypted using Android Keystore.",
            color = Muted,
            fontSize = 11.sp,
            lineHeight = 16.sp
        )
        OutlinedButton(
            onClick = {
                context.startActivity(android.content.Intent(
                    android.content.Intent.ACTION_VIEW,
                    android.net.Uri.parse("https://github.com/settings/personal-access-tokens/new")
                ))
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
        ) { Text("Create GitHub read-only token") }

        Button(
            enabled = tokenInput.isNotBlank(),
            onClick = {
                try {
                    UpdateManager.saveToken(context, tokenInput.trim())
                    tokenInput = ""
                    tokenSaved = true
                    messageIsError = false
                    message = "Token saved securely."
                } catch (error: Exception) {
                    messageIsError = true
                    message = error.message ?: "Could not save token."
                }
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
        ) { Text("Save token") }

        OutlinedButton(
            enabled = tokenSaved && !checking,
            onClick = {
                checking = true
                message = null
                messageIsError = false
                scope.launch {
                    try {
                        update = UpdateManager.checkForUpdate(context)
                        stagedApk = null
                        messageIsError = false
                        message = if (update!!.updateAvailable) {
                            "Build ${update!!.latest.versionName} is available."
                        } else {
                            "PocketWindows is up to date."
                        }
                    } catch (error: Exception) {
                        messageIsError = true
                        message = error.message ?: "Update check failed."
                    } finally {
                        checking = false
                    }
                }
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
        ) {
            Icon(Icons.Rounded.Refresh, null)
            Spacer(Modifier.width(8.dp))
            Text(if (checking) "Checking…" else "Check for updates")
        }

        update?.let { result ->
            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Latest build", color = Muted, fontSize = 11.sp)
                    Text(result.latest.versionName, fontWeight = FontWeight.SemiBold)
                    Text("Commit ${result.latest.commit.take(12)}", color = Muted, fontSize = 11.sp)
                    Text(
                        if (result.updateAvailable) "An update is available."
                        else "You already have this build or a newer one.",
                        color = Muted,
                        fontSize = 12.sp
                    )
                }
            }
            if (result.updateAvailable) {
                Button(
                    enabled = !checking,
                    onClick = {
                        checking = true
                        messageIsError = false
                        message = "Downloading and verifying APK…"
                        scope.launch {
                            try {
                                val apk = UpdateManager.downloadAndVerify(context, result.latest)
                                stagedApk = apk
                                if (UpdateManager.canInstallPackages(context)) {
                                    UpdateManager.launchInstaller(context, apk)
                                    message = "Verified. Android's installer is ready."
                                } else {
                                    UpdateManager.openInstallPermissionSettings(context)
                                    message = "Allow PocketWindows to install updates, then return and tap Install verified update."
                                }
                            } catch (error: Exception) {
                                messageIsError = true
                                message = error.message ?: "Update download failed."
                            } finally {
                                checking = false
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                ) {
                    Icon(Icons.Rounded.Download, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Download and verify update")
                }
            }
        }

        stagedApk?.let { apk ->
            Button(
                onClick = {
                    if (UpdateManager.canInstallPackages(context)) {
                        UpdateManager.launchInstaller(context, apk)
                    } else {
                        UpdateManager.openInstallPermissionSettings(context)
                    }
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
            ) { Text("Install verified update") }
        }
        message?.let { Text(it, color = if (messageIsError) Color(0xFFFF9B9B) else Muted, fontSize = 12.sp, lineHeight = 17.sp) }
        Text(
            "Android always displays its own installation confirmation. PocketWindows never silently installs APKs.",
            color = Muted,
            fontSize = 11.sp,
            lineHeight = 16.sp
        )
    }
}
