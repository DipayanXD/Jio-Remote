package `in`.jioremote.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.jioremote.core.ConnectionStatus
import `in`.jioremote.core.Phase
import `in`.jioremote.core.RemoteCommand

/* ------------------------------------------------------------------------------------------ */
/* Status and chrome                                                                          */
/* ------------------------------------------------------------------------------------------ */

@Composable
fun StatusDot(color: Color, pulsing: Boolean = false, size: Dp = 8.dp, modifier: Modifier = Modifier) {
    val alpha = if (pulsing) {
        val transition = rememberInfiniteTransition(label = "status pulse")
        val value by transition.animateFloat(
            initialValue = 0.35f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
            label = "status alpha",
        )
        value
    } else {
        1f
    }
    Box(modifier.size(size).clip(CircleShape).background(color.copy(alpha = alpha)))
}

@Composable
fun RemoteTopBar(
    deviceLabel: String,
    phase: Phase,
    powerEnabled: Boolean,
    onSettings: () -> Unit,
    onDeviceClick: () -> Unit,
    onPower: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalRemotePalette.current
    val dotColor = when (phase) {
        Phase.CONNECTED -> palette.accent
        Phase.CONNECTING, Phase.RECONNECTING -> palette.warning
        Phase.ERROR -> palette.danger
        Phase.DISCONNECTED -> palette.contentMuted
    }
    val pulsing = phase == Phase.CONNECTING || phase == Phase.RECONNECTING
    Box(modifier.fillMaxWidth().height(60.dp)) {
        IconButton(
            onClick = onSettings,
            modifier = Modifier.align(Alignment.CenterStart).size(48.dp),
        ) {
            Icon(
                Icons.Rounded.Settings,
                contentDescription = "Connection settings",
                modifier = Modifier.size(23.dp),
                tint = palette.content,
            )
        }
        Row(
            modifier = Modifier
                .align(Alignment.Center)
                .heightIn(min = 48.dp)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onDeviceClick)
                .semantics { contentDescription = "Connected device selector" }
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StatusDot(dotColor, pulsing = pulsing)
            Spacer(Modifier.width(8.dp))
            Text(
                deviceLabel,
                style = MaterialTheme.typography.titleMedium,
                color = palette.content,
                maxLines = 1,
            )
            Spacer(Modifier.width(2.dp))
            Icon(
                Icons.Rounded.ExpandMore,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = palette.contentMuted,
            )
        }
        PowerButton(
            enabled = powerEnabled,
            onClick = onPower,
            modifier = Modifier.align(Alignment.CenterEnd),
        )
    }
}

@Composable
private fun PowerButton(enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val palette = LocalRemotePalette.current
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "power press",
    )
    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = interactions,
                indication = ripple(color = palette.accent),
                onClick = onClick,
            )
            .semantics { contentDescription = "Power" },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .scale(scale)
                .alpha(if (enabled) 1f else 0.4f)
                .clip(CircleShape)
                .background(palette.accentContainer)
                .border(1.dp, palette.accent.copy(alpha = 0.32f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.PowerSettingsNew,
                contentDescription = null,
                modifier = Modifier.size(22.dp),
                tint = palette.accent,
            )
        }
    }
}

@Composable
fun ConnectionStatusSection(
    status: ConnectionStatus,
    busy: Boolean,
    onConnect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalRemotePalette.current
    val connected = status.phase == Phase.CONNECTED
    val connecting = status.phase == Phase.CONNECTING
    val reconnecting = status.phase == Phase.RECONNECTING
    val error = status.phase == Phase.ERROR
    val label = when (status.phase) {
        Phase.CONNECTED -> "Connected"
        Phase.CONNECTING -> "Connecting…"
        Phase.RECONNECTING -> "Reconnecting…"
        Phase.ERROR -> "Connection needs attention"
        Phase.DISCONNECTED -> "Not connected"
    }
    val labelColor = when {
        connected -> palette.accent
        error -> palette.danger
        connecting || reconnecting -> palette.warning
        else -> palette.contentMuted
    }
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(
            modifier = Modifier.heightIn(min = 28.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            StatusDot(
                color = when {
                    connected -> palette.accent
                    error -> palette.danger
                    connecting || reconnecting -> palette.warning
                    else -> palette.contentMuted
                },
                pulsing = connecting || reconnecting,
            )
            Spacer(Modifier.width(8.dp))
            Text(label, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = labelColor)
            status.endpoint?.let { endpoint ->
                Spacer(Modifier.width(7.dp))
                Text("· $endpoint", fontSize = 12.sp, color = palette.contentMuted)
            }
        }
        if (!connected) {
            Spacer(Modifier.height(2.dp))
            Button(
                onClick = onConnect,
                enabled = !busy && !connecting && !reconnecting,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.accentContainer,
                    contentColor = palette.accentContent,
                    disabledContainerColor = palette.accentContainer.copy(alpha = 0.4f),
                    disabledContentColor = palette.accentContent.copy(alpha = 0.5f),
                ),
                contentPadding = PaddingValues(horizontal = 22.dp, vertical = 8.dp),
            ) {
                Text(
                    if (reconnecting) "Reconnecting…" else "Connect to STB",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            if (connecting || reconnecting || error) {
                Text(
                    status.message,
                    modifier = Modifier.padding(top = 6.dp, start = 24.dp, end = 24.dp),
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    color = if (error) palette.danger else palette.contentMuted,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun LayoutToggle(
    layout: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalRemotePalette.current
    Row(
        modifier = modifier
            .heightIn(min = 46.dp)
            .clip(CircleShape)
            .background(palette.surface.copy(alpha = if (palette.dark) 0.9f else 0.75f))
            .border(0.5.dp, palette.outline.copy(alpha = 0.55f), CircleShape)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf("Clickpad", "Touchpad").forEach { mode ->
            val selected = layout == mode
            val background by animateColorAsState(
                targetValue = if (selected) palette.surfaceHigh else Color.Transparent,
                animationSpec = tween(180),
                label = "layout selection",
            )
            Box(
                modifier = Modifier
                    .heightIn(min = 42.dp)
                    .clip(CircleShape)
                    .background(background)
                    .clickable(role = Role.Tab) { onChange(mode) }
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    mode,
                    fontSize = 12.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (selected) palette.content else palette.contentMuted,
                )
            }
        }
    }
}

@Composable
fun FeedbackLine(text: String, busy: Boolean, hint: String, modifier: Modifier = Modifier) {
    val palette = LocalRemotePalette.current
    Box(modifier.fillMaxWidth().height(16.dp), contentAlignment = Alignment.Center) {
        if (busy) {
            LinearProgressIndicator(
                modifier = Modifier.width(56.dp).height(2.dp),
                color = palette.accent,
                trackColor = palette.outline.copy(alpha = 0.4f),
            )
        } else {
            Text(
                text.ifBlank { hint },
                fontSize = 11.sp,
                color = palette.contentMuted.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/* ------------------------------------------------------------------------------------------ */
/* Reusable physical keys                                                                     */
/* ------------------------------------------------------------------------------------------ */

@Composable
fun RemoteKey(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    content: @Composable () -> Unit,
) {
    val palette = LocalRemotePalette.current
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.955f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "key press",
    )
    Box(
        modifier = modifier
            .scale(scale)
            .alpha(if (enabled) 1f else 0.42f)
            .shadow(6.dp, shape)
            .clip(shape)
            .background(palette.remoteKey)
            .border(0.5.dp, palette.outline.copy(alpha = 0.65f), shape)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = interactions,
                indication = ripple(color = palette.keyContent.copy(alpha = 0.4f)),
                onClick = onClick,
            )
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.padding(6.dp), contentAlignment = Alignment.Center) { content() }
    }
}

@Composable
fun RemoteIconKey(
    label: String,
    icon: ImageVector,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    iconSize: Dp = 26.dp,
) {
    RemoteKey(label, enabled, onClick, modifier, shape) {
        Icon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(iconSize),
            tint = LocalRemotePalette.current.keyContent,
        )
    }
}

@Composable
fun PlayPauseGlyph(color: Color, iconSize: Dp = 21.dp) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(1.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(iconSize), tint = color)
        Icon(Icons.Rounded.Pause, contentDescription = null, modifier = Modifier.size(iconSize), tint = color)
    }
}

@Composable
fun PlayPauseKey(enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(22.dp)) {
    RemoteKey("Play / Pause", enabled, onClick, modifier, shape) {
        PlayPauseGlyph(LocalRemotePalette.current.keyContent)
    }
}

@Composable
fun AppsKey(enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(22.dp)) {
    RemoteIconKey("Apps", Icons.Rounded.GridView, enabled, onClick, modifier, shape)
}

@Composable
fun BackKey(enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(22.dp)) {
    RemoteIconKey("Back", Icons.AutoMirrored.Rounded.ArrowBack, enabled, onClick, modifier, shape)
}

@Composable
fun HomeKey(enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(22.dp)) {
    RemoteIconKey("Home", Icons.Rounded.Tv, enabled, onClick, modifier, shape)
}

@Composable
private fun Seek15Glyph(forward: Boolean, color: Color) {
    Box(contentAlignment = Alignment.Center) {
        Icon(
            Icons.Rounded.Refresh,
            contentDescription = null,
            modifier = Modifier
                .size(30.dp)
                .graphicsLayer {
                    rotationZ = if (forward) 0f else 180f
                    scaleY = if (forward) 1f else -1f
                },
            tint = color,
        )
        Text("15", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = color)
    }
}

@Composable
fun Seek15Key(
    forward: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    shape: Shape = CircleShape,
) {
    val label = if (forward) "Seek forward 15 seconds (unsupported)" else "Seek back 15 seconds (unsupported)"
    RemoteKey(label, enabled, {}, modifier, shape) {
        Seek15Glyph(forward, LocalRemotePalette.current.keyContent)
    }
}

/* ------------------------------------------------------------------------------------------ */
/* Clickpad                                                                                   */
/* ------------------------------------------------------------------------------------------ */

@Composable
private fun BoxScope.ClickpadDirection(
    label: String,
    alignment: Alignment,
    command: RemoteCommand,
    size: Dp,
    input: RemoteInputController,
) {
    val palette = LocalRemotePalette.current
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    Box(
        modifier = Modifier
            .align(alignment)
            .size(size)
            .clip(CircleShape)
            .clickable(
                enabled = input.enabled,
                role = Role.Button,
                interactionSource = interactions,
                indication = null,
            ) { input.key(command) }
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        if (pressed) {
            Box(Modifier.size(38.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.07f)))
        }
        Box(
            Modifier
                .size(if (pressed) 7.dp else 5.dp)
                .clip(CircleShape)
                .background(palette.keyContent.copy(alpha = if (input.enabled) 0.85f else 0.35f)),
        )
    }
}

@Composable
fun Clickpad(
    size: Dp,
    input: RemoteInputController,
    modifier: Modifier = Modifier,
) {
    val palette = LocalRemotePalette.current
    val ring = size * 0.19f
    val center = size - ring * 2
    Box(
        modifier = modifier
            .size(size)
            .shadow(20.dp, CircleShape)
            .clip(CircleShape)
            .background(palette.padRing)
            .border(0.5.dp, palette.outline.copy(alpha = 0.6f), CircleShape),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.06f), Color.Transparent, Color.Black.copy(alpha = 0.12f)),
                    ),
                ),
        )
        ClickpadDirection("Up", Alignment.TopCenter, RemoteCommand.UP, ring, input)
        ClickpadDirection("Down", Alignment.BottomCenter, RemoteCommand.DOWN, ring, input)
        ClickpadDirection("Left", Alignment.CenterStart, RemoteCommand.LEFT, ring, input)
        ClickpadDirection("Right", Alignment.CenterEnd, RemoteCommand.RIGHT, ring, input)
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .size(center)
                .shadow(10.dp, CircleShape)
                .clip(CircleShape)
                .background(palette.padCenter)
                .border(1.dp, Color.Black.copy(alpha = if (palette.dark) 0.5f else 0.32f), CircleShape)
                .remoteGestures(input)
                .semantics { contentDescription = "OK" },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.055f), Color.Transparent)),
                ),
            )
        }
    }
}

@Composable
fun ClickpadControls(
    width: Dp,
    keyHeight: Dp,
    input: RemoteInputController,
    onApps: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.width(width), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BackKey(input.enabled, { input.key(RemoteCommand.BACK) }, Modifier.weight(1f).height(keyHeight))
            HomeKey(input.enabled, { input.key(RemoteCommand.HOME) }, Modifier.weight(1f).height(keyHeight))
        }
        Row(
            modifier = Modifier.height(keyHeight * 2f + 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PlayPauseKey(
                    input.enabled,
                    { input.key(RemoteCommand.PLAY_PAUSE) },
                    Modifier.fillMaxWidth().height(keyHeight),
                )
                AppsKey(input.enabled, onApps, Modifier.fillMaxWidth().height(keyHeight))
            }
            VerticalVolumeRocker(
                input = input,
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
        }
    }
}

/* ------------------------------------------------------------------------------------------ */
/* Touchpad                                                                                   */
/* ------------------------------------------------------------------------------------------ */

@Composable
fun Touchpad(
    input: RemoteInputController,
    modifier: Modifier = Modifier,
) {
    val palette = LocalRemotePalette.current
    val shape = RoundedCornerShape(30.dp)
    Box(
        modifier = modifier
            .shadow(18.dp, shape)
            .clip(shape)
            .background(palette.padRing)
            .border(0.5.dp, palette.outline.copy(alpha = 0.55f), shape)
            .remoteGestures(input)
            .semantics { contentDescription = "Touch surface" },
    ) {
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.045f), Color.Transparent, Color.Black.copy(alpha = 0.10f)),
                ),
            ),
        )
        listOf(
            Alignment.TopCenter,
            Alignment.BottomCenter,
            Alignment.CenterStart,
            Alignment.CenterEnd,
        ).forEach { alignment ->
            Box(
                Modifier
                    .align(alignment)
                    .padding(20.dp)
                    .size(4.dp)
                    .clip(CircleShape)
                    .background(palette.keyContent.copy(alpha = if (input.enabled) 0.75f else 0.28f)),
            )
        }
    }
}

@Composable
fun TouchpadControls(
    width: Dp,
    input: RemoteInputController,
    onApps: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.width(width), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BackKey(input.enabled, { input.key(RemoteCommand.BACK) }, Modifier.weight(1f).aspectRatio(1f), CircleShape)
            HomeKey(input.enabled, { input.key(RemoteCommand.HOME) }, Modifier.weight(1f).aspectRatio(1f), CircleShape)
            PlayPauseKey(
                input.enabled,
                { input.key(RemoteCommand.PLAY_PAUSE) },
                Modifier.weight(1f).aspectRatio(1f),
                CircleShape,
            )
            AppsKey(input.enabled, onApps, Modifier.weight(1f).aspectRatio(1f), CircleShape)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            RemoteIconKey(
                "Previous", Icons.Rounded.SkipPrevious, input.enabled,
                { input.key(RemoteCommand.MEDIA_PREVIOUS) }, Modifier.weight(1f).aspectRatio(1f), CircleShape,
            )
            Seek15Key(false, enabled = false, Modifier.weight(1f).aspectRatio(1f))
            Seek15Key(true, enabled = false, Modifier.weight(1f).aspectRatio(1f))
            RemoteIconKey(
                "Next", Icons.Rounded.SkipNext, input.enabled,
                { input.key(RemoteCommand.MEDIA_NEXT) }, Modifier.weight(1f).aspectRatio(1f), CircleShape,
            )
        }
        HorizontalVolumeRocker(input = input, modifier = Modifier.fillMaxWidth())
    }
}

/* ------------------------------------------------------------------------------------------ */
/* Volume                                                                                     */
/* ------------------------------------------------------------------------------------------ */

@Composable
private fun VolumeButton(
    label: String,
    icon: ImageVector,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalRemotePalette.current
    Box(
        modifier = modifier
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(22.dp),
            tint = palette.keyContent.copy(alpha = if (enabled) 0.92f else 0.4f),
        )
    }
}

@Composable
fun VerticalVolumeRocker(input: RemoteInputController, modifier: Modifier = Modifier) {
    val palette = LocalRemotePalette.current
    Column(
        modifier = modifier
            .shadow(6.dp, RoundedCornerShape(22.dp))
            .clip(RoundedCornerShape(22.dp))
            .background(palette.remoteKey)
            .border(0.5.dp, palette.outline.copy(alpha = 0.65f), RoundedCornerShape(22.dp)),
    ) {
        VolumeButton(
            "Volume up", Icons.Rounded.Add, input.enabled,
            { input.key(RemoteCommand.VOLUME_UP) },
            Modifier.weight(1f).fillMaxWidth(),
        )
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 24.dp),
            thickness = 0.5.dp,
            color = palette.outline.copy(alpha = 0.6f),
        )
        VolumeButton(
            "Volume down", Icons.Rounded.Remove, input.enabled,
            { input.key(RemoteCommand.VOLUME_DOWN) },
            Modifier.weight(1f).fillMaxWidth(),
        )
    }
}

@Composable
fun HorizontalVolumeRocker(input: RemoteInputController, modifier: Modifier = Modifier) {
    val palette = LocalRemotePalette.current
    Row(
        modifier = modifier
            .height(54.dp)
            .shadow(6.dp, RoundedCornerShape(27.dp))
            .clip(RoundedCornerShape(27.dp))
            .background(palette.remoteKey)
            .border(0.5.dp, palette.outline.copy(alpha = 0.65f), RoundedCornerShape(27.dp)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        VolumeButton(
            "Volume down", Icons.Rounded.Remove, input.enabled,
            { input.key(RemoteCommand.VOLUME_DOWN) },
            Modifier.weight(1f).fillMaxHeight(),
        )
        Text(
            "VOLUME",
            style = MaterialTheme.typography.labelSmall,
            color = palette.keyContent.copy(alpha = if (input.enabled) 0.6f else 0.3f),
        )
        VolumeButton(
            "Volume up", Icons.Rounded.Add, input.enabled,
            { input.key(RemoteCommand.VOLUME_UP) },
            Modifier.weight(1f).fillMaxHeight(),
        )
    }
}
