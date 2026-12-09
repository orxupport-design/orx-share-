package com.orx.share.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

private class Palette(
    val bg: Color,
    val surface: Color,
    val text: Color,
    val muted: Color,
    val cyan: Color,
)

private val DarkPalette = Palette(
    bg = Color(0xFF0B1020),
    surface = Color(0xFF141B33),
    text = Color(0xFFE8ECFF),
    muted = Color(0xFF8E98BD),
    cyan = Color(0xFF00E5FF),
)

private val LightPalette = Palette(
    bg = Color(0xFFF2F4FC),
    surface = Color(0xFFFFFFFF),
    text = Color(0xFF10162E),
    muted = Color(0xFF5A6488),
    cyan = Color(0xFF00A8C6), // the bright cyan is hard to read on white
)

/** The colors of the current theme. Reading them inside a composable makes it update when the theme changes. */
private var current by mutableStateOf(DarkPalette)

val OrxBg: Color get() = current.bg
val OrxSurface: Color get() = current.surface
val OrxText: Color get() = current.text
val OrxMuted: Color get() = current.muted
val OrxCyan: Color get() = current.cyan
val OrxViolet = Color(0xFF7C4DFF)

private val DarkScheme = darkColorScheme(
    primary = OrxViolet,
    secondary = DarkPalette.cyan,
    background = DarkPalette.bg,
    surface = DarkPalette.surface,
    onPrimary = Color.White,
    onSecondary = Color(0xFF00232A),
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

/** Follows the phone's dark / light setting. */
@Composable
fun OrxTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    current = if (dark) DarkPalette else LightPalette
    MaterialTheme(colorScheme = if (dark) DarkScheme else LightScheme) {
        // Surface sets the default text color; without it text can be unreadable on the background.
        Surface(modifier = Modifier.fillMaxSize(), color = OrxBg, contentColor = OrxText, content = content)
    }
}
