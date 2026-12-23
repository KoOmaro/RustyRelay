package com.sujalx7.rustyrelay

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.res.painterResource
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.Looper
import com.sujalx7.rustyrelay.audio.InternalAudioSender
import com.sujalx7.rustyrelay.audio.MicSender
import com.sujalx7.rustyrelay.audio.RelayClient
import com.sujalx7.rustyrelay.discovery.MdnsBrowser
import com.sujalx7.rustyrelay.protocol.LatencyPreset
import com.sujalx7.rustyrelay.protocol.ProtocolConstants
import com.sujalx7.rustyrelay.service.RelayForegroundService
import com.sujalx7.rustyrelay.ui.theme.AppThemeMode
import com.sujalx7.rustyrelay.ui.theme.RrDanger
import com.sujalx7.rustyrelay.ui.theme.RrLive
import com.sujalx7.rustyrelay.ui.theme.RustyRelayTheme
import java.net.NetworkInterface

private enum class PhoneTab { CONNECT, SETTINGS }

private fun detectUsbTetherPeers(): List<String> {
    val peers = mutableListOf<String>()
    runCatching {
        java.io.File("/proc/net/arp").readLines().drop(1).forEach { line ->
            val cols = line.trim().split(Regex("\\s+"))
            if (cols.size >= 6) {
                val ip = cols[0]
                val dev = cols[5].lowercase()
                if ((dev.contains("rndis") || dev.contains("usb") || dev.contains("ncm")) && ip.contains(".")) {
                    peers.add(ip)
                }
            }
        }
    }
    return peers.distinct()
}

private fun classifyTransport(ip: String): String {
    return when {
        ip.startsWith("192.168.137.") -> "Hotspot"
        ip.startsWith("192.168.42.") || ip.startsWith("10.") -> "USB"
        else -> "Wi-Fi"
    }
}

private fun isNewerVersion(latestTag: String, current: String): Boolean {
    fun parse(v: String): List<Int> = v.trim().trimStart('v', 'V')
        .split('.', '-', '+').take(3).map { it.toIntOrNull() ?: 0 }
    val l = parse(latestTag)
    val c = parse(current)
    for (i in 0..2) {
        val lv = l.getOrElse(i) { 0 }
        val cv = c.getOrElse(i) { 0 }
        if (lv != cv) return lv > cv
    }
    return false
}

private fun checkGithubUpdate(currentVersion: String, onResult: (String, Boolean) -> Unit) {
    Thread {
        var newer = false
        val msg = runCatching {
            val url = java.net.URL("https://api.github.com/repos/Sujalx77/RustyRelay/releases/latest")
            val conn = (url.openConnection() as java.net.HttpURLConnection).apply {
                connectTimeout = 8_000
                readTimeout = 8_000
                setRequestProperty("User-Agent", "RustyRelay-Android")
            }
            val code = conn.responseCode
            if (code == 404) {
                "No published GitHub release yet (running v$currentVersion)."
            } else if (code in 200..299) {
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val tag = org.json.JSONObject(body).optString("tag_name", "")
                newer = tag.isNotBlank() && isNewerVersion(tag, currentVersion)
                when {
                    tag.isBlank() -> "You're up to date (v$currentVersion)."
                    newer -> "New version available: $tag (current: v$currentVersion)"
                    else -> "You're up to date (v$currentVersion)."
                }
            } else {
                "Update check returned HTTP $code."
            }
        }.getOrElse {
            "Update check failed (check internet connection)."
        }
        onResult(msg, newer)
    }.start()
}

private fun detectUsbTetherInterface(): String? {
    return runCatching {
        val ifaces = NetworkInterface.getNetworkInterfaces() ?: return null
        while (ifaces.hasMoreElements()) {
            val nif = ifaces.nextElement()
            val name = nif.name.lowercase()
            if (nif.isUp && (name.contains("rndis") || name.contains("usb") || name.contains("ncm"))) {
                val addrs = nif.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (!addr.isLoopbackAddress && addr.hostAddress?.contains('.') == true) {
                        return "${nif.name} (${addr.hostAddress})"
                    }
                }
            }
        }
        null
    }.getOrNull()
}

class MainActivity : ComponentActivity() {
    private val client = RelayClient()
    private val micSender = MicSender()
    private val internalAudioSender = InternalAudioSender()
    private lateinit var mdns: MdnsBrowser
    private var pendingMicTarget: String? = null
    private var pendingInternalTarget: String? = null
    private val deepLinkHost = mutableStateOf("")
    private val showAudioPrivacyDialog = mutableStateOf(false)

    private val internalProjectionLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
            val target = pendingInternalTarget
            pendingInternalTarget = null
            if (res.resultCode == RESULT_OK && res.data != null && !target.isNullOrBlank()) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val data = res.data!!
                    val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                    // Android 14+ requires starting the mediaProjection foreground service BEFORE getMediaProjection.
                    startStreamService("Streaming phone audio → $target", mediaProjection = true)
                    Handler(Looper.getMainLooper()).postDelayed({
                        runCatching {
                            val proj = mgr.getMediaProjection(res.resultCode, data)
                            if (proj != null) {
                                internalAudioSender.start(proj, target, ProtocolConstants.DEFAULT_AUDIO_PORT)
                            }
                        }
                    }, 220L)
                }
            }
        }

    private val internalPermLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            val target = pendingInternalTarget
            if (granted && !target.isNullOrBlank()) {
                launchInternalCapturePrompt()
            } else {
                pendingInternalTarget = null
            }
        }

    private fun launchInternalCapturePrompt() {
        val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        internalProjectionLauncher.launch(mgr.createScreenCaptureIntent())
    }

    private fun proceedInternalAudio(targetHost: String) {
        pendingInternalTarget = targetHost
        val hasPerm = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (hasPerm) {
            launchInternalCapturePrompt()
        } else {
            internalPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun toggleInternalAudio(targetHost: String) {
        if (internalAudioSender.state.value.streaming) {
            internalAudioSender.stop()
            if (!micSender.state.value.streaming && !client.state.value.connected) {
                stopStreamService()
            }
            return
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        val h = targetHost.trim()
        if (h.isEmpty()) return
        val prefs = getSharedPreferences("rustyrelay_prefs", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("seen_share_screen_note", false)) {
            pendingInternalTarget = h
            showAudioPrivacyDialog.value = true
            return
        }
        proceedInternalAudio(h)
    }

    private fun handleDeepLink(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme == "rustyrelay" && data.host == "mic") {
            val targetHost = data.getQueryParameter("host")?.trim().orEmpty()
            if (targetHost.isNotEmpty()) {
                deepLinkHost.value = targetHost
                if (!micSender.state.value.streaming) {
                    toggleMicStream(targetHost)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleDeepLink(intent)
    }

    private val micPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            val target = pendingMicTarget
            pendingMicTarget = null
            if (granted && !target.isNullOrBlank()) {
                micSender.start(target, ProtocolConstants.DEFAULT_AUDIO_PORT)
                startStreamService("Sending mic → $target")
            }
        }

    private fun toggleMicStream(targetHost: String) {
        if (micSender.state.value.streaming) {
            micSender.stop()
            stopStreamService()
            return
        }
        val h = targetHost.trim()
        if (h.isEmpty()) return
        val hasPerm = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (hasPerm) {
            micSender.start(h, ProtocolConstants.DEFAULT_AUDIO_PORT)
            startStreamService("Sending mic → $h")
        } else {
            pendingMicTarget = h
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("rustyrelay_prefs", Context.MODE_PRIVATE)
        val savedName = prefs.getString("device_name", "") ?: ""
        if (savedName.isNotBlank()) client.setDeviceName(savedName)

        mdns = MdnsBrowser(this)
        mdns.start()
        handleDeepLink(intent)

        setContent {
            val savedThemeName = prefs.getString("theme_mode", AppThemeMode.DARK.name)
            val initialTheme = runCatching { AppThemeMode.valueOf(savedThemeName ?: "DARK") }
                .getOrDefault(AppThemeMode.DARK)
            var themeMode by remember { mutableStateOf(initialTheme) }
            var tab by remember { mutableStateOf(PhoneTab.CONNECT) }
            var deviceName by remember { mutableStateOf(savedName) }
            var updateAvailable by remember { mutableStateOf(false) }

            LaunchedEffect(Unit) {
                checkGithubUpdate("0.2.1") { _, isNewer ->
                    updateAvailable = isNewer
                }
            }

            RustyRelayTheme(mode = themeMode) {
                var showSplash by remember { mutableStateOf(true) }
                if (showSplash) {
                    SplashScreen(onFinished = { showSplash = false })
                    return@RustyRelayTheme
                }
                if (showAudioPrivacyDialog.value) {
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = {
                            showAudioPrivacyDialog.value = false
                            pendingInternalTarget = null
                        },
                        title = { Text("Why Android asks to 'Share screen'") },
                        text = {
                            Text(
                                "To capture internal app audio (music, videos, games), Android requires a MediaProjection consent popup that says 'Share screen'.\n\n" +
                                    "RustyRelay ONLY captures audio — zero video, screenshots, or screen pixels are ever recorded or sent.",
                                fontSize = 13.sp,
                            )
                        },
                        confirmButton = {
                            Button(onClick = {
                                prefs.edit().putBoolean("seen_share_screen_note", true).apply()
                                showAudioPrivacyDialog.value = false
                                val t = pendingInternalTarget
                                if (!t.isNullOrBlank()) proceedInternalAudio(t)
                            }) {
                                Text("Got it, Continue")
                            }
                        },
                        dismissButton = {
                            OutlinedButton(onClick = {
                                showAudioPrivacyDialog.value = false
                                pendingInternalTarget = null
                            }) {
                                Text("Cancel")
                            }
                        },
                    )
                }
                Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                    bottomBar = {
                        NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                            NavigationBarItem(
                                selected = tab == PhoneTab.CONNECT,
                                onClick = { tab = PhoneTab.CONNECT },
                                icon = { Icon(Icons.Filled.Headphones, contentDescription = "Connect") },
                                label = { Text("Connect") },
                            )
                            NavigationBarItem(
                                selected = tab == PhoneTab.SETTINGS,
                                onClick = { tab = PhoneTab.SETTINGS },
                                icon = {
                                    Box {
                                        Icon(Icons.Filled.Settings, contentDescription = "Settings")
                                        if (updateAvailable) {
                                            Canvas(
                                                modifier = Modifier
                                                    .size(8.dp)
                                                    .align(Alignment.TopEnd),
                                            ) {
                                                drawCircle(color = RrDanger)
                                            }
                                        }
                                    }
                                },
                                label = { Text("Settings") },
                            )
                        }
                    },
                ) { padding ->
                    Crossfade(targetState = tab, label = "tab-fade") { currentTab ->
                        if (currentTab == PhoneTab.CONNECT) {
                            ConnectScreen(
                                client = client,
                                micSender = micSender,
                                internalAudioSender = internalAudioSender,
                                mdns = mdns,
                                modifier = Modifier.padding(padding),
                                onServiceStart = { label -> startStreamService(label) },
                                onServiceStop = { stopStreamService() },
                                onOpenTethering = { openTetheringSettings() },
                                onToggleMic = { targetHost -> toggleMicStream(targetHost) },
                                onToggleInternalAudio = { targetHost -> toggleInternalAudio(targetHost) },
                                initialMicHost = deepLinkHost.value,
                            )
                        } else {
                            SettingsScreen(
                                deviceName = deviceName,
                                themeMode = themeMode,
                                sampleRate = client.state.collectAsState().value.sampleRate,
                                channels = client.state.collectAsState().value.channels,
                                bitrateKbps = client.state.collectAsState().value.bitrateKbps,
                                modifier = Modifier.padding(padding),
                                onDeviceNameChange = { name ->
                                    deviceName = name
                                    client.setDeviceName(name)
                                    prefs.edit().putString("device_name", name).apply()
                                },
                                onThemeChange = { next ->
                                    themeMode = next
                                    prefs.edit().putString("theme_mode", next.name).apply()
                                },
                                onOpenUrl = { url -> openExternalUrl(url) },
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        mdns.stop()
        client.stop()
        micSender.stop()
        internalAudioSender.stop()
        stopStreamService()
        super.onDestroy()
    }

    private fun openTetheringSettings() {
        val intent = Intent(Intent.ACTION_MAIN).apply {
            setClassName("com.android.settings", "com.android.settings.TetherSettings")
        }
        runCatching { startActivity(intent) }.onFailure {
            runCatching { startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS)) }
        }
    }

    private fun openExternalUrl(url: String) {
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    }

    private fun startStreamService(label: String, mediaProjection: Boolean = false) {
        val intent = Intent(this, RelayForegroundService::class.java).apply {
            putExtra(RelayForegroundService.EXTRA_TITLE, label)
            putExtra(RelayForegroundService.EXTRA_MEDIA_PROJECTION, mediaProjection)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
    }

    private fun stopStreamService() {
        val intent = Intent(this, RelayForegroundService::class.java).apply {
            action = RelayForegroundService.ACTION_STOP
        }
        runCatching { startService(intent) }
    }
}

@Composable
private fun ConnectScreen(
    client: RelayClient,
    micSender: MicSender,
    internalAudioSender: InternalAudioSender,
    mdns: MdnsBrowser,
    modifier: Modifier,
    onServiceStart: (String) -> Unit,
    onServiceStop: () -> Unit,
    onOpenTethering: () -> Unit,
    onToggleMic: (String) -> Unit,
    onToggleInternalAudio: (String) -> Unit,
    initialMicHost: String = "",
) {
    val snap by client.state.collectAsState()
    val micSnap by micSender.state.collectAsState()
    val internalSnap by internalAudioSender.state.collectAsState()
    val servers by mdns.servers.collectAsState()
    val micReceivers by mdns.micReceivers.collectAsState()
    val cs = MaterialTheme.colorScheme

    var host by remember { mutableStateOf(initialMicHost) }
    LaunchedEffect(initialMicHost) {
        if (initialMicHost.isNotBlank()) host = initialMicHost
    }
    var port by remember { mutableStateOf(ProtocolConstants.DEFAULT_CONTROL_PORT.toString()) }
    var pin by remember { mutableStateOf("") }
    var preset by remember { mutableStateOf(LatencyPreset.BALANCED) }
    var volume by remember { mutableFloatStateOf(1f) }
    var muted by remember { mutableStateOf(false) }
    var autoRefresh by remember { mutableStateOf(true) }
    var activeMode by remember { mutableIntStateOf(0) } // 0 = Listen, 1 = Mic, 2 = Send Audio
    val usbInfo = remember { detectUsbTetherInterface() }
    val usbPeers = remember { detectUsbTetherPeers() }

    LaunchedEffect(autoRefresh, snap.connected) {
        while (autoRefresh && !snap.connected) {
            delay(10_000)
            // Keep existing discovered PCs visible instead of clearing & blinking every 10s.
            mdns.keepAliveScan()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text("RustyRelay", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = cs.onBackground)
                Text(snap.status, fontSize = 13.sp, color = if (snap.connected) RrLive else cs.onSurfaceVariant)
            }
            Text("v0.2.1", fontSize = 12.sp, color = cs.onSurfaceVariant, fontFamily = FontFamily.Monospace)
        }

        if (snap.error != null) {
            Card(
                colors = CardDefaults.cardColors(containerColor = cs.surface),
                border = BorderStroke(1.dp, RrDanger),
                shape = RoundedCornerShape(10.dp),
            ) {
                Text(snap.error ?: "", color = RrDanger, fontSize = 12.sp, modifier = Modifier.padding(12.dp))
            }
        }

        // Clean 3-mode selector so Listen, Mic, and Send Audio don't crowd one long screen.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf("Listen", "Mic → PC", "Audio → PC").forEachIndexed { idx, label ->
                FilterChip(
                    selected = activeMode == idx,
                    onClick = { activeMode = idx },
                    label = { Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        if (activeMode == 0) {
        // Discovered PCs — ONE TAP CONNECTS!
        Card(
            colors = CardDefaults.cardColors(containerColor = cs.surface),
            border = BorderStroke(1.dp, cs.outline),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Discovered PCs", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = cs.onSurface)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        FilterChip(
                            selected = autoRefresh,
                            onClick = { autoRefresh = !autoRefresh },
                            label = { Text(if (autoRefresh) "Auto" else "Manual", fontSize = 11.sp) },
                        )
                        OutlinedButton(onClick = { mdns.refresh() }) {
                            Text("Refresh", fontSize = 12.sp)
                        }
                    }
                }
                if (servers.isEmpty()) {
                    Text("Listening for RustyRelay PCs on Wi-Fi / USB...", fontSize = 12.sp, color = cs.onSurfaceVariant)
                } else {
                    servers.forEach { srv ->
                        val isConnectedHere = snap.connected && host == srv.host && port == srv.controlPort.toString()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(cs.background, RoundedCornerShape(8.dp))
                                .clickable {
                                    host = srv.host
                                    port = srv.controlPort.toString()
                                    if (!isConnectedHere && (!srv.pinRequired || pin.isNotBlank())) {
                                        client.start(srv.host, srv.controlPort, pin.ifBlank { null }, preset)
                                        onServiceStart("Receiving from ${srv.name}")
                                    }
                                }
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                val tag = classifyTransport(srv.host)
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (isConnectedHere) {
                                        Canvas(modifier = Modifier.size(8.dp)) {
                                            drawCircle(color = RrLive)
                                        }
                                    }
                                    Text("${srv.name} · $tag", fontWeight = FontWeight.SemiBold, color = cs.onSurface)
                                }
                                Text(
                                    "${srv.host}:${srv.controlPort}${if (srv.pinRequired) " · PIN" else ""}",
                                    fontSize = 11.sp,
                                    color = cs.onSurfaceVariant,
                                    fontFamily = FontFamily.Monospace,
                                )
                            }
                            Text(
                                when {
                                    isConnectedHere -> "CONNECTED"
                                    srv.pinRequired && pin.isBlank() -> "Enter PIN"
                                    else -> "Connect"
                                },
                                color = if (isConnectedHere) RrLive else cs.primary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                            )
                        }
                    }
                }
            }
        }

        // Manual Connect + LIVE Buffer Preset
        Card(
            colors = CardDefaults.cardColors(containerColor = cs.surface),
            border = BorderStroke(1.dp, cs.outline),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Direct Address", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = cs.onSurface)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = host,
                        onValueChange = { host = it },
                        label = { Text("IP") },
                        singleLine = true,
                        enabled = !snap.connected,
                        modifier = Modifier.weight(1.8f),
                    )
                    OutlinedTextField(
                        value = port,
                        onValueChange = { port = it },
                        label = { Text("Port") },
                        singleLine = true,
                        enabled = !snap.connected,
                        modifier = Modifier.weight(1f),
                    )
                }
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it },
                    label = { Text("Pairing PIN (optional)") },
                    singleLine = true,
                    enabled = !snap.connected,
                    modifier = Modifier.fillMaxWidth(),
                )

                Text(
                    "Buffer Preset (adjustable live while connected)",
                    fontSize = 12.sp,
                    color = cs.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LatencyPreset.values().forEach { item ->
                        FilterChip(
                            selected = preset == item,
                            onClick = {
                                preset = item
                                client.setLatencyPreset(item)
                            },
                            label = {
                                Text(
                                    when (item) {
                                        LatencyPreset.ULTRA_LOW -> "Ultra"
                                        LatencyPreset.BALANCED -> "Balanced"
                                        LatencyPreset.STABLE -> "Stable"
                                    },
                                    fontSize = 12.sp,
                                )
                            },
                        )
                    }
                }

                Spacer(Modifier.height(2.dp))
                Button(
                    onClick = {
                        if (snap.connected) {
                            client.stop()
                            onServiceStop()
                        } else {
                            val p = port.toIntOrNull() ?: ProtocolConstants.DEFAULT_CONTROL_PORT
                            val h = host.trim()
                            if (h.isNotEmpty()) {
                                client.start(h, p, pin.ifBlank { null }, preset)
                                onServiceStart("Receiving from $h")
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (snap.connected) RrDanger else cs.primary,
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                ) {
                    Text(
                        if (snap.connected) "Disconnect" else "Connect",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        // Live Latency Graph + Volume / Stats
        Card(
            colors = CardDefaults.cardColors(containerColor = cs.surface),
            border = BorderStroke(1.dp, cs.outline),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Latency Graph", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = cs.onSurface)
                    Text(
                        "${snap.jitter.estimatedLatencyMs.toInt()} ms",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        color = cs.primary,
                    )
                }
                LatencySparkline(
                    points = snap.latencyHistory,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .background(cs.background, RoundedCornerShape(8.dp))
                        .padding(6.dp),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Volume ${(volume * 100).toInt()}%", fontSize = 13.sp, color = cs.onSurface)
                    OutlinedButton(onClick = {
                        muted = !muted
                        client.setMuted(muted)
                    }) {
                        Text(if (muted) "Unmute" else "Mute")
                    }
                }
                Slider(
                    value = volume,
                    onValueChange = {
                        volume = it
                        client.setVolume(it)
                    },
                    colors = SliderDefaults.colors(thumbColor = cs.primary, activeTrackColor = cs.primary),
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    StatBlock("Bitrate", "${snap.bitrateKbps} kbps")
                    StatBlock("Loss", "%.1f%%".format(snap.jitter.lossPercent))
                    StatBlock("Packets", "${snap.jitter.received}")
                }
            }
        }

        // USB Tethering Card (ultra-low-latency wired mode)
        Card(
            colors = CardDefaults.cardColors(containerColor = cs.surface),
            border = BorderStroke(1.dp, cs.outline),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().animateContentSize(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("USB Tethering (Lowest Latency)", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = cs.onSurface)
                Text(
                    if (usbInfo != null) "USB tether active: $usbInfo\nType the PC's USB IP shown under 'This PC · USB' on the desktop app."
                    else "Connect your phone via USB cable and enable USB Tethering to eliminate Wi-Fi jitter.",
                    fontSize = 12.sp,
                    color = if (usbInfo != null) RrLive else cs.onSurfaceVariant,
                )
                usbPeers.forEach { pcIp ->
                    Button(
                        onClick = {
                            host = pcIp
                            port = ProtocolConstants.DEFAULT_CONTROL_PORT.toString()
                            client.start(pcIp, ProtocolConstants.DEFAULT_CONTROL_PORT, pin.ifBlank { null }, preset)
                            onServiceStart("USB · $pcIp")
                        },
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Connect PC via USB ($pcIp)")
                    }
                }
                OutlinedButton(onClick = onOpenTethering, modifier = Modifier.fillMaxWidth()) {
                    Text("Open USB Tethering Settings")
                }
            }
        }
        } // end activeMode == 0 (Listen)

        if (activeMode == 1) {
        // Discovered PCs for Phone Mic -> PC (one tap starts streaming mic!)
        val micTargets = remember(micReceivers, servers) {
            val seen = HashSet<String>()
            buildList {
                micReceivers.forEach { if (seen.add(it.host)) add(it to true) }
                servers.forEach { if (seen.add(it.host)) add(it to false) }
            }
        }
        Card(
            colors = CardDefaults.cardColors(containerColor = cs.surface),
            border = BorderStroke(1.dp, cs.outline),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Discovered PCs", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = cs.onSurface)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        FilterChip(
                            selected = autoRefresh,
                            onClick = { autoRefresh = !autoRefresh },
                            label = { Text(if (autoRefresh) "Auto" else "Manual", fontSize = 11.sp) },
                        )
                        OutlinedButton(onClick = { mdns.refresh() }) {
                            Text("Refresh", fontSize = 12.sp)
                        }
                    }
                }
                if (micTargets.isEmpty()) {
                    Text(
                        "No PC found yet. On PC open Receive Audio / Mic → click Start Receiving, or tap Refresh.",
                        fontSize = 12.sp,
                        color = cs.onSurfaceVariant,
                    )
                } else {
                    micTargets.forEach { (rx, isReceiver) ->
                        val tag = classifyTransport(rx.host)
                        val isLiveHere = micSnap.streaming && host == rx.host
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(cs.background, RoundedCornerShape(8.dp))
                                .border(
                                    width = 1.dp,
                                    color = if (isLiveHere) RrLive else cs.outline,
                                    shape = RoundedCornerShape(8.dp),
                                )
                                .clickable {
                                    host = rx.host
                                    onToggleMic(rx.host)
                                }
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (isLiveHere) {
                                        Canvas(modifier = Modifier.size(8.dp)) {
                                            drawCircle(color = RrLive)
                                        }
                                    }
                                    Text("${rx.name} · $tag", fontWeight = FontWeight.SemiBold, color = cs.onSurface)
                                }
                                Text(
                                    "${rx.host}:59100${if (isReceiver) " · Ready" else " · Tap to stream"}",
                                    fontSize = 11.sp,
                                    color = cs.onSurfaceVariant,
                                    fontFamily = FontFamily.Monospace,
                                )
                            }
                            Text(
                                if (isLiveHere) "LIVE" else "Stream Mic",
                                color = if (isLiveHere) RrLive else cs.primary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                            )
                        }
                    }
                }
            }
        }

        // Wireless Phone Microphone -> PC Receiver
        Card(
            colors = CardDefaults.cardColors(containerColor = cs.surface),
            border = BorderStroke(1.dp, cs.outline),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().animateContentSize(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Wireless Microphone (Phone → PC)", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = cs.onSurface)
                Text(
                    if (micSnap.streaming) "${micSnap.status} (${micSnap.packetsSent} pkts)"
                    else micSnap.error ?: "Tap a PC above, scan the PC's Mic QR, or enter an IP below.",
                    fontSize = 12.sp,
                    color = when {
                        micSnap.streaming -> RrLive
                        micSnap.error != null -> RrDanger
                        else -> cs.onSurfaceVariant
                    },
                )
                OutlinedTextField(
                    value = host,
                    onValueChange = { host = it },
                    label = { Text("PC IP Address") },
                    singleLine = true,
                    enabled = !micSnap.streaming,
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = { onToggleMic(host) },
                    enabled = micSnap.streaming || host.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (micSnap.streaming) RrDanger else cs.primary,
                    ),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (micSnap.streaming) "Stop Mic Stream" else "Send Phone Mic to PC")
                }
            }
        }
        } // end activeMode == 1 (Mic)

        if (activeMode == 2) {
        // Discovered PCs for Phone Internal Audio -> PC (one tap starts streaming audio!)
        val audioTargets = remember(micReceivers, servers) {
            val seen = HashSet<String>()
            buildList {
                micReceivers.forEach { if (seen.add(it.host)) add(it to true) }
                servers.forEach { if (seen.add(it.host)) add(it to false) }
            }
        }
        Card(
            colors = CardDefaults.cardColors(containerColor = cs.surface),
            border = BorderStroke(1.dp, cs.outline),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Discovered PCs", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = cs.onSurface)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        FilterChip(
                            selected = autoRefresh,
                            onClick = { autoRefresh = !autoRefresh },
                            label = { Text(if (autoRefresh) "Auto" else "Manual", fontSize = 11.sp) },
                        )
                        OutlinedButton(onClick = { mdns.refresh() }) {
                            Text("Refresh", fontSize = 12.sp)
                        }
                    }
                }
                if (audioTargets.isEmpty()) {
                    Text(
                        "No PC found yet. On PC open Receive Audio / Mic → click Start Receiving, or tap Refresh.",
                        fontSize = 12.sp,
                        color = cs.onSurfaceVariant,
                    )
                } else {
                    audioTargets.forEach { (rx, isReceiver) ->
                        val tag = classifyTransport(rx.host)
                        val isLiveHere = internalSnap.streaming && host == rx.host
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(cs.background, RoundedCornerShape(8.dp))
                                .border(
                                    width = 1.dp,
                                    color = if (isLiveHere) RrLive else cs.outline,
                                    shape = RoundedCornerShape(8.dp),
                                )
                                .clickable {
                                    host = rx.host
                                    onToggleInternalAudio(rx.host)
                                }
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (isLiveHere) {
                                        Canvas(modifier = Modifier.size(8.dp)) {
                                            drawCircle(color = RrLive)
                                        }
                                    }
                                    Text("${rx.name} · $tag", fontWeight = FontWeight.SemiBold, color = cs.onSurface)
                                }
                                Text(
                                    "${rx.host}:59100${if (isReceiver) " · Ready" else " · Tap to stream"}",
                                    fontSize = 11.sp,
                                    color = cs.onSurfaceVariant,
                                    fontFamily = FontFamily.Monospace,
                                )
                            }
                            Text(
                                if (isLiveHere) "LIVE" else "Send Audio",
                                color = if (isLiveHere) RrLive else cs.primary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                            )
                        }
                    }
                }
            }
        }

        // Send Phone Internal Audio -> PC Receiver (Issue #1: AudioPlaybackCapture API)
        Card(
            colors = CardDefaults.cardColors(containerColor = cs.surface),
            border = BorderStroke(1.dp, cs.outline),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().animateContentSize(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Send Phone Audio to PC", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = cs.onSurface)
                Text(
                    when {
                        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ->
                            "Requires Android 10 or newer (AudioPlaybackCapture API)."
                        internalSnap.streaming ->
                            "${internalSnap.status} (${internalSnap.packetsSent} pkts)"
                        internalSnap.error != null ->
                            internalSnap.error!!
                        else ->
                            "Tap a PC above or enter its IP below to stream music, videos, and games to PC speakers (UDP 59100)."
                    },
                    fontSize = 12.sp,
                    color = when {
                        internalSnap.reconnecting -> cs.primary
                        internalSnap.streaming -> RrLive
                        internalSnap.error != null -> RrDanger
                        else -> cs.onSurfaceVariant
                    },
                )
                OutlinedTextField(
                    value = host,
                    onValueChange = { host = it },
                    label = { Text("PC IP Address") },
                    singleLine = true,
                    enabled = !internalSnap.streaming,
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = { onToggleInternalAudio(host) },
                    enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && (internalSnap.streaming || host.isNotBlank()),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (internalSnap.streaming) RrDanger else cs.primary,
                    ),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (internalSnap.streaming) "Stop Phone Audio" else "Send Phone Audio to PC")
                }
            }
        }
        } // end activeMode == 2 (Send Audio)

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Text("Made by Sujal🌸", fontSize = 11.sp, color = cs.onSurfaceVariant)
        }
    }
}

@Composable
private fun SettingsScreen(
    deviceName: String,
    themeMode: AppThemeMode,
    sampleRate: Int,
    channels: Int,
    bitrateKbps: Int,
    modifier: Modifier,
    onDeviceNameChange: (String) -> Unit,
    onThemeChange: (AppThemeMode) -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val defaultModel = remember { "${Build.MANUFACTURER} ${Build.MODEL}".trim().ifEmpty { "Android" } }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Settings", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = cs.onBackground)
        Text("Appearance, device identity, bandwidth, and app info.", fontSize = 12.sp, color = cs.onSurfaceVariant)

        Card(
            colors = CardDefaults.cardColors(containerColor = cs.surface),
            border = BorderStroke(1.dp, cs.outline),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Device Name", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = cs.onSurface)
                Text("Shown on the PC app when this phone pairs.", fontSize = 12.sp, color = cs.onSurfaceVariant)
                OutlinedTextField(
                    value = deviceName,
                    onValueChange = onDeviceNameChange,
                    placeholder = { Text(defaultModel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = cs.surface),
            border = BorderStroke(1.dp, cs.outline),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Theme", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = cs.onSurface)
                Text("60/30/10 studio neutral palette with warm Rust accent.", fontSize = 12.sp, color = cs.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppThemeMode.values().forEach { m ->
                        FilterChip(
                            selected = themeMode == m,
                            onClick = { onThemeChange(m) },
                            label = { Text(m.label) },
                        )
                    }
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = cs.surface),
            border = BorderStroke(1.dp, cs.outline),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Audio Quality & Bandwidth", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = cs.onSurface)
                Text(
                    "Active stream: ${sampleRate / 1000} kHz · ${if (channels == 1) "Mono" else "Stereo"} · $bitrateKbps kbps",
                    fontSize = 12.sp,
                    color = cs.onSurface,
                    fontFamily = FontFamily.Monospace,
                )
                Text(
                    "Change Audio quality on the PC Send tab (Studio ~1.5 Mbps, Balanced ~768 kbps, or Data Saver ~384 kbps).",
                    fontSize = 12.sp,
                    color = cs.onSurfaceVariant,
                )
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = cs.surface),
            border = BorderStroke(1.dp, cs.outline),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Network Ports", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = cs.onSurface)
                Text(
                    "Audio UDP: 59100 · Control TCP: 59101 · Browser: 8080",
                    fontSize = 12.sp,
                    color = cs.onSurfaceVariant,
                    fontFamily = FontFamily.Monospace,
                )
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = cs.surface),
            border = BorderStroke(1.dp, cs.outline),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            var updateMsg by remember { mutableStateOf<String?>(null) }
            var checking by remember { mutableStateOf(false) }
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text("Updates", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = cs.onSurface)
                        Text("Current version: v0.2.1", fontSize = 12.sp, color = cs.onSurfaceVariant)
                    }
                    OutlinedButton(
                        enabled = !checking,
                        onClick = {
                            checking = true
                            updateMsg = "Checking GitHub releases..."
                            checkGithubUpdate("0.2.1") { result, _ ->
                                updateMsg = result
                                checking = false
                            }
                        },
                    ) {
                        Text(if (checking) "Checking..." else "Check now")
                    }
                }
                if (updateMsg != null) {
                    Text(updateMsg ?: "", fontSize = 12.sp, color = cs.onSurfaceVariant)
                }
            }
        }

        // Visual Guide (How to Use) — embedded tutorial cards for all modes
        var guideIndex by remember { mutableIntStateOf(0) }
        val guideRes = when (guideIndex) {
            0 -> R.drawable.tutorial_pc_to_phone
            1 -> R.drawable.tutorial_phone_mic
            else -> R.drawable.tutorial_phone_audio
        }
        Card(
            colors = CardDefaults.cardColors(containerColor = cs.surface),
            border = BorderStroke(1.dp, cs.outline),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Visual Guide (How to Use)", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = cs.onSurface)
                Text(
                    "Step-by-step setup for PC, Browser, Phone Mic, and Phone Audio.",
                    fontSize = 12.sp,
                    color = cs.onSurfaceVariant,
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("PC→Phone", "Phone Mic", "Phone Audio").forEachIndexed { idx, label ->
                        FilterChip(
                            selected = guideIndex == idx,
                            onClick = { guideIndex = idx },
                            label = { Text(label, fontSize = 11.sp) },
                        )
                    }
                }
                Image(
                    painter = painterResource(id = guideRes),
                    contentDescription = "RustyRelay visual tutorial",
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(960f / 540f)
                        .clip(RoundedCornerShape(8.dp)),
                )
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = cs.surface),
            border = BorderStroke(1.dp, cs.outline),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("About RustyRelay", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = cs.onSurface)
                Text("Version 0.2.1 · Clean-room Rust audio streaming by Sujalx7", fontSize = 12.sp, color = cs.onSurfaceVariant)
                Text(
                    "https://github.com/Sujalx77",
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    color = cs.primary,
                    textDecoration = TextDecoration.Underline,
                    modifier = Modifier.clickable { onOpenUrl("https://github.com/Sujalx77") },
                )
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Text("Made by Sujal🌸", fontSize = 11.sp, color = cs.onSurfaceVariant)
        }
    }
}

@Composable
private fun LatencySparkline(points: List<Float>, modifier: Modifier) {
    val lineColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outline
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        drawLine(gridColor, Offset(0f, h * 0.5f), Offset(w, h * 0.5f), strokeWidth = 1f)
        if (points.size < 2) return@Canvas
        val maxVal = (points.maxOrNull() ?: 60f).coerceAtLeast(40f)
        val stepX = w / (points.size - 1).coerceAtLeast(1)
        val path = Path()
        points.forEachIndexed { idx, value ->
            val x = idx * stepX
            val y = h - ((value / maxVal).coerceIn(0f, 1f) * h)
            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path = path, color = lineColor, style = Stroke(width = 3f))
    }
}

@Composable
private fun SplashScreen(onFinished: () -> Unit) {
    val progress = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        progress.animateTo(1f, animationSpec = tween(1500, easing = FastOutSlowInEasing))
        onFinished()
    }

    val t = progress.value
    val traceP = (t / 0.58f).coerceIn(0f, 1f)
    val logoAlpha = ((t - 0.25f) / 0.40f).coerceIn(0f, 1f)
    val textAlpha = ((t - 0.42f) / 0.35f).coerceIn(0f, 1f)
    val exitFade = if (t > 0.85f) (1f - (t - 0.85f) / 0.15f).coerceIn(0f, 1f) else 1f
    val glowFade = (1f - ((t - 0.55f) / 0.35f).coerceIn(0f, 1f)) * exitFade

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(androidx.compose.ui.graphics.Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier.size(124.dp),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_launcher_rustyrelay),
                    contentDescription = "RustyRelay Logo",
                    modifier = Modifier
                        .size(116.dp)
                        .alpha(logoAlpha * exitFade),
                )
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val corner = androidx.compose.ui.geometry.CornerRadius(28.dp.toPx(), 28.dp.toPx())
                    val fullPath = Path().apply {
                        addRoundRect(
                            androidx.compose.ui.geometry.RoundRect(
                                left = 2.dp.toPx(),
                                top = 2.dp.toPx(),
                                right = size.width - 2.dp.toPx(),
                                bottom = size.height - 2.dp.toPx(),
                                cornerRadius = corner,
                            )
                        )
                    }
                    val pm = androidx.compose.ui.graphics.PathMeasure()
                    pm.setPath(fullPath, false)
                    val seg = Path()
                    pm.getSegment(0f, pm.length * traceP, seg, true)
                    if (glowFade > 0.01f) {
                        drawPath(
                            path = seg,
                            color = androidx.compose.ui.graphics.Color(0xFFEA7128).copy(alpha = 0.30f * glowFade),
                            style = Stroke(width = 6.dp.toPx()),
                        )
                        drawPath(
                            path = seg,
                            color = androidx.compose.ui.graphics.Color(0xFFFFB86C).copy(alpha = glowFade),
                            style = Stroke(width = 2.dp.toPx()),
                        )
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            Text(
                "RUSTYRELAY",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp,
                color = androidx.compose.ui.graphics.Color.White.copy(alpha = textAlpha * exitFade),
            )
        }
    }
}

@Composable
private fun StatBlock(label: String, value: String) {
    val cs = MaterialTheme.colorScheme
    Column {
        Text(value, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, color = cs.onSurface)
        Text(label, fontSize = 11.sp, color = cs.onSurfaceVariant)
    }
}
