package com.mobilaunch.pocketwindows

import android.os.Bundle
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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
    var probeReport by remember { mutableStateOf<String?>(null) }
    Column(
        modifier.fillMaxSize().padding(22.dp).verticalScroll(androidx.compose.foundation.rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Runtime", fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Text("The compatibility engine is not installed yet.", color = Color(0xFFADB4C8))
        RuntimeStatusCard()
        Text("Pixel hardware check", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
        Text("Before selecting a Windows graphics stack, PocketWindows needs to inspect the actual Vulkan device and driver exposed by Android.", color = Color(0xFFADB4C8), fontSize = 13.sp)
        Button(
            onClick = {
                probeReport = try {
                    VulkanProbe.query()
                } catch (error: Throwable) {
                    "Probe failed: ${error.javaClass.simpleName}: ${error.message ?: "unknown error"}"
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Rounded.Memory, null)
            Spacer(Modifier.width(8.dp))
            Text("Run Vulkan hardware check")
        }
        probeReport?.let { result ->
            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("DEVICE REPORT", color = Mint, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                    Text(result, color = Color(0xFFE1E5F2), fontSize = 12.sp, lineHeight = 18.sp)
                }
            }
        }
        Text("Planned components", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
        ComponentRow("Wine", "Windows API compatibility")
        ComponentRow("Box64", "x86-64 instruction translation")
        ComponentRow("Graphics bridge", "Direct3D / Vulkan compatibility")
        ComponentRow("Linux userspace", "Isolated ARM64 runtime environment")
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
    Column(modifier.fillMaxSize().padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Settings", fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Text("Device profile", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
        ComponentRow("Google Pixel 10 Pro XL", "Target device · Tensor G5 · ARM64")
        ComponentRow("Graphics backend", "Automatic selection · Not configured")
        ComponentRow("Input profiles", "Touch, mouse, keyboard, and controllers")
        Text("Hardware detection and runtime configuration will arrive in a later milestone.", color = Color(0xFFADB4C8), fontSize = 13.sp)
    }
}
