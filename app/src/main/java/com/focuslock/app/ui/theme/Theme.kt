package com.focuslock.app.ui.theme

import android.graphics.drawable.Drawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.focuslock.app.data.preferences.AppThemeMode

val ObsidianBg = Color(0xFF0B0E14)
val SlateSurface = Color(0xFF131822)
val SlateCardElevated = Color(0xFF1A2130)
val ElectricCobalt = Color(0xFF4F8EF7)
val MintGuard = Color(0xFF2DD4BF)
val AmberPause = Color(0xFFF59E0B)
val CrimsonBlock = Color(0xFFEF4444)
val TextPrimary = Color(0xFFF1F5F9)
val TextSecondary = Color(0xFF94A3B8)
val OutlineSubtle = Color(0xFF273142)

private val FocusDarkColorScheme = darkColorScheme(
    primary = ElectricCobalt,
    onPrimary = Color(0xFF061329),
    primaryContainer = Color(0xFF19325C),
    onPrimaryContainer = Color(0xFFD6E4FF),
    secondary = MintGuard,
    onSecondary = Color(0xFF042622),
    secondaryContainer = Color(0xFF103A36),
    onSecondaryContainer = Color(0xFFCCFBF1),
    tertiary = AmberPause,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = SlateSurface,
    onSurface = TextPrimary,
    surfaceVariant = SlateCardElevated,
    onSurfaceVariant = TextSecondary,
    outline = OutlineSubtle,
    error = CrimsonBlock,
    onError = Color.White
)

private val FocusAmoledColorScheme = FocusDarkColorScheme.copy(
    background = Color(0xFF000000),
    surface = Color(0xFF0A0D12),
    surfaceVariant = Color(0xFF121721)
)

private val FocusLightColorScheme = lightColorScheme(
    primary = Color(0xFF2563EB),
    secondary = Color(0xFF0D9488),
    background = Color(0xFFF8FAFC),
    surface = Color.White,
    surfaceVariant = Color(0xFFF1F5F9),
    onBackground = Color(0xFF0F172A),
    onSurface = Color(0xFF0F172A),
    onSurfaceVariant = Color(0xFF475569),
    outline = Color(0xFFCBD5E1),
    error = CrimsonBlock
)

val FocusTypography = Typography(
    headlineMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        letterSpacing = (-0.5).sp
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp
    )
)

@Composable
fun FocusLockTheme(
    themeMode: AppThemeMode = AppThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val colors = when (themeMode) {
        AppThemeMode.DARK -> FocusDarkColorScheme
        AppThemeMode.AMOLED -> FocusAmoledColorScheme
        AppThemeMode.SYSTEM -> if (systemDark) FocusDarkColorScheme else FocusLightColorScheme
    }

    MaterialTheme(
        colorScheme = colors,
        typography = FocusTypography,
        content = content
    )
}

@Composable
fun AppIconBadge(
    packageName: String,
    appName: String,
    size: Dp = 44.dp
) {
    val context = LocalContext.current
    val drawable: Drawable? = remember(packageName) {
        runCatching { context.packageManager.getApplicationIcon(packageName) }.getOrNull()
    }
    val bitmap = remember(drawable) {
        drawable?.toBitmap(width = 96, height = 96)?.asImageBitmap()
    }

    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = appName,
            modifier = Modifier
                .size(size)
                .clip(RoundedCornerShape(12.dp))
        )
    } else {
        Box(
            modifier = Modifier
                .size(size)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Apps,
                contentDescription = appName,
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}
