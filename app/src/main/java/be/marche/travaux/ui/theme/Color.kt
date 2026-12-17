package be.marche.travaux.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

// Pink like the admin panel, and amber (tertiary) for the feedback still expected, as on its Retour button.
internal val LightColors = lightColorScheme(
    primary = Color(0xFFB5135B),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFD9E3),
    onPrimaryContainer = Color(0xFF5E0030),
    secondary = Color(0xFF545B6B),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE4E7EF),
    onSecondaryContainer = Color(0xFF2B313D),
    tertiary = Color(0xFF8A4B00),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDDB3),
    onTertiaryContainer = Color(0xFF4A2700),
    error = Color(0xFFBA1A1A),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF7A0008),
    background = Color(0xFFF8F8FA),
    onBackground = Color(0xFF1A1B1F),
    surface = Color(0xFFF8F8FA),
    onSurface = Color(0xFF1A1B1F),
    surfaceVariant = Color(0xFFE3E4E9),
    onSurfaceVariant = Color(0xFF494C55),
    outline = Color(0xFF777A84),
    outlineVariant = Color(0xFFD3D5DC),
    inverseSurface = Color(0xFF2F3034),
    inverseOnSurface = Color(0xFFF1F1F4),
    inversePrimary = Color(0xFFFFB0C9),
    surfaceDim = Color(0xFFD9D9DE),
    surfaceBright = Color(0xFFF8F8FA),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF3F3F6),
    surfaceContainer = Color(0xFFEDEDF1),
    surfaceContainerHigh = Color(0xFFE7E8EC),
    surfaceContainerHighest = Color(0xFFE1E2E7),
)

internal val DarkColors = darkColorScheme(
    primary = Color(0xFFFFB0C9),
    onPrimary = Color(0xFF5E0030),
    primaryContainer = Color(0xFF8A0D46),
    onPrimaryContainer = Color(0xFFFFD9E3),
    secondary = Color(0xFFC0C6D6),
    onSecondary = Color(0xFF2A303D),
    secondaryContainer = Color(0xFF3B4250),
    onSecondaryContainer = Color(0xFFDFE3EE),
    tertiary = Color(0xFFFFB868),
    onTertiary = Color(0xFF4A2700),
    tertiaryContainer = Color(0xFF693C00),
    onTertiaryContainer = Color(0xFFFFDDB3),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF131316),
    onBackground = Color(0xFFE4E4E8),
    surface = Color(0xFF131316),
    onSurface = Color(0xFFE4E4E8),
    surfaceVariant = Color(0xFF45474F),
    onSurfaceVariant = Color(0xFFC7C9D2),
    outline = Color(0xFF90939D),
    outlineVariant = Color(0xFF45474F),
    inverseSurface = Color(0xFFE4E4E8),
    inverseOnSurface = Color(0xFF2F3034),
    inversePrimary = Color(0xFFB5135B),
    surfaceDim = Color(0xFF131316),
    surfaceBright = Color(0xFF39393D),
    // Lighter than the background, unlike the Material default: it is the color of the cards.
    surfaceContainerLowest = Color(0xFF1F1F23),
    surfaceContainerLow = Color(0xFF1B1B1F),
    surfaceContainer = Color(0xFF1F1F23),
    surfaceContainerHigh = Color(0xFF2A2A2E),
    surfaceContainerHighest = Color(0xFF353539),
)

/** Green for the feedback already sent: Material has no such role. */
@Immutable
data class DoneColors(val container: Color, val onContainer: Color)

internal val LightDoneColors = DoneColors(Color(0xFFCDEFD5), Color(0xFF0B4A22))
internal val DarkDoneColors = DoneColors(Color(0xFF12512A), Color(0xFFC4F0CF))
