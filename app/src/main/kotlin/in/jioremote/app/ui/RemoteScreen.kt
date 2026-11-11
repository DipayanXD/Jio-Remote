package `in`.jioremote.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import `in`.jioremote.core.*

@Composable fun RemoteScreen(model: RemoteViewModel) {
    val ui by model.ui.collectAsStateWithLifecycle()
    val status by model.status.collectAsStateWithLifecycle()
    var diagnostics by rememberSaveable { mutableStateOf(false) }
    val connected = status.phase == Phase.CONNECTED
    val enabled = connected && !ui.busy
    MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFFA9C7FF), background = Color(0xFF101319),
        surface = Color(0xFF191E27), secondary = Color(0xFF8DDBC5))) {
        Scaffold { padding ->
            Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(20.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Jio Remote", style = MaterialTheme.typography.headlineMedium)
                        Text("YOUR TV. WITHIN REACH.", style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { diagnostics = !diagnostics }) {
                        Icon(Icons.Default.Settings, "Connection settings")
                    }
                }
                Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(Modifier.size(8.dp).background(if (connected) Color(0xFF8DDBC5) else Color(0xFFFFC785), CircleShape))
                            Text(when (status.phase) {
                                Phase.CONNECTED -> "Connected"
                                Phase.CONNECTING -> "Waiting for ADB"
                                Phase.ERROR -> "Connection needs attention"
                                else -> "Not connected"
                            }, style = MaterialTheme.typography.titleSmall)
                        }
                        Text(status.message, style = MaterialTheme.typography.bodySmall)
                        if (!connected && !diagnostics) Button(onClick = model::connect, enabled = !ui.busy,
                            modifier = Modifier.fillMaxWidth()) { Text("Connect to STB") }
                    }
                }
                if (diagnostics) {
                    Text("Connection diagnostics", style = MaterialTheme.typography.titleLarge)
                    OutlinedTextField(ui.host, model::editHost, label = { Text("STB IP address") },
                        singleLine = true, enabled = !ui.busy, modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    OutlinedTextField(ui.port, model::editPort, label = { Text("ADB port") },
                        singleLine = true, enabled = !ui.busy, modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = model::checkTcp, enabled = !ui.busy) { Text("Check TCP") }
                        Button(onClick = model::connect, enabled = !ui.busy) { Text(if (connected) "Reconnect" else "Connect") }
                    }
                    OutlinedButton(onClick = model::disconnect, enabled = !ui.busy) { Text("Disconnect") }
                    Text("Approve JioRemote@Android on the TV. This app uses its own key; your Windows authorization is separate. " +
                        "TCP reachability alone does not mean ADB is authorized.", style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { diagnostics = false }) { Text("Back to remote") }
                } else {
                    Box(Modifier.size(280.dp).background(MaterialTheme.colorScheme.surface, CircleShape)) {
                        RemoteButton("Up", Icons.Default.KeyboardArrowUp, enabled, { model.send(RemoteCommand.UP) },
                            Modifier.align(Alignment.TopCenter).padding(top = 12.dp))
                        RemoteButton("Down", Icons.Default.KeyboardArrowDown, enabled, { model.send(RemoteCommand.DOWN) },
                            Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp))
                        RemoteButton("Left", Icons.Default.KeyboardArrowLeft, enabled, { model.send(RemoteCommand.LEFT) },
                            Modifier.align(Alignment.CenterStart).padding(start = 12.dp))
                        RemoteButton("Right", Icons.Default.KeyboardArrowRight, enabled, { model.send(RemoteCommand.RIGHT) },
                            Modifier.align(Alignment.CenterEnd).padding(end = 12.dp))
                        FilledTonalButton(onClick = { model.send(RemoteCommand.SELECT) }, enabled = enabled,
                            modifier = Modifier.align(Alignment.Center).size(84.dp), shape = CircleShape) { Text("OK") }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        RemoteButton("Back", Icons.AutoMirrored.Filled.ArrowBack, enabled, { model.send(RemoteCommand.BACK) })
                        RemoteButton("Home", Icons.Default.Home, enabled, { model.send(RemoteCommand.HOME) })
                        RemoteButton("Play / Pause", Icons.Default.PlayArrow, enabled, { model.send(RemoteCommand.PLAY_PAUSE) })
                    }
                    Surface(shape = MaterialTheme.shapes.extraLarge) {
                        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            RemoteButton("Volume down", Icons.AutoMirrored.Filled.VolumeDown, enabled, { model.send(RemoteCommand.VOLUME_DOWN) })
                            Text("VOLUME", Modifier.padding(horizontal = 24.dp), style = MaterialTheme.typography.labelMedium)
                            RemoteButton("Volume up", Icons.AutoMirrored.Filled.VolumeUp, enabled, { model.send(RemoteCommand.VOLUME_UP) })
                        }
                    }
                    Text(ui.lastCommand.ifBlank { "JioAirFiber • Direct ADB" }, style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (ui.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (ui.diagnostic.isNotBlank()) Text(ui.diagnostic, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable private fun RemoteButton(label: String, icon: ImageVector, enabled: Boolean,
    onClick: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(onClick, modifier.size(64.dp), enabled = enabled) {
        Icon(icon, label, Modifier.size(32.dp))
    }
}
