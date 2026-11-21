package `in`.jioremote.app.ui

import android.app.Activity
import androidx.compose.animation.AnimatedContent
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import `in`.jioremote.core.Phase
import `in`.jioremote.core.RemoteCommand
import kotlinx.coroutines.flow.collectLatest

private enum class Sheet { SETTINGS, DEVICES, APPS }

@Composable
fun RemoteScreen(model: RemoteViewModel) {
    val ui by model.ui.collectAsStateWithLifecycle()
    val status by model.status.collectAsStateWithLifecycle()
    val palette = if (ui.theme == "Light") LightRemotePalette else DarkRemotePalette
    val connected = status.phase == Phase.CONNECTED
    val enabled = connected && !ui.busy
    val input = rememberRemoteInput(enabled, model::send)
    val feedback = remember { SnackbarHostState() }
    LaunchedEffect(model) {
        model.feedback.collectLatest { message -> feedback.showSnackbar(message) }
    }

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
            val stageWidth = (maxWidth - 28.dp).coerceIn(280.dp, 334.dp)
            // Fixed geometry in both modes keeps the mode pill, top bar and controls still while
            // the pad and its mode-specific secondary keys change inside the stage.
            val stageHeight = if (compact) 540.dp else 612.dp
            val controlAreaHeight = 218.dp
            val padAreaHeight = stageHeight - controlAreaHeight
            val clickpadSize = minOf(stageWidth, if (compact) 232.dp else 272.dp)
            val clickpadGap = if (compact) 18.dp else 23.dp
            val clickpadTopGap = padAreaHeight - clickpadSize - clickpadGap
            val touchpadTopGap = if (compact) 8.dp else 12.dp
            val touchpadHeight = padAreaHeight - touchpadTopGap * 2

            // A restrained halo keeps the pale background from looking flat.
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 30.dp)
                    .size(maxWidth * 0.95f)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            listOf(
                                palette.glow.copy(alpha = if (palette.dark) 0.055f else 0.32f),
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
                    .navigationBarsPadding(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                RemoteTopBar(
                    deviceLabel = deviceLabel,
                    phase = status.phase,
                    powerEnabled = enabled,
                    onSettings = { sheet = Sheet.SETTINGS },
                    onDeviceClick = openDevices,
                    onPower = { powerDialog = true },
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                // Connected chrome is intentionally silent: the green dot by the device name is
                // the only persistent connection indicator, matching the reference.
                if (status.phase != Phase.CONNECTED) {
                    Spacer(Modifier.height(4.dp))
                    ConnectionStatusSection(
                        status = status,
                        busy = ui.busy,
                        onConnect = model::connect,
                    )
                    Spacer(Modifier.height(8.dp))
                }
                AnimatedContent(
                    targetState = ui.layout,
                    modifier = Modifier.width(stageWidth).height(stageHeight).testTag("control-surface"),
                    contentAlignment = Alignment.Center,
                    transitionSpec = {
                        val direction = if (targetState == "Touchpad") 1 else -1
                        (
                            slideInHorizontally(tween(220)) { it / 8 * direction } + fadeIn(tween(220))
                            ) togetherWith (
                            slideOutHorizontally(tween(160)) { -it / 8 * direction } + fadeOut(tween(140))
                            )
                    },
                    label = "remote layout",
                ) { layout ->
                    Column(Modifier.fillMaxSize()) {
                        Box(Modifier.fillMaxWidth().height(padAreaHeight)) {
                            if (layout == "Touchpad") {
                                Column(
                                    Modifier.align(Alignment.TopCenter).fillMaxWidth(),
                                ) {
                                    Spacer(Modifier.height(touchpadTopGap))
                                    Touchpad(
                                        input = input,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(touchpadHeight)
                                            .testTag("touchpad"),
                                    )
                                }
                            } else {
                                Column(
                                    Modifier.align(Alignment.TopCenter),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Spacer(Modifier.height(clickpadTopGap))
                                    Clickpad(
                                        size = clickpadSize,
                                        input = input,
                                        modifier = Modifier.testTag("clickpad"),
                                    )
                                    Spacer(Modifier.height(clickpadGap))
                                }
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(controlAreaHeight)
                                .testTag("secondary-controls"),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (layout == "Touchpad") {
                                TouchpadControls(
                                    width = stageWidth,
                                    input = input,
                                    onApps = openApps,
                                    modifier = Modifier.testTag("touchpad-controls"),
                                )
                            } else {
                                ClickpadControls(
                                    width = clickpadSize,
                                    input = input,
                                    onApps = openApps,
                                    modifier = Modifier.testTag("clickpad-controls"),
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                LayoutToggle(
                    layout = ui.layout,
                    onChange = model::setLayout,
                    modifier = Modifier.testTag("mode-switch"),
                )
                Spacer(Modifier.height(if (compact) 8.dp else 10.dp))
            }
            SnackbarHost(
                hostState = feedback,
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp),
            )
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
