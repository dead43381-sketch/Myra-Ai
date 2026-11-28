package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val MyraDarkColorScheme = darkColorScheme(
    primary = RoseGoldPrimary,
    onPrimary = RoseGoldDark,
    primaryContainer = Color(0xFF47212C),
    onPrimaryContainer = Color(0xFFFFDAD8),
    secondary = SoftLavender,
    onSecondary = Color(0xFF281845),
    secondaryContainer = LavenderContainer,
    onSecondaryContainer = Color(0xFFEADDFF),
    tertiary = WarmAmber,
    onTertiary = Color(0xFF3E2800),
    tertiaryContainer = Color(0xFF473314),
    onTertiaryContainer = Color(0xFFFFE5BA),
    background = TwilightVoid,
    onBackground = PearlWhite,
    surface = TwilightDeep,
    onSurface = PearlWhite,
    surfaceVariant = VelvetSurface,
    onSurfaceVariant = MutedLilac,
    surfaceContainerLow = TwilightDeep,
    surfaceContainer = VelvetSurface,
    surfaceContainerHigh = VelvetSurfaceHigh,
    outline = VelvetOutline,
    error = UpsetCrimson,
    onError = Color.White
)

private val MyraLightColorScheme = lightColorScheme(
    primary = BlossomPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFD9DC),
    onPrimaryContainer = Color(0xFF400010),
    secondary = BlossomSecondary,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFECDCFF),
    onSecondaryContainer = Color(0xFF250B43),
    tertiary = Color(0xFF8C5A00),
    onTertiary = Color.White,
    background = BlossomLightBg,
    onBackground = BlossomText,
    surface = BlossomSurface,
    onSurface = BlossomText,
    surfaceVariant = BlossomSurfaceHigh,
    onSurfaceVariant = BlossomMuted,
    outline = Color(0xFFD6B9BC)
)

val MyraShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun MyraTheme(
    darkTheme: Boolean = true,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> MyraDarkColorScheme
        else -> MyraLightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = MyraShapes,
        content = content
    )
}
