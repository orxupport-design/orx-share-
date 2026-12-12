package com.orx.share.ui

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private class Palette(
    val bg: Color,
    val surface: Color,
    val text: Color,
    val muted: Color,
    val cyan: Color,
)

// JISR colors: deep navy, bright blue and green, taken from the logo. (The names Cyan / Violet are old:
// Cyan is now the green accent and Violet the blue main color.)
private val DarkPalette = Palette(
    bg = Color(0xFF050B2A),
    surface = Color(0xFF0E1A45),
    text = Color(0xFFEEF3FF),
    muted = Color(0xFF9AA8D0),
    cyan = Color(0xFF3DE04C),
)

private val LightPalette = Palette(
    bg = Color(0xFFF3F7FF),
    surface = Color(0xFFFFFFFF),
    text = Color(0xFF0A1330),
    muted = Color(0xFF5A6788),
    cyan = Color(0xFF16A34A), // a deeper green, so it is readable on white
)

/** The colors of the current theme. Reading them inside a composable makes it update when the theme changes. */
private var current by mutableStateOf(DarkPalette)

val OrxBg: Color get() = current.bg
val OrxSurface: Color get() = current.surface
val OrxText: Color get() = current.text
val OrxMuted: Color get() = current.muted
val OrxCyan: Color get() = current.cyan
val OrxViolet = Color(0xFF1769E8)

private val DarkScheme = darkColorScheme(
    primary = OrxViolet,
    secondary = DarkPalette.cyan,
    background = DarkPalette.bg,
    surface = DarkPalette.surface,
    onPrimary = Color.White,
    onSecondary = Color(0xFF052E10),
    onBackground = DarkPalette.text,
    onSurface = DarkPalette.text,
)

private val LightScheme = lightColorScheme(
    primary = OrxViolet,
    secondary = LightPalette.cyan,
    background = LightPalette.bg,
    surface = LightPalette.surface,
    onPrimary = Color.White,
    onSecondary = Color.White,
    onBackground = LightPalette.text,
    onSurface = LightPalette.text,
)

/** [mode] is "system" (follow the phone), "light" or "dark". */
@Composable
fun OrxTheme(mode: String = "system", content: @Composable () -> Unit) {
    val dark = when (mode) {
        "light" -> false
        "dark" -> true
        else -> isSystemInDarkTheme()
    }
    current = if (dark) DarkPalette else LightPalette

    // Keep the status / navigation bar icons readable on the chosen background.
    val view = LocalView.current
    SideEffect {
        val window = (view.context as? Activity)?.window
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !dark
            controller.isAppearanceLightNavigationBars = !dark
        }
    }
    MaterialTheme(colorScheme = if (dark) DarkScheme else LightScheme) {
        // Surface sets the default text color; without it text can be unreadable on the background.
        Surface(modifier = Modifier.fillMaxSize(), color = OrxBg, contentColor = OrxText, content = content)
    }
}

/** A soft page background: mint at the top corner fading to a warm cream, like the design sheet. */
fun Modifier.orxBackdrop(): Modifier = this.background(
    if (current === LightPalette) {
        Brush.verticalGradient(listOf(Color(0xFFE3EEFF), Color(0xFFF6F9FF), Color(0xFFEAF9EE)))
    } else {
        Brush.verticalGradient(listOf(Color(0xFF0A1740), Color(0xFF050B2A)))
    }
)

/** A white rounded card with a soft shadow. */
fun Modifier.orxCard(radius: Dp = 16.dp): Modifier {
    val shape = RoundedCornerShape(radius)
    return this
        .shadow(6.dp, shape, clip = false, ambientColor = Color(0x331769E8), spotColor = Color(0x331769E8))
        .clip(shape)
        .background(OrxSurface)
}
