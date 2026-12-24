package app.kalenderglobal.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

val HolidayRed = Color(0xFFD32F2F)
val HolidayRedDark = Color(0xFFFF8A80)

/** Premium accent colours: (id, Indonesian name, English name, light primary, dark primary). */
data class Accent(val id: String, val nameId: String, val nameEn: String, val light: Long, val dark: Long, val secondary: Long)

object Accents {
    val all = listOf(
        Accent("indigo", "Nila", "Indigo", 0xFF3D5AFE, 0xFF8C9EFF, 0xFF00897B),
        Accent("teal", "Toska", "Teal", 0xFF00796B, 0xFF4DB6AC, 0xFF5C6BC0),
        Accent("rose", "Mawar", "Rose", 0xFFD81B60, 0xFFF48FB1, 0xFF8E24AA),
        Accent("amber", "Senja", "Sunset", 0xFFE65100, 0xFFFFB74D, 0xFF6D4C41),
        Accent("forest", "Hutan", "Forest", 0xFF2E7D32, 0xFF81C784, 0xFF00838F),
        Accent("violet", "Ungu", "Violet", 0xFF6A1B9A, 0xFFCE93D8, 0xFF3949AB),
        Accent("batik", "Batik", "Batik", 0xFF6D4C41, 0xFFBCAAA4, 0xFFC0A000),
    )
    fun byId(id: String?) = all.firstOrNull { it.id == id }
}

/** Whether the screen is drawn dark, for colours outside MaterialTheme (holiday red). */
val LocalDarkTheme = compositionLocalOf { false }

private fun schemeFor(a: Accent, dark: Boolean, black: Boolean): ColorScheme =
    if (dark) darkColorScheme(primary = Color(a.dark), secondary = Color(a.secondary)).let {
        if (black) it.copy(background = Color.Black, surface = Color.Black, surfaceContainer = Color(0xFF0E0E0E), surfaceVariant = Color(0xFF1A1A1A)) else it
    }
    else lightColorScheme(primary = Color(a.light), secondary = Color(a.secondary))

/**
 * Material You by default: colours follow the wallpaper on Android 12+.
 * Premium users can pick an accent colour and light / dark / pure black (AMOLED).
 */
@Composable
fun KalenderTheme(accent: String? = null, mode: String = "system", premium: Boolean = false, content: @Composable () -> Unit) {
    val system = isSystemInDarkTheme()
    val m = if (premium) mode else "system"
    val dark = when (m) { "light" -> false; "dark", "black" -> true; else -> system }
    val chosen = if (premium) Accents.byId(accent) else null
    val scheme = when {
        chosen != null -> schemeFor(chosen, dark, m == "black")
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val ctx = LocalContext.current
            val s = if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
            if (m == "black") s.copy(background = Color.Black, surface = Color.Black) else s
        }
        else -> schemeFor(Accents.all.first(), dark, m == "black")
    }
    androidx.compose.runtime.CompositionLocalProvider(LocalDarkTheme provides dark) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

@Composable
fun holidayColor(): Color = if (LocalDarkTheme.current) HolidayRedDark else HolidayRed
