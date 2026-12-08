package app.kalenderglobal.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

val HolidayRed = Color(0xFFD32F2F)
val HolidayRedDark = Color(0xFFFF8A80)

private val Light = lightColorScheme(primary = Color(0xFF3D5AFE), secondary = Color(0xFF00897B))
private val Dark = darkColorScheme(primary = Color(0xFF8C9EFF), secondary = Color(0xFF4DB6AC))

/** Material You: colours follow the wallpaper on Android 12+. */
@Composable
fun KalenderTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val scheme = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val ctx = LocalContext.current
        if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
    } else if (dark) Dark else Light
    MaterialTheme(colorScheme = scheme, content = content)
}

@Composable
fun holidayColor(): Color = if (isSystemInDarkTheme()) HolidayRedDark else HolidayRed
