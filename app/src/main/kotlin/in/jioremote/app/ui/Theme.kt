package `in`.jioremote.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Colours for the remote hardware itself stay deliberately "physical" in both themes:
 * the reference light layout keeps charcoal keys on a pale background.
 */
@Immutable
data class RemotePalette(
    val dark: Boolean,
    val backgroundTop: Color,
    val backgroundBottom: Color,
    val glow: Color,
    val surface: Color,
    val surfaceHigh: Color,
    val sheet: Color,
    val content: Color,
    val contentMuted: Color,
    val outline: Color,
    val keyTop: Color,
    val keyBottom: Color,
    val keyContent: Color,
    val padRingTop: Color,
    val padRingBottom: Color,
    val padCenterTop: Color,
    val padCenterBottom: Color,
    val accent: Color,
    val accentBright: Color,
    val accentContainer: Color,
    val accentContent: Color,
    val danger: Color,
    val warning: Color,
) {
    val background: Brush get() = Brush.verticalGradient(listOf(backgroundTop, backgroundBottom))
    val remoteKey: Brush get() = Brush.verticalGradient(listOf(keyTop, keyBottom))
    val padRing: Brush get() = Brush.verticalGradient(listOf(padRingTop, padRingBottom))
    val padCenter: Brush get() = Brush.verticalGradient(listOf(padCenterTop, padCenterBottom))
}

val DarkRemotePalette = RemotePalette(
    dark = true,
    backgroundTop = Color(0xFF090A0C),
    backgroundBottom = Color(0xFF17181C),
    glow = Color(0xFF56D98B),
    surface = Color(0xFF151619),
    surfaceHigh = Color(0xFF222328),
    sheet = Color(0xFF131417),
    content = Color(0xFFF4F5F7),
    contentMuted = Color(0xFF969BA3),
    outline = Color(0xFF33353A),
    keyTop = Color(0xFF414247),
    keyBottom = Color(0xFF2B2C30),
    keyContent = Color(0xFFF7F7F8),
    padRingTop = Color(0xFF3D3E43),
    padRingBottom = Color(0xFF26272B),
    padCenterTop = Color(0xFF34353A),
    padCenterBottom = Color(0xFF292A2E),
    accent = Color(0xFF5BD98C),
    accentBright = Color(0xFF5BD98C),
    accentContainer = Color(0xFF1B3527),
    accentContent = Color(0xFF8BEBAF),
    danger = Color(0xFFFF7A75),
    warning = Color(0xFFFFC857),
)

val LightRemotePalette = RemotePalette(
    dark = false,
    backgroundTop = Color(0xFFE3E4E8),
    backgroundBottom = Color(0xFFB7BABF),
    glow = Color(0xFFFFFFFF),
    surface = Color(0xFFDFE2E7),
    surfaceHigh = Color(0xFFF7F8FA),
    sheet = Color(0xFFF3F4F6),
    content = Color(0xFF14161A),
    contentMuted = Color(0xFF5C626B),
    outline = Color(0xFFBEC3CA),
    keyTop = Color(0xFF48494D),
    keyBottom = Color(0xFF242529),
    keyContent = Color(0xFFF9F9FA),
    padRingTop = Color(0xFF4B4C50),
    padRingBottom = Color(0xFF2C2D2F),
    padCenterTop = Color(0xFF27282B),
    padCenterBottom = Color(0xFF424348),
    accent = Color(0xFF1D9A55),
    accentBright = Color(0xFF3FBF6B),
    accentContainer = Color(0xFFDDF2E5),
    accentContent = Color(0xFF136B3B),
    danger = Color(0xFFB3261E),
    warning = Color(0xFF8A5A00),
)

val LocalRemotePalette = staticCompositionLocalOf { DarkRemotePalette }

private val AppTypography = Typography().let { base ->
    base.copy(
        headlineSmall = base.headlineSmall.copy(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.SemiBold,
            fontSize = 22.sp,
            lineHeight = 28.sp,
            letterSpacing = (-0.2).sp,
        ),
        titleLarge = base.titleLarge.copy(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.SemiBold,
            fontSize = 19.sp,
            lineHeight = 24.sp,
        ),
        titleMedium = base.titleMedium.copy(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp,
            lineHeight = 20.sp,
        ),
        bodyMedium = base.bodyMedium.copy(
            fontFamily = FontFamily.SansSerif,
            fontSize = 14.sp,
            lineHeight = 20.sp,
        ),
        bodySmall = base.bodySmall.copy(
            fontFamily = FontFamily.SansSerif,
            fontSize = 12.sp,
            lineHeight = 17.sp,
        ),
        labelLarge = base.labelLarge.copy(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Medium,
            fontSize = 14.sp,
        ),
        labelMedium = base.labelMedium.copy(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
        ),
        labelSmall = base.labelSmall.copy(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Medium,
            fontSize = 10.sp,
            lineHeight = 14.sp,
            letterSpacing = 1.4.sp,
        ),
    )
}

@Composable
fun JioRemoteTheme(palette: RemotePalette, content: @Composable () -> Unit) {
    val scheme = if (palette.dark) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = Color(0xFF062314),
            primaryContainer = palette.accentContainer,
            onPrimaryContainer = palette.accentContent,
            background = palette.backgroundTop,
            onBackground = palette.content,
            surface = palette.surface,
            onSurface = palette.content,
            surfaceVariant = palette.surfaceHigh,
            onSurfaceVariant = palette.contentMuted,
            outline = palette.outline,
            outlineVariant = palette.outline.copy(alpha = 0.6f),
            error = palette.danger,
            onError = Color(0xFF2B0705),
            secondaryContainer = palette.surfaceHigh,
            onSecondaryContainer = palette.content,
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = Color.White,
            primaryContainer = palette.accentContainer,
            onPrimaryContainer = palette.accentContent,
            background = palette.backgroundTop,
            onBackground = palette.content,
            surface = palette.surface,
            onSurface = palette.content,
            surfaceVariant = palette.surfaceHigh,
            onSurfaceVariant = palette.contentMuted,
            outline = palette.outline,
            outlineVariant = palette.outline.copy(alpha = 0.6f),
            error = palette.danger,
            onError = Color.White,
            secondaryContainer = palette.surfaceHigh,
            onSecondaryContainer = palette.content,
        )
    }
    CompositionLocalProvider(LocalRemotePalette provides palette) {
        MaterialTheme(colorScheme = scheme, typography = AppTypography, content = content)
    }
}
