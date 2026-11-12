package `in`.jioremote.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.jioremote.core.ConnectionStatus
import `in`.jioremote.core.DiscoveredDevice
import `in`.jioremote.core.Endpoint
import `in`.jioremote.core.Phase
import `in`.jioremote.core.SavedDevice
import `in`.jioremote.core.TvApp

/* ------------------------------------------------------------------------------------------ */
/* Bottom-sheet shell                                                                         */
/* ------------------------------------------------------------------------------------------ */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JioBottomSheet(
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = LocalRemotePalette.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = palette.sheet,
        contentColor = palette.content,
        scrimColor = Color.Black.copy(alpha = if (palette.dark) 0.58f else 0.32f),
        dragHandle = { BottomSheetDefaults.DragHandle(color = palette.outline) },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 22.dp)
                .padding(bottom = 22.dp),
            content = content,
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = LocalRemotePalette.current.contentMuted,
        modifier = Modifier.padding(bottom = 8.dp),
    )
}

@Composable
private fun SheetTitle(title: String, subtitle: String) {
    val palette = LocalRemotePalette.current
    Text(title, style = MaterialTheme.typography.headlineSmall, color = palette.content)
    Text(
        subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = palette.contentMuted,
        modifier = Modifier.padding(top = 2.dp),
    )
    Spacer(Modifier.height(18.dp))
}

/* ------------------------------------------------------------------------------------------ */
/* Settings                                                                                   */
/* ------------------------------------------------------------------------------------------ */

@Composable
fun SettingsSheet(
    ui: RemoteUiState,
    status: ConnectionStatus,
    model: RemoteViewModel,
    close: () -> Unit,
) {
    val palette = LocalRemotePalette.current
    val connected = status.phase == Phase.CONNECTED
    val reconnecting = status.phase == Phase.RECONNECTING
    val activeName = ui.devices.firstOrNull { it.endpoint == status.endpoint }?.name
        ?: status.deviceName ?: "Set-top box"
    val phaseLabel = when (status.phase) {
        Phase.CONNECTED -> "Live"
        Phase.CONNECTING -> "Connecting"
        Phase.RECONNECTING -> "Reconnecting"
        Phase.ERROR -> "Offline"
        Phase.DISCONNECTED -> "Offline"
    }
    val phaseColor = when (status.phase) {
        Phase.CONNECTED -> palette.accent
        Phase.CONNECTING, Phase.RECONNECTING -> palette.warning
        Phase.ERROR -> palette.danger
        Phase.DISCONNECTED -> palette.contentMuted
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 620.dp)
            .verticalScroll(rememberScrollState())
            .padding(bottom = 4.dp),
    ) {
        SheetTitle("Settings", "Connection and appearance")
        SectionLabel("Appearance")
        AppearanceToggle(ui.theme, model::setTheme)
        Spacer(Modifier.height(20.dp))
        SectionLabel("Connection")
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = palette.surfaceHigh,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(palette.accentContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Tv, contentDescription = null, tint = palette.accentContent, modifier = Modifier.size(22.dp))
                }
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(activeName, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${ui.host}:${ui.port}",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.contentMuted,
                    )
                }
                StatusDot(
                    color = phaseColor,
                    pulsing = status.phase == Phase.CONNECTING || reconnecting,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    phaseLabel,
                    fontSize = 11.sp,
                    color = phaseColor,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        SectionLabel("Connection diagnostics")
        Text(
            status.message,
            style = MaterialTheme.typography.bodySmall,
            color = palette.contentMuted,
            modifier = Modifier.padding(bottom = 10.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = ui.host,
                onValueChange = model::editHost,
                label = { Text("STB IP address") },
                singleLine = true,
                enabled = !ui.busy,
                modifier = Modifier.weight(1.75f),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
            OutlinedTextField(
                value = ui.port,
                onValueChange = model::editPort,
                label = { Text("ADB port") },
                singleLine = true,
                enabled = !ui.busy,
                modifier = Modifier.weight(1f),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = model::checkTcp, enabled = !ui.busy, modifier = Modifier.weight(1f)) {
                Text("Check TCP")
            }
            OutlinedButton(onClick = model::reconnectNow, enabled = !ui.busy && !reconnecting, modifier = Modifier.weight(1f)) {
                Text("Reconnect")
            }
        }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(
            onClick = model::disconnect,
            enabled = !ui.busy && connected,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Disconnect")
        }
        if (ui.diagnostic.isNotBlank()) {
            Text(
                ui.diagnostic,
                style = MaterialTheme.typography.bodySmall,
                color = palette.contentMuted,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
        Text(
            "Approve JioRemote@Android on the TV. TCP reachability alone does not confirm ADB authorization.",
            style = MaterialTheme.typography.bodySmall,
            color = palette.contentMuted,
            modifier = Modifier.padding(top = 10.dp),
        )
        Spacer(Modifier.height(6.dp))
        TextButton(onClick = close, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text("Done", fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun AppearanceToggle(theme: String, onSelect: (String) -> Unit) {
    val palette = LocalRemotePalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(palette.surface)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        listOf("Dark", "Light").forEach { option ->
            val isSelected = theme == option
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (isSelected) palette.surfaceHigh else Color.Transparent)
                    .selectable(selected = isSelected, role = Role.RadioButton) { onSelect(option) }
                    .semantics { selected = isSelected },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    option,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (isSelected) palette.content else palette.contentMuted,
                )
            }
        }
    }
}

/* ------------------------------------------------------------------------------------------ */
/* Devices                                                                                    */
/* ------------------------------------------------------------------------------------------ */

@Composable
fun DevicesSheet(
    ui: RemoteUiState,
    status: ConnectionStatus,
    model: RemoteViewModel,
    onConnectByIp: () -> Unit,
    onClose: () -> Unit,
) {
    val palette = LocalRemotePalette.current
    var showProbeDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<SavedDevice?>(null) }
    var forgetTarget by remember { mutableStateOf<SavedDevice?>(null) }
    var renameValue by remember { mutableStateOf("") }
    val savedEndpoints = ui.devices.map { it.endpoint }.toSet()
    val discovered = ui.discovered.filterNot { it.endpoint in savedEndpoints }
    val alreadySaved = ui.discovered.count { it.endpoint in savedEndpoints }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 620.dp)
            .verticalScroll(rememberScrollState()),
    ) {
    SheetTitle("Your devices", "ADB over your phone's Wi-Fi hotspot")
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            ui.scanMessage.ifBlank { "Passive mDNS discovery. Nothing scans in the background." },
            style = MaterialTheme.typography.bodySmall,
            color = palette.contentMuted,
            modifier = Modifier.weight(1f),
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        OutlinedButton(onClick = model::scanDevices, enabled = !ui.scanning) {
            Icon(
                Icons.Rounded.Refresh,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text("Scan Again")
        }
    }
    if (ui.scanning) {
        LinearProgressIndicator(
            Modifier.fillMaxWidth().padding(top = 10.dp),
            color = palette.accent,
        )
    }
    Spacer(Modifier.height(16.dp))

    if (discovered.isNotEmpty()) {
        SectionLabel("Discovered")
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            discovered.forEach { device ->
                DiscoveredDeviceRow(
                    device = device,
                    enabled = !ui.busy,
                    onClick = {
                        model.selectDiscovered(device)
                        onClose()
                    },
                )
            }
        }
        Spacer(Modifier.height(16.dp))
    } else if (!ui.scanning && ui.discovered.isEmpty()) {
        Text(
            "No reachable ADB endpoint is listed yet.",
            style = MaterialTheme.typography.bodySmall,
            color = palette.contentMuted,
        )
        val subnet = ui.subnetHint
        if (subnet != null) {
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { showProbeDialog = true },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Probe $subnet")
            }
            Text(
                "Opt-in: TCP 5555 on up to 254 private addresses. It runs once, only when you confirm.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.contentMuted,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
        Spacer(Modifier.height(16.dp))
    }
    if (!ui.scanning && alreadySaved > 0) {
        Text(
            "$alreadySaved discovered endpoint(s) already in Saved.",
            style = MaterialTheme.typography.bodySmall,
            color = palette.contentMuted,
            modifier = Modifier.padding(bottom = 16.dp),
        )
    }

    SectionLabel("Saved")
    if (ui.devices.isEmpty()) {
        Text(
            "No saved devices yet. Connect by IP address or choose a discovered device.",
            style = MaterialTheme.typography.bodySmall,
            color = palette.contentMuted,
            modifier = Modifier.padding(bottom = 12.dp),
        )
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ui.devices.forEach { device ->
                SavedDeviceRow(
                    device = device,
                    status = status,
                    enabled = !ui.busy,
                    onClick = {
                        model.selectDevice(device)
                        onClose()
                    },
                    onRename = {
                        renameTarget = device
                        renameValue = device.name
                    },
                    onForget = { forgetTarget = device },
                )
            }
        }
        Spacer(Modifier.height(16.dp))
    }

    OutlinedButton(onClick = onConnectByIp, modifier = Modifier.fillMaxWidth()) {
        Text("Connect by IP address")
    }
    Text(
        "A discovered endpoint is TCP-verified. ADB authorization is confirmed only by a successful handshake when you connect.",
        style = MaterialTheme.typography.bodySmall,
        color = palette.contentMuted,
        modifier = Modifier.padding(top = 10.dp),
    )

    val subnet = ui.subnetHint
    if (showProbeDialog && subnet != null) {
        AlertDialog(
            onDismissRequest = { showProbeDialog = false },
            containerColor = palette.sheet,
            title = { Text("Probe $subnet?", color = palette.content) },
            text = {
                Text(
                    "Jio Remote will test TCP port 5555 on up to 254 addresses in $subnet. " +
                        "Only endpoints that answer are listed; authorization is checked separately when you connect. " +
                        "This is a one-time user action and never runs in the background.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.contentMuted,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showProbeDialog = false
                        model.probeHotspot()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accentContainer,
                        contentColor = palette.accentContent,
                    ),
                ) {
                    Text("Probe")
                }
            },
            dismissButton = {
                TextButton(onClick = { showProbeDialog = false }) {
                    Text("Cancel", color = palette.contentMuted)
                }
            },
        )
    }

    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            containerColor = palette.sheet,
            title = { Text("Rename device", color = palette.content) },
            text = {
                OutlinedTextField(
                    value = renameValue,
                    onValueChange = { renameValue = it.take(SavedDevice.MAX_NAME_LENGTH) },
                    label = { Text("Device name") },
                    singleLine = true,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        renameTarget = null
                        model.renameDevice(target, renameValue)
                    },
                    enabled = renameValue.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accentContainer,
                        contentColor = palette.accentContent,
                    ),
                ) {
                    Text("Rename")
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text("Cancel", color = palette.contentMuted)
                }
            },
        )
    }

    forgetTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { forgetTarget = null },
            containerColor = palette.sheet,
            title = { Text("Forget ${target.name}?", color = palette.content) },
            text = {
                Text(
                    "This removes ${target.endpoint} from your saved devices. The ADB identity stays on this phone.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.contentMuted,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        forgetTarget = null
                        model.forgetDevice(target)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.danger.copy(alpha = 0.9f),
                        contentColor = Color.White,
                    ),
                ) {
                    Text("Forget")
                }
            },
            dismissButton = {
                TextButton(onClick = { forgetTarget = null }) {
                    Text("Cancel", color = palette.contentMuted)
                }
            },
        )
    }
    }
}

@Composable
private fun DeviceIcon(active: Boolean) {
    val palette = LocalRemotePalette.current
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (active) palette.accentContainer else palette.surface),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Rounded.Tv,
            contentDescription = null,
            tint = if (active) palette.accentContent else palette.contentMuted,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun DiscoveredDeviceRow(
    device: DiscoveredDevice,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val palette = LocalRemotePalette.current
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(20.dp),
        color = palette.surfaceHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DeviceIcon(active = false)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(device.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${device.endpoint} · ${device.source.label}",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.contentMuted,
                    maxLines = 1,
                )
                Text(
                    device.detail.ifBlank { "TCP reachable · authorization checked on connect" },
                    fontSize = 11.sp,
                    color = palette.contentMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text("Connect", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = palette.accent)
        }
    }
}

@Composable
private fun SavedDeviceRow(
    device: SavedDevice,
    status: ConnectionStatus,
    enabled: Boolean,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onForget: () -> Unit,
) {
    val palette = LocalRemotePalette.current
    val active = status.endpoint == device.endpoint
    val connected = active && status.phase == Phase.CONNECTED
    val statusText = if (!active) {
        "saved · tap to reconnect"
    } else {
        when (status.phase) {
            Phase.CONNECTED -> "Connected"
            Phase.CONNECTING -> "Connecting…"
            Phase.RECONNECTING -> "Reconnecting…"
            Phase.ERROR -> "Connection problem · tap to reconnect"
            Phase.DISCONNECTED -> "Not connected · tap to reconnect"
        }
    }
    val statusColor = if (!active) {
        palette.contentMuted
    } else {
        when (status.phase) {
            Phase.CONNECTED -> palette.accent
            Phase.CONNECTING, Phase.RECONNECTING -> palette.warning
            Phase.ERROR -> palette.danger
            Phase.DISCONNECTED -> palette.contentMuted
        }
    }
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(20.dp),
        color = palette.surfaceHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.fillMaxWidth().padding(start = 14.dp, top = 10.dp, end = 8.dp, bottom = 2.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DeviceIcon(active = connected)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(
                        device.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        device.endpoint.toString(),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.contentMuted,
                        maxLines = 1,
                    )
                    Text(
                        "${device.source.label} · ADB · $statusText",
                        fontSize = 11.sp,
                        color = statusColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (connected) {
                    Icon(
                        Icons.Rounded.CheckCircle,
                        contentDescription = "Active device",
                        tint = palette.accent,
                        modifier = Modifier.size(22.dp),
                    )
                } else if (active && (status.phase == Phase.CONNECTING || status.phase == Phase.RECONNECTING)) {
                    StatusDot(color = palette.warning, pulsing = true)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = onRename,
                    enabled = enabled,
                    modifier = Modifier.semantics { contentDescription = "Rename ${device.name}" },
                ) {
                    Icon(
                        Icons.Rounded.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.width(5.dp))
                    Text("Rename device", fontSize = 12.sp)
                }
                TextButton(
                    onClick = onForget,
                    enabled = enabled,
                    modifier = Modifier.semantics { contentDescription = "Forget ${device.name}" },
                ) {
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.width(5.dp))
                    Text("Forget device", fontSize = 12.sp, color = palette.contentMuted)
                }
            }
        }
    }
}

/* ------------------------------------------------------------------------------------------ */
/* Apps                                                                                       */
/* ------------------------------------------------------------------------------------------ */

private data class AppLook(val background: Color, val glyph: String)

private fun appLook(app: TvApp): AppLook {
    val known = when (app.packageName) {
        "com.google.android.youtube.tv" -> AppLook(Color(0xFFE6222E), "Y")
        "com.jio.yt" -> AppLook(Color(0xFFE6222E), "Y")
        "com.netflix.ninja" -> AppLook(Color(0xFFB00710), "N")
        "com.nuvio.tv" -> AppLook(Color(0xFF4E5BD8), "N")
        "com.nuvioreshaped.tv" -> AppLook(Color(0xFF6C5CE7), "N")
        "com.gfs.flow" -> AppLook(Color(0xFF008C8C), "F")
        "com.spotify.tv.android" -> AppLook(Color(0xFF178A43), "S")
        "com.amazon.amazonvideo.livingroom" -> AppLook(Color(0xFF0F6F94), "P")
        "com.disney.disneyplus" -> AppLook(Color(0xFF1F3A8A), "D")
        "com.hotstar.android.tv" -> AppLook(Color(0xFF1C5C8C), "H")
        "in.startv.hotstar" -> AppLook(Color(0xFF1D7FE0), "J")
        "com.zee5.aosp" -> AppLook(Color(0xFF8230C6), "Z")
        "com.stremio.one" -> AppLook(Color(0xFF6C4DFF), "S")
        "com.hoichoi.mitv" -> AppLook(Color(0xFFD31A2E), "H")
        "com.aurora.store" -> AppLook(Color(0xFF2D7FF9), "A")
        "nextapp.fx" -> AppLook(Color(0xFFF5A623), "F")
        "com.hamondev.shevery" -> AppLook(Color(0xFF2E7D32), "S")
        "com.yablio.sendfilestotv" -> AppLook(Color(0xFF00897B), "S")
        "io.freemytv" -> AppLook(Color(0xFF607D8B), "F")
        "io.oxygentv.launcher" -> AppLook(Color(0xFF00ACC1), "O")
        "io.github.abhishekkaisar.glassos.personal" -> AppLook(Color(0xFF546E7A), "G")
        "com.music.bitchord.tv" -> AppLook(Color(0xFFE91E63), "B")
        "com.inn.nvengineer" -> AppLook(Color(0xFF795548), "N")
        "com.jio.web" -> AppLook(Color(0xFF4285F4), "J")
        "com.jio.stb.catv",
        "com.jio.media.jiotvplus",
        "com.jio.media.livetv",
        "com.jio.myjiotv",
        -> AppLook(Color(0xFF1B3A8C), "J")
        else -> null
    }
    if (known != null) return known
    val hash = app.packageName.hashCode() and 0x7FFFFFFF
    val hue = (hash % 360).toFloat()
    return AppLook(Color.hsv(hue, 0.48f, 0.62f), app.name.take(1).uppercase())
}

@Composable
fun AppsSheet(
    ui: RemoteUiState,
    enabled: Boolean,
    model: RemoteViewModel,
    onClose: () -> Unit,
) {
    val palette = LocalRemotePalette.current
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f)) {
            SheetTitle("Apps", "Tap an app to open it on your TV")
        }
        IconButton(onClick = model::loadApps, enabled = enabled) {
            Icon(
                Icons.Rounded.Refresh,
                contentDescription = "Refresh apps",
                tint = palette.content,
                modifier = Modifier.size(22.dp),
            )
        }
        IconButton(onClick = {}, enabled = false) {
            Icon(
                Icons.Rounded.Keyboard,
                contentDescription = "Keyboard unavailable",
                modifier = Modifier.size(22.dp),
            )
        }
    }
    if (ui.busy) {
        LinearProgressIndicator(Modifier.fillMaxWidth().padding(bottom = 12.dp), color = palette.accent)
    }
    if (ui.appsError.isNotBlank()) {
        Text(
            ui.appsError,
            style = MaterialTheme.typography.bodySmall,
            color = palette.danger,
            modifier = Modifier.padding(vertical = 10.dp),
        )
    }
    if (ui.apps.isEmpty() && !ui.busy) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(Icons.Rounded.Tv, contentDescription = null, tint = palette.contentMuted, modifier = Modifier.size(34.dp))
            Text(
                "No launchable apps were reported by this STB.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.contentMuted,
                modifier = Modifier.padding(top = 10.dp),
                textAlign = TextAlign.Center,
            )
        }
    }
    if (ui.apps.isNotEmpty()) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 6.dp),
        ) {
            items(ui.apps, key = { it.component }) { app ->
                AppTile(app = app, enabled = enabled, onClick = {
                    onClose()
                    model.launchApp(app)
                })
            }
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Rounded.Keyboard,
            contentDescription = null,
            tint = palette.contentMuted,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            "Keyboard input is not supported yet. Use the TV's on-screen keyboard.",
            style = MaterialTheme.typography.bodySmall,
            color = palette.contentMuted,
        )
    }
}

@Composable
private fun AppTile(app: TvApp, enabled: Boolean, onClick: () -> Unit) {
    val palette = LocalRemotePalette.current
    val look = appLook(app)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "Open ${app.name}" }
            .padding(vertical = 7.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(look.background),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                look.glyph,
                color = Color.White,
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        Text(
            app.name,
            modifier = Modifier.padding(top = 6.dp),
            fontSize = 10.sp,
            lineHeight = 13.sp,
            color = palette.content,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/* ------------------------------------------------------------------------------------------ */
/* Power confirmation                                                                         */
/* ------------------------------------------------------------------------------------------ */

@Composable
fun PowerDialog(enabled: Boolean, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    val palette = LocalRemotePalette.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.sheet,
        icon = {
            Icon(
                Icons.Rounded.PowerSettingsNew,
                contentDescription = null,
                tint = palette.accent,
            )
        },
        title = { Text("Toggle STB power?", color = palette.content) },
        text = {
            Text(
                "Sends the power key to your JioAirFiber box. If standby stops its network connection, use the physical remote to wake it.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.contentMuted,
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = enabled,
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.accentContainer,
                    contentColor = palette.accentContent,
                ),
            ) {
                Text("Toggle power")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = palette.contentMuted)
            }
        },
    )
}
