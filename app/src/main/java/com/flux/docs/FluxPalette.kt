package com.flux.docs

import android.os.Build
import androidx.compose.material3.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import android.graphics.Color as Rgb

private val ink = Color(0xff1c1c1e)

internal fun fluxPalette(context: android.content.Context, dark: Boolean, oled: Boolean, dynamic: Boolean): ColorScheme {
    val base = if (dynamic && Build.VERSION.SDK_INT >= 31) {
        return wallpaperPalette(context, dark, oled)
    } else if (dark) {
        // Docs keeps its blue brand accent, but the neutral surfaces match Flux Weather.
        darkColorScheme(
            primary = Color(0xffa8c9ff), onPrimary = Color(0xff1a365f),
            primaryContainer = Color(0xff314c79), onPrimaryContainer = Color(0xffdce9ff),
            secondary = Color(0xffbdcce5), tertiary = Color(0xffafc9ed),
            tertiaryContainer = Color(0xff344251), onTertiaryContainer = Color(0xffe5edfc),
            background = if (oled) Color.Black else ink,
            surfaceContainerLow = Color(0xff252629),
            surfaceContainer = if (oled) Color(0xff17181a) else Color(0xff2e3032),
            surfaceContainerHigh = Color(0xff404144),
            onSurface = Color(0xfff4f5f7), onBackground = Color(0xfff4f5f7),
            onSurfaceVariant = Color(0xffc4c8cc)
        )
    } else {
        lightColorScheme(
            primary = Color(0xff385c92), onPrimary = Color.White,
            primaryContainer = Color(0xffd6e4ff), onPrimaryContainer = Color(0xff142d56),
            secondaryContainer = Color(0xffd9e3f5), onSecondaryContainer = Color(0xff233b60),
            surface = Color(0xfff5f8ff), background = Color(0xfff5f8ff),
            surfaceContainerLow = Color(0xfff0f3f9),
            surfaceContainer = Color(0xffe6ebf4), surfaceContainerHigh = Color(0xffdce3ee),
            surfaceContainerHighest = Color(0xffd4dce9),
            onSurface = Color(0xff19232f), onBackground = Color(0xff19232f),
            onSurfaceVariant = Color(0xff465365)
        )
    }
    if (!dark) return base
    // Keep action, navigation and forecast tones separate even on vivid wallpapers.
    val raised = if (oled) Color(0xff27292d) else base.surfaceContainerHigh
    return base.copy(
        surface = base.background,
        surfaceContainerLow = if (oled) Color(0xff101113) else base.surfaceContainerLow,
        surfaceContainerHigh = raised,
        surfaceContainerHighest = raised,
        secondaryContainer = raised,
        onSecondaryContainer = base.primary,
        surfaceTint = base.primary
    )
}

private fun midpoint(a: Int, b: Int) = Rgb.rgb(
    (Rgb.red(a) + Rgb.red(b)) / 2,
    (Rgb.green(a) + Rgb.green(b)) / 2,
    (Rgb.blue(a) + Rgb.blue(b)) / 2
)

@androidx.annotation.RequiresApi(31)
private fun wallpaperPalette(ctx: android.content.Context, dark: Boolean, oled: Boolean): ColorScheme {
    val accent = ctx.getColor(android.R.color.system_accent1_200)
    if (!dark) {
        fun tinted(base: Long, amount: Float) = Color(tone(base.toInt(), accent, amount))
        val action = tinted(0xff101826, .32f)
        val bg = tinted(0xfffafaff, .08f)
        val raised = tinted(0xffdfe2ea, .16f)
        return dynamicLightColorScheme(ctx).copy(
            primary = action, onPrimary = Color.White, surfaceTint = action,
            secondaryContainer = tinted(0xffe0e4ef, .40f), onSecondaryContainer = action,
            background = bg, surface = bg,
            surfaceContainerLow = tinted(0xfff2f3f8, .12f),
            surfaceContainer = tinted(0xffeceef4, .12f),
            surfaceContainerHigh = raised, surfaceContainerHighest = raised,
            onSurface = Color(0xff191c21), onBackground = Color(0xff191c21),
            onSurfaceVariant = Color(0xff474c55)
        )
    }
    val fg = Color(0xfff2f3f6)
    val bg = if (oled) Rgb.BLACK else ctx.getColor(android.R.color.system_neutral1_900)
    val card = if (oled) 0xff17181a.toInt() else ctx.getColor(android.R.color.system_neutral2_800)
    val secondary = ctx.getColor(android.R.color.system_accent2_700)
    val bar = if (oled) 0xff101113.toInt() else tone(midpoint(bg, card), secondary, .10f)
    val raised = if (oled) Color(0xff27292d) else Color(tone(card, fg.toArgb(), .085f))
    val navFill = if (Build.VERSION.SDK_INT >= 34)
        ctx.getColor(android.R.color.system_secondary_container_dark) else secondary
    val navInk = if (Build.VERSION.SDK_INT >= 34)
        ctx.getColor(android.R.color.system_on_secondary_container_dark)
        else ctx.getColor(android.R.color.system_accent2_100)
    val forecast = ctx.getColor(android.R.color.system_accent1_800)
    return dynamicDarkColorScheme(ctx).copy(
        primary = Color(accent), onPrimary = Color(forecast), surfaceTint = Color(accent),
        primaryContainer = Color(tone(forecast, ink.toArgb(), .22f)),
        onPrimaryContainer = Color(ctx.getColor(android.R.color.system_accent1_100)),
        secondaryContainer = Color(navFill), onSecondaryContainer = Color(navInk),
        tertiaryContainer = Color(ctx.getColor(android.R.color.system_accent2_800)),
        onTertiaryContainer = Color(ctx.getColor(android.R.color.system_accent2_100)),
        background = Color(bg), surface = Color(bg),
        surfaceContainerLow = Color(bar), surfaceContainer = Color(card),
        surfaceContainerHigh = raised, surfaceContainerHighest = raised,
        onSurface = fg, onBackground = fg, onSurfaceVariant = Color(0xffc1c7ce)
    )
}
