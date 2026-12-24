package com.tomato.miaoji.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.tomato.miaoji.data.Settings
import com.tomato.miaoji.data.ThemeMode

data class Accent(val name: String, val hue: Float, val sat: Float)

val Accents =
    listOf(
        Accent("霜蓝", 212f, 0.56f),
        Accent("薰紫", 252f, 0.42f),
        Accent("薄荷", 168f, 0.46f),
        Accent("樱粉", 342f, 0.50f),
        Accent("琥珀", 32f, 0.68f),
        Accent("珊瑚", 8f, 0.62f),
        Accent("青石", 190f, 0.50f),
    )

private fun hsl(h: Float, s: Float, l: Float) =
    Color.hsl(((h % 360f) + 360f) % 360f, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))

fun schemeFor(a: Accent, dark: Boolean): ColorScheme {
    val h = a.hue
    val s = a.sat
    val th = h + 38f
    val ns = 0.14f
    return if (!dark)
        lightColorScheme(
            primary = hsl(h, s, 0.42f),
            onPrimary = Color.White,
            primaryContainer = hsl(h, s * 0.95f, 0.89f),
            onPrimaryContainer = hsl(h, s, 0.15f),
            inversePrimary = hsl(h, s, 0.78f),
            secondary = hsl(h, s * 0.32f, 0.40f),
            onSecondary = Color.White,
            secondaryContainer = hsl(h, s * 0.45f, 0.90f),
            onSecondaryContainer = hsl(h, s * 0.4f, 0.14f),
            tertiary = hsl(th, s * 0.7f, 0.44f),
            onTertiary = Color.White,
            tertiaryContainer = hsl(th, s * 0.8f, 0.90f),
            onTertiaryContainer = hsl(th, s * 0.6f, 0.15f),
            error = Color(0xFFBA1A1A),
            onError = Color.White,
            errorContainer = Color(0xFFFFDAD6),
            onErrorContainer = Color(0xFF410002),
            background = hsl(h, ns, 0.975f),
            onBackground = hsl(h, 0.12f, 0.11f),
            surface = hsl(h, ns, 0.975f),
            onSurface = hsl(h, 0.12f, 0.11f),
            surfaceVariant = hsl(h, 0.16f, 0.90f),
            onSurfaceVariant = hsl(h, 0.10f, 0.32f),
            surfaceTint = hsl(h, s, 0.42f),
            inverseSurface = hsl(h, 0.10f, 0.18f),
            inverseOnSurface = hsl(h, 0.10f, 0.94f),
            outline = hsl(h, 0.08f, 0.50f),
            outlineVariant = hsl(h, 0.14f, 0.82f),
            scrim = Color.Black,
            surfaceBright = hsl(h, ns, 0.975f),
            surfaceDim = hsl(h, ns, 0.86f),
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = hsl(h, ns + 0.06f, 0.955f),
            surfaceContainer = hsl(h, ns + 0.08f, 0.935f),
            surfaceContainerHigh = hsl(h, ns + 0.08f, 0.915f),
            surfaceContainerHighest = hsl(h, ns + 0.08f, 0.895f),
        )
    else
        darkColorScheme(
            primary = hsl(h, s, 0.78f),
            onPrimary = hsl(h, s, 0.17f),
            primaryContainer = hsl(h, s * 0.62f, 0.29f),
            onPrimaryContainer = hsl(h, s, 0.91f),
            inversePrimary = hsl(h, s, 0.42f),
            secondary = hsl(h, s * 0.3f, 0.78f),
            onSecondary = hsl(h, s * 0.3f, 0.18f),
            secondaryContainer = hsl(h, s * 0.25f, 0.27f),
            onSecondaryContainer = hsl(h, s * 0.4f, 0.90f),
            tertiary = hsl(th, s * 0.6f, 0.80f),
            onTertiary = hsl(th, s * 0.5f, 0.18f),
            tertiaryContainer = hsl(th, s * 0.4f, 0.30f),
            onTertiaryContainer = hsl(th, s * 0.6f, 0.91f),
            error = Color(0xFFFFB4AB),
            onError = Color(0xFF690005),
            errorContainer = Color(0xFF93000A),
            onErrorContainer = Color(0xFFFFDAD6),
            background = hsl(h, 0.16f, 0.075f),
            onBackground = hsl(h, 0.10f, 0.90f),
            surface = hsl(h, 0.16f, 0.075f),
            onSurface = hsl(h, 0.10f, 0.90f),
            surfaceVariant = hsl(h, 0.12f, 0.27f),
            onSurfaceVariant = hsl(h, 0.10f, 0.76f),
            surfaceTint = hsl(h, s, 0.78f),
            inverseSurface = hsl(h, 0.10f, 0.90f),
            inverseOnSurface = hsl(h, 0.12f, 0.18f),
            outline = hsl(h, 0.08f, 0.58f),
            outlineVariant = hsl(h, 0.12f, 0.28f),
            scrim = Color.Black,
            surfaceBright = hsl(h, 0.14f, 0.21f),
            surfaceDim = hsl(h, 0.16f, 0.075f),
            surfaceContainerLowest = hsl(h, 0.18f, 0.05f),
            surfaceContainerLow = hsl(h, 0.16f, 0.105f),
            surfaceContainer = hsl(h, 0.15f, 0.125f),
            surfaceContainerHigh = hsl(h, 0.14f, 0.165f),
            surfaceContainerHighest = hsl(h, 0.13f, 0.205f),
        )
}

// 笔记卡片色：0 为默认，其余在浅色和深色下各取一档，保证正文对比度
private val noteHues = listOf(350f, 24f, 48f, 150f, 192f, 222f, 268f)
val NoteColorNames = listOf("默认", "樱", "橘", "柠", "青", "天", "蓝", "紫")

fun noteColor(index: Int, dark: Boolean, fallback: Color): Color {
    if (index <= 0 || index > noteHues.size) return fallback
    val h = noteHues[index - 1]
    return if (dark) hsl(h, 0.28f, 0.19f) else hsl(h, 0.70f, 0.915f)
}

fun noteAccent(index: Int, dark: Boolean, fallback: Color): Color {
    if (index <= 0 || index > noteHues.size) return fallback
    val h = noteHues[index - 1]
    return if (dark) hsl(h, 0.55f, 0.70f) else hsl(h, 0.55f, 0.42f)
}

private fun TextStyle.lh(v: TextUnit) = copy(lineHeight = v)

fun miaoTypography(scale: Float): Typography {
    val b = Typography()
    fun TextStyle.sc() = copy(fontSize = fontSize * scale, lineHeight = lineHeight * scale)
    return Typography(
        displayLarge =
            b.displayLarge.copy(fontWeight = FontWeight.Black, letterSpacing = (-1.1).sp),
        displayMedium =
            b.displayMedium.copy(fontWeight = FontWeight.Black, letterSpacing = (-0.9).sp),
        displaySmall =
            b.displaySmall.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.36).sp),
        headlineLarge = b.headlineLarge.copy(fontWeight = FontWeight.Bold),
        headlineMedium = b.headlineMedium.copy(fontWeight = FontWeight.Bold),
        headlineSmall = b.headlineSmall.copy(fontWeight = FontWeight.SemiBold).lh(34.sp),
        titleLarge = b.titleLarge.copy(fontWeight = FontWeight.SemiBold).lh(30.sp),
        titleMedium = b.titleMedium.copy(fontWeight = FontWeight.SemiBold).lh(24.sp).sc(),
        titleSmall = b.titleSmall.copy(fontWeight = FontWeight.Medium).lh(22.sp),
        bodyLarge = b.bodyLarge.copy(letterSpacing = 0.15.sp).lh(27.sp).sc(),
        bodyMedium = b.bodyMedium.lh(22.sp).sc(),
        bodySmall = b.bodySmall.lh(18.sp),
        labelLarge = b.labelLarge.copy(fontWeight = FontWeight.SemiBold),
        labelMedium = b.labelMedium.copy(fontWeight = FontWeight.Medium),
        labelSmall = b.labelSmall,
    )
}

val LocalDark = staticCompositionLocalOf { false }

@Composable
fun MiaojiTheme(settings: Settings, content: @Composable () -> Unit) {
    val dark =
        when (settings.theme) {
            ThemeMode.System -> isSystemInDarkTheme()
            ThemeMode.Light -> false
            ThemeMode.Dark -> true
        }
    val ctx = LocalContext.current
    val target =
        if (settings.dynamicColor && Build.VERSION.SDK_INT >= 31) {
            if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        } else {
            val fromWall = settings.wallAccent && settings.wallpaper != 0L && settings.wallHue >= 0f
            schemeFor(
                if (fromWall) Accent("背景", settings.wallHue, settings.wallSat)
                else Accents.getOrElse(settings.accent) { Accents[0] },
                dark,
            )
        }
    val scheme = target.animated()
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val w = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(w, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    val type = remember(settings.fontScale) { miaoTypography(settings.fontScale) }
    CompositionLocalProvider(LocalDark provides dark) {
        MaterialExpressiveTheme(
            colorScheme = scheme,
            motionScheme = Motion.expressiveScheme,
            shapes = MiaoShapes,
            typography = type,
            content = content,
        )
    }
}

// 切换主题时平滑过渡主要色彩角色：与后台 Web 同为 480ms 标准缓动，两端换色节奏一致
@Composable
private fun ColorScheme.animated(): ColorScheme {
    @Composable
    fun Color.a(): Color {
        val c by
            animateColorAsState(
                this,
                androidx.compose.animation.core.tween(Choreo.THEME_MS, easing = Easing.standard),
                label = "scheme",
            )
        return c
    }
    return copy(
        primary = primary.a(),
        onPrimary = onPrimary.a(),
        primaryContainer = primaryContainer.a(),
        onPrimaryContainer = onPrimaryContainer.a(),
        secondaryContainer = secondaryContainer.a(),
        onSecondaryContainer = onSecondaryContainer.a(),
        tertiary = tertiary.a(),
        tertiaryContainer = tertiaryContainer.a(),
        background = background.a(),
        surface = surface.a(),
        onSurface = onSurface.a(),
        onSurfaceVariant = onSurfaceVariant.a(),
        surfaceContainerLowest = surfaceContainerLowest.a(),
        surfaceContainerLow = surfaceContainerLow.a(),
        surfaceContainer = surfaceContainer.a(),
        surfaceContainerHigh = surfaceContainerHigh.a(),
        surfaceContainerHighest = surfaceContainerHighest.a(),
        outline = outline.a(),
        outlineVariant = outlineVariant.a(),
    )
}
