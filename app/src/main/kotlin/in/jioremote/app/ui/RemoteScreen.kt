package `in`.jioremote.app.ui

import android.app.Activity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import `in`.jioremote.core.Phase
import `in`.jioremote.core.RemoteCommand

private enum class Sheet { SETTINGS, DEVICES, APPS }

@Composable
fun RemoteScreen(model: RemoteViewModel) {
    val ui by model.ui.collectAsStateWithLifecycle()
    val status by model.status.collectAsStateWithLifecycle()
    val palette = if (ui.theme == "Light") LightRemotePalette else DarkRemotePalette
    val connected = status.phase == Phase.CONNECTED
    val enabled = connected && !ui.busy
    val input = rememberRemoteInput(enabled, model::send)

    var sheet by rememberSaveable { mutableStateOf<Sheet?>(null) }
    var powerDialog by rememberSaveable { mutableStateOf(false) }

    val activeDevice = ui.devices.firstOrNull { saved ->
        saved.endpoint == status.endpoint ||
            (status.endpoint == null && saved.endpoint.host == ui.host &&
                saved.endpoint.port == ui.port.toIntOrNull())
    }
    val deviceLabel = activeDevice?.name ?: status.deviceName ?: "Set-top box"

    val openDevices = {
        sheet = Sheet.DEVICES
        model.onDevicesOpened()
    }
    val openApps = {
        sheet = Sheet.APPS
        model.loadApps()
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> model.onAppResumed()
                Lifecycle.Event.ON_STOP -> model.onAppStopped()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    JioRemoteTheme(palette) {
        SystemBarAppearance(darkTheme = palette.dark)
        BoxWithConstraints(Modifier.fillMaxSize().background(palette.background)) {
            val compact = maxHeight < 760.dp
            val stageWidth = (maxWidth - 40.dp).coerceIn(240.dp, 400.dp)
            val clickpadSize = minOf(stageWidth, if (compact) 236.dp else 272.dp)
            val keyHeight = if (compact) 52.dp else 60.dp
            val trackpadHeight = if (compact) 250.dp else 315.dp

            // A restrained halo keeps the black background from looking flat.
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 30.dp)
                    .size(maxWidth * 0.95f)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            listOf(
                                palette.glow.copy(alpha = if (palette.dark) 0.055f else 0.55f),
                                Color.Transparent,
                            ),
                        ),
                    ),
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                RemoteTopBar(
                    deviceLabel = deviceLabel,
                    phase = status.phase,
                    powerEnabled = enabled,
                    onSettings = { sheet = Sheet.SETTINGS },
                    onDeviceClick = openDevices,
                    onPower = { powerDialog = true },
                )
                ConnectionStatusSection(
                    status = status,
                    busy = ui.busy,
                    onConnect = model::connect,
                )
                Spacer(Modifier.height(10.dp))
                AnimatedContent(
                    targetState = ui.layout,
                    modifier = Modifier.fillMaxWidth(),
                    transitionSpec = {
                        val direction = if (targetState == "Touchpad") 1 else -1
                        (
                            slideInHorizontally(tween(220)) { it / 8 * direction } + fadeIn(tween(220))
                            ) togetherWith (
                            slideOutHorizontally(tween(160)) { -it / 8 * direction } + fadeOut(tween(140))
                            ) using SizeTransform(clip = false)
                    },
                    label = "remote layout",
                ) { layout ->
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                        if (layout == "Touchpad") {
                            TouchpadStage(
                                width = stageWidth,
                                height = trackpadHeight,
                                input = input,
                                onApps = openApps,
                            )
                        } else {
                            ClickpadStage(
                                size = clickpadSize,
                                keyHeight = keyHeight,
                                input = input,
                                onApps = openApps,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                LayoutToggle(layout = ui.layout, onChange = model::setLayout)
                Spacer(Modifier.height(8.dp))
                FeedbackLine(
                    text = ui.lastCommand,
                    busy = ui.busy,
                    hint = if (ui.layout == "Touchpad") {
                        "Swipe to navigate · Tap to select"
                    } else {
                        "Click the pad edge to navigate · Tap center to select"
                    },
                )
                Spacer(Modifier.height(6.dp))
            }
        }

        when (sheet) {
            Sheet.SETTINGS -> JioBottomSheet(onDismiss = { sheet = null }) {
                SettingsSheet(ui = ui, status = status, model = model, close = { sheet = null })
            }
            Sheet.DEVICES -> JioBottomSheet(onDismiss = {
                sheet = null
                model.cancelDiscovery()
            }) {
                DevicesSheet(
                    ui = ui,
                    status = status,
                    model = model,
                    onConnectByIp = {
                        model.cancelDiscovery()
                        sheet = Sheet.SETTINGS
                    },
                    onClose = {
                        model.cancelDiscovery()
                        sheet = null
                    },
                )
            }
            Sheet.APPS -> JioBottomSheet(onDismiss = { sheet = null }) {
                AppsSheet(ui = ui, enabled = enabled, model = model, onClose = { sheet = null })
            }
            null -> Unit
        }

        if (powerDialog) {
            PowerDialog(
                enabled = enabled,
                onDismiss = { powerDialog = false },
                onConfirm = {
                    powerDialog = false
                    input.key(RemoteCommand.POWER)
                },
            )
        }
    }
}

@Composable
private fun ClickpadStage(
    size: Dp,
    keyHeight: Dp,
    input: RemoteInputController,
    onApps: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp),
    ) {
        Clickpad(size = size, input = input)
        ClickpadControls(
            width = size,
            keyHeight = keyHeight,
            input = input,
            onApps = onApps,
        )
    }
}

@Composable
private fun TouchpadStage(
    width: Dp,
    height: Dp,
    input: RemoteInputController,
    onApps: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp),
    ) {
        Touchpad(
            input = input,
            modifier = Modifier.width(width).height(height),
        )
        TouchpadControls(
            width = width,
            input = input,
            onApps = onApps,
        )
    }
}

@Composable
private fun SystemBarAppearance(darkTheme: Boolean) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }
}
