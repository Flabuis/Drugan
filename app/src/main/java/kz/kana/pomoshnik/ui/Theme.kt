package kz.kana.pomoshnik.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val LightFallback = lightColorScheme(
    primary = Color(0xFF4A5BD4),
    secondary = Color(0xFF7A5AA6),
    tertiary = Color(0xFF00897B),
)

private val DarkFallback = darkColorScheme(
    primary = Color(0xFFB9C3FF),
    secondary = Color(0xFFD7BAFF),
    tertiary = Color(0xFF80CBC4),
)

/** Material 3 Expressive: цвета из обоев + пружинистая анимация. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PomoshnikTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val scheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> DarkFallback
        else -> LightFallback
    }
    MaterialExpressiveTheme(
        colorScheme = scheme,
        motionScheme = MotionScheme.expressive(),
        content = content,
    )
}
