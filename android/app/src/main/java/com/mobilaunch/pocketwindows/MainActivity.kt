package com.mobilaunch.pocketwindows

import android.os.Bundle
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Ink = Color(0xFF10131C)
private val Panel = Color(0xFF1B2030)
private val Mint = Color(0xFF9CF5D2)
private val Lavender = Color(0xFFB9B5FF)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = Mint, secondary = Lavender, background = Ink,
                surface = Panel, onPrimary = Ink,
                onBackground = Color(0xFFF3F4FA), onSurface = Color(0xFFF3F4FA)
            )) { PocketWindowsApp() }
        }
    }
}

@Composable
private fun PocketWindowsApp() {
    var tab by remember { mutableIntStateOf(0) }
    Scaffold(
        containerColor = Ink,
        bottomBar = {
            NavigationBar(containerColor = Panel) {
                NavigationBarItem(tab == 0, { tab = 0 }, icon = { Icon(Icons.Rounded.Apps, null) }, label = { Text("Library") })
                NavigationBarItem(tab == 1, { tab = 1 }, icon = { Icon(Icons.Rounded.Memory, null) }, label = { Text("Runtime") })
                NavigationBarItem(tab == 2, { tab = 2 }, icon = { Icon(Icons.Rounded.Settings, null) }, label = { Text("Settings") })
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
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(22.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("POCKETWINDOWS", color = Mint, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                Text("Your PC library.", fontSize = 30.sp, fontWeight = FontWeight.Bold)
                Text("Windows apps, reimagined for Android.", color = Color(0xFFADB4C8))
            }
        }
        item { RuntimeStatusCard() }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Your library", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text("0 apps", color = Color(0xFFADB4C8), fontSize = 13.sp)
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(26.dp)) {
                Column(Modifier.fillMaxWidth().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(64.dp).background(Brush.linearGradient(listOf(Mint.copy(alpha = .22f), Lavender.copy(alpha = .22f))), CircleShape), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Gamepad, null, tint = Mint, modifier = Modifier.size(30.dp))
                    }
                    Text("Nothing installed yet", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Text("Windows games and applications will appear here when the compatibility runtime is ready.", color = Color(0xFFADB4C8), lineHeight = 20.sp)
                    Button(onClick = {}, enabled = false) { Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(8.dp)); Text("Add Windows app") }
                    Text("INSTALLER SUPPORT COMING LATER", color = Lavender, fontSize = 10.sp, letterSpacing = 1.2.sp)
                }
            }
        }
        item {
            Text("FIRST COMPATIBILITY TARGET", color = Mint, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(22.dp)) {
                Row(Modifier.fillMaxWidth().padding(17.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(46.dp).background(Color(0xFF6C5B8F), RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Gamepad, null, tint = Color.White) }
                    Column(Modifier.weight(1f).padding(start = 13.dp)) {
                        Text("The Sims 4", fontWeight = FontWeight.SemiBold)
                        Text("Compatibility target · Not yet tested", color = Color(0xFFADB4C8), fontSize = 12.sp)
                    }
                    Icon(Icons.Rounded.ArrowForward, null, tint = Lavender)
                }
            }
        }
        item { Text("PocketWindows Alpha 0.1 · UI foundation", color = Color(0xFF777F95), fontSize = 11.sp) }
    }
}

@Composable
private fun RuntimeStatusCard() {
    Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(24.dp)) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(9.dp).background(Color(0xFFFFC66E), CircleShape))
                Text("  Runtime not installed", color = Color(0xFFFFD69B), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Spacer(Modifier.weight(1f))
                Text("ALPHA", color = Lavender, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            }
            Text("The foundation is taking shape.", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Text("This is the native launcher shell. Wine, CPU translation, and graphics components will be integrated after device validation.", color = Color(0xFFADB4C8), lineHeight = 19.sp, fontSize = 13.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) { InfoPill("ARM64"); InfoPill("Tensor G5 target"); InfoPill("Vulkan TBD") }
        }
    }
}

@Composable
private fun InfoPill(label: String) {
    Surface(color = Color(0xFF292F43), shape = CircleShape) {
        Text(label, Modifier.padding(horizontal = 10.dp, vertical = 6.dp), color = Color(0xFFD5D9EA), fontSize = 10.sp)
    }
}

@Composable
private fun RuntimeScreen(modifier: Modifier = Modifier) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var report by remember { mutableStateOf<String?>(null) }
    var running by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var surfaceStatus by remember { mutableStateOf("Waiting for Android surface…") }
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
        modifier.fillMaxSize().padding(22.dp).verticalScroll(androidx.compose.foundation.rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Runtime", fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Text("Hardware discovery and runtime setup.", color = Color(0xFFADB4C8))
        RuntimeStatusCard()
        Text("Device diagnostics", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
        Text("Collect CPU, memory, storage, Android ABI, OpenGL ES, thermal, display, and Vulkan details.", color = Color(0xFFADB4C8), fontSize = 13.sp)
        Button(
            enabled = !running,
            onClick = {
                running = true
                status = "Running hardware probes…"
                scope.launch {
                    try {
                        report = withContext(kotlinx.coroutines.Dispatchers.IO) {
                            DeviceDiagnostics.collect(context, surfaceStatus)
                        }
                        status = "Diagnostics complete."
                    } catch (error: Exception) {
                        status = "Diagnostics failed: ${error.message ?: error.javaClass.simpleName}"
                    } finally {
                        running = false
                    }
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Rounded.Memory, null)
            Spacer(Modifier.width(8.dp))
            Text(if (running) "Probing device…" else "Run full device diagnostics")
        }
        if (report != null) {
            OutlinedButton(onClick = { DeviceDiagnostics.share(context, report!!) }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.Share, null)
                Spacer(Modifier.width(8.dp))
                Text("Share diagnostics report")
            }
            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) {
                Text(report!!, Modifier.fillMaxWidth().padding(14.dp), color = Color(0xFFE1E5F2), fontSize = 11.sp, lineHeight = 16.sp)
            }
        }
        status?.let { Text(it, color = Mint, fontSize = 12.sp) }

        Divider(color = Color(0xFF343B50))
        Text("Vulkan presentation test", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
        Text("Creates a real Android native window surface, selects a graphics/present queue, creates a swapchain, acquires an image, and submits a presentation. If the surface supports transfer-destination images, the test clears one frame before presenting.", color = Color(0xFFADB4C8), fontSize = 13.sp, lineHeight = 19.sp)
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
                                    surfaceStatus = "Testing native surface, swapchain, and presentation…"
                                    scope.launch {
                                        val result = withContext(kotlinx.coroutines.Dispatchers.IO) {
                                            runCatching { VulkanProbe.testSurface(holder.surface) }
                                                .getOrElse { "Surface test failed: ${it.javaClass.simpleName}: ${it.message}" }
                                        }
                                        surfaceStatus = result
                                    }
                                }
                                override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = Unit
                                override fun surfaceDestroyed(holder: SurfaceHolder) {
                                    surfaceTestStarted = false
                                    surfaceStatus = "Surface destroyed. Reopen Runtime to run the test again."
                                }
                            }
                            surfaceCallback = callback
                            view.holder.addCallback(callback)
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(180.dp)
                )
                Text(surfaceStatus, color = if (surfaceStatus.contains("passed", ignoreCase = true)) Mint else Color(0xFFFFD69B), fontSize = 12.sp, lineHeight = 17.sp)
            }
        }
        Text("Runtime components", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
        ComponentRow("Wine", "Windows API compatibility · planned")
        ComponentRow("Box64", "x86-64 instruction translation · planned")
        ComponentRow("Graphics bridge", "Direct3D / Vulkan compatibility · hardware probe first")
        ComponentRow("Linux userspace", "Isolated ARM64 runtime environment · planned")
    }
}

@Composable
private fun ComponentRow(name: String, detail: String) {
    Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Memory, null, tint = Mint)
            Column(Modifier.padding(start = 12.dp)) {
                Text(name, fontWeight = FontWeight.SemiBold)
                Text(detail, color = Color(0xFFADB4C8), fontSize = 12.sp)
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

    Column(
        modifier.fillMaxSize().padding(22.dp).verticalScroll(androidx.compose.foundation.rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Settings", fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Text("Device profile", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
        ComponentRow("Google Pixel 10 Pro XL", "Target device · Tensor G5 · ARM64")
        ComponentRow("Graphics backend", "Select after the Vulkan hardware report")
        ComponentRow("Input profiles", "Touch, mouse, keyboard, and controllers")

        Divider(color = Color(0xFF343B50))
        Text("Development updater", fontWeight = FontWeight.SemiBold, fontSize = 20.sp)
        Text("PocketWindows checks the private GitHub development channel, verifies the APK hash and signing certificate, then asks Android to install it.", color = Color(0xFFADB4C8), fontSize = 13.sp, lineHeight = 19.sp)
        Text(if (tokenSaved) "GitHub access token saved securely on this device." else "Connect a read-only GitHub token to access private development builds.", color = if (tokenSaved) Mint else Color(0xFFFFD69B), fontSize = 12.sp)
        OutlinedTextField(
            value = tokenInput,
            onValueChange = { tokenInput = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("GitHub personal access token") },
            placeholder = { Text("github_pat_…") },
            singleLine = true,
            visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation()
        )
        Text("Create a fine-grained token for MobiLaunch/PocketWindows with Actions: Read-only. It is encrypted using Android Keystore and sent only to api.github.com.", color = Color(0xFFADB4C8), fontSize = 11.sp, lineHeight = 16.sp)
        OutlinedButton(
            onClick = {
                context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://github.com/settings/personal-access-tokens/new")))
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Create GitHub read-only token") }
        Button(
            enabled = tokenInput.isNotBlank(),
            onClick = {
                try {
                    UpdateManager.saveToken(context, tokenInput.trim())
                    tokenInput = ""
                    tokenSaved = true
                    message = "GitHub token encrypted and saved."
                } catch (error: Exception) {
                    message = error.message ?: "Could not save token."
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Save token securely") }
        OutlinedButton(
            enabled = tokenSaved && !checking,
            onClick = {
                checking = true
                message = "Checking development channel…"
                scope.launch {
                    try {
                        update = UpdateManager.checkForUpdate(context)
                        stagedApk = null
                        message = if (update!!.updateAvailable) {
                            "Build ${update!!.latest.versionName} is available."
                        } else {
                            "PocketWindows is up to date."
                        }
                    } catch (error: Exception) {
                        message = error.message ?: "Update check failed."
                    } finally {
                        checking = false
                    }
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Rounded.Refresh, null)
            Spacer(Modifier.width(8.dp))
            Text(if (checking) "Checking…" else "Check for updates")
        }
        update?.let { result ->
            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("DEVELOPMENT CHANNEL", color = Mint, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
                    Text("Latest: ${result.latest.versionName}", fontWeight = FontWeight.SemiBold)
                    Text("Commit: ${result.latest.commit.take(12)}", color = Color(0xFFADB4C8), fontSize = 11.sp)
                    Text(if (result.updateAvailable) "An update is ready to download." else "You already have this build or a newer one.", color = Color(0xFFADB4C8), fontSize = 12.sp)
                }
            }
            if (result.updateAvailable) {
                Button(
                    enabled = !checking,
                    onClick = {
                        checking = true
                        message = "Downloading and verifying APK…"
                        scope.launch {
                            try {
                                val apk = UpdateManager.downloadAndVerify(context, result.latest)
                                stagedApk = apk
                                if (UpdateManager.canInstallPackages(context)) {
                                    UpdateManager.launchInstaller(context, apk)
                                    message = "Verified. Android package installer opened."
                                } else {
                                    UpdateManager.openInstallPermissionSettings(context)
                                    message = "Allow PocketWindows to install updates, return here, then tap Install verified update."
                                }
                            } catch (error: Exception) {
                                message = error.message ?: "Update download failed."
                            } finally {
                                checking = false
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Download, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Download and verify update")
                }
            }
        }
        if (stagedApk != null) {
            Button(
                onClick = {
                    if (UpdateManager.canInstallPackages(context)) {
                        UpdateManager.launchInstaller(context, stagedApk!!)
                    } else {
                        UpdateManager.openInstallPermissionSettings(context)
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Install verified update") }
        }
        message?.let { Text(it, color = Mint, fontSize = 12.sp, lineHeight = 17.sp) }
        Text("Android will always show its own installation confirmation. PocketWindows never silently installs APKs.", color = Color(0xFFADB4C8), fontSize = 11.sp, lineHeight = 16.sp)
    }
}
