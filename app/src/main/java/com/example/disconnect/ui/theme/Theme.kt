package com.example.disconnect.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val LightColorScheme = lightColorScheme(
    primary             = SageGreen,
    onPrimary           = Color.White,
    primaryContainer    = SageGreenContainer,
    onPrimaryContainer  = OnSageGreenContainer,
    secondary           = SlateGray,
    onSecondary         = Color.White,
    secondaryContainer  = SlateGrayContainer,
    onSecondaryContainer= OnSlateGrayContainer,
    tertiary            = SageGreenLight,
    onTertiary          = Color.White,
    background          = OffWhite,
    onBackground        = TextPrimary,
    surface             = SurfaceWhite,
    onSurface           = TextPrimary,
    surfaceVariant      = Color(0xFFDEE4D9),
    onSurfaceVariant    = TextSecondary,
    outline             = OutlineColor,
    error               = ErrorRed,
    errorContainer      = ErrorContainer,
)

private val DarkColorScheme = darkColorScheme(
    primary             = SageGreenDark,
    onPrimary           = Color(0xFF003921),
    primaryContainer    = SageGreenContainerDark,
    onPrimaryContainer  = OnSageGreenContainerDark,
    secondary           = SlateGrayDark,
    onSecondary         = Color(0xFF1F342F),
    secondaryContainer  = SlateGrayContainerDark,
    onSecondaryContainer= Color(0xFFD1E4DC),
    background          = BackgroundDark,
    onBackground        = Color(0xFFE2E3DD),
    surface             = SurfaceDark,
    onSurface           = Color(0xFFE2E3DD),
    surfaceVariant      = SurfaceVariantDark,
    onSurfaceVariant    = Color(0xFFBEC9C2),
    outline             = OutlineDark,
    error               = Color(0xFFFFB4AB),
    errorContainer      = Color(0xFF93000A),
)

@Composable
fun DisConnectTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    // Dynamic color requires Android 12+; disabled to keep the sage/slate palette consistent.
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context)
            else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = Color.Transparent.toArgb()
            WindowCompat.getInsetsController(window, view)
                .isAppearanceLightStatusBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography  = DisConnectTypography,
        content     = content
    )
}
