package `in`.jioremote.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import `in`.jioremote.core.TvApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Resolve the exact TV package when also installed on this phone. No network icon service
 * or extra ADB work: TV-only packages get a non-branded category pictogram. */
@Composable
internal fun InstalledAppIcon(app: TvApp) {
    val context = LocalContext.current
    val palette = LocalRemotePalette.current
    val bitmap by produceState<ImageBitmap?>(null, app.packageName) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                context.packageManager.getApplicationIcon(app.packageName)
                    .toBitmap(width = 144, height = 144).asImageBitmap()
            }.getOrNull()
        }
    }
    val shape = RoundedCornerShape(14.dp)
    Box(
        Modifier.size(48.dp).clip(shape)
            .background(Brush.verticalGradient(listOf(palette.surfaceHigh, palette.surface)))
            .border(0.5.dp, palette.outline.copy(alpha = 0.45f), shape),
        contentAlignment = Alignment.Center,
    ) {
        val resolved = bitmap
        if (resolved != null) {
            Image(resolved, contentDescription = null, modifier = Modifier.size(48.dp))
        } else {
            val name = "${app.packageName} ${app.name}".lowercase()
            val glyph = when {
                "launcher" in name -> Icons.Rounded.Home
                "music" in name || "spotify" in name -> Icons.Rounded.MusicNote
                "file" in name -> Icons.Rounded.Folder
                "setting" in name || "engineer" in name -> Icons.Rounded.Settings
                "youtube" in name || "netflix" in name || "video" in name -> Icons.Rounded.PlayArrow
                "tv" in name -> Icons.Rounded.Tv
                else -> Icons.Rounded.Apps
            }
            Icon(glyph, contentDescription = null, tint = palette.contentMuted, modifier = Modifier.size(25.dp))
        }
    }
}
