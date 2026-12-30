package com.repmacro.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import android.content.Context
import android.os.Build
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.repmacro.app.data.AppFont
import com.repmacro.app.data.Background
import com.repmacro.app.data.Corners
import com.repmacro.app.data.Fonts
import com.repmacro.app.data.Look
import com.repmacro.app.data.Measures
import com.repmacro.app.data.PhoneFont
import com.repmacro.app.data.Role
import com.repmacro.app.data.Swatch
import com.repmacro.app.data.Theme
import com.repmacro.app.data.Volume
import com.repmacro.app.data.Wall
import java.io.File

/** Everything that changes with the chosen look but has no place in Material's color scheme. */
data class Palette(
    val calories: Color, val protein: Color, val fat: Color, val carbs: Color, val training: Color,
    val inset: Color, val tick: Color, val segment: Color,
    /** Body parts that aren't tracked, muscles that aren't trained, and the rest of the body behind a highlighted muscle. */
    val still: Color, val untrained: Color, val backdrop: Color,
    val low: Color, val growth: Color, val high: Color,
    /** Ticked. Always green, whatever the graphs look like. */
    val done: Color,
    /** Around checkboxes and choices; null for none. */
    val outline: Color? = null,
    /** Around cards that have the same color as the page; null for none. */
    val edge: Color? = null,
)

fun paletteFor(look: Look, dark: Boolean): Palette {
    fun c(r: Role) = look.colors.getValue(r).let { Color(if (dark) it.dark else it.light) }
    if (look.theme == Theme.OLED) return paletteFor(look.copy(theme = Theme.STANDARD), true).copy(inset = Color(0xFF1C1C1C), segment = Color(0xFF4A4A4A), edge = Color(0xFF303030))
    return if (dark) Palette(
        c(Role.CALORIES), c(Role.PROTEIN), c(Role.FAT), c(Role.CARBS), c(Role.TRAINING),
        inset = Color(0xFF2E2E2E), tick = Color(0xFF9A9A9A), segment = Color(0xFF555555),
        still = Color(0xFF2A2A2A), untrained = Color(0xFF3D3D3D), backdrop = Color(0xFF454545),
        low = Color(0xFF3D8BFF), growth = Color(0xFF3FCB6B), high = Color(0xFFFFC91F), done = Color(Swatch.GREEN.dark),
        outline = Color(0xFFF5F5F5).takeIf { look.outlines },
    ) else Palette(
        c(Role.CALORIES), c(Role.PROTEIN), c(Role.FAT), c(Role.CARBS), c(Role.TRAINING),
        inset = Color(0xFFE9E9ED), tick = Color(0xFF77777E), segment = Color.White,
        still = Color(0xFFDCDCE1), untrained = Color(0xFFC6C6CD), backdrop = Color(0xFFBDBDC5),
        low = Color(0xFF2F6FDE), growth = Color(0xFF159447), high = Color(0xFFB07700), done = Color(Swatch.GREEN.light),
        outline = Color(0xFF161618).takeIf { look.outlines },
    )
}

/**
 * The palette on screen. Each color always means the same thing: calories, protein, fat, carbs or training.
 * Snapshot state rather than a composition local, because charts read it while drawing.
 */
object Hue {
    private var p by mutableStateOf(paletteFor(Look(), true))
    internal fun use(palette: Palette) { if (p != palette) p = palette }

    val calories get() = p.calories
    val protein get() = p.protein
    val fat get() = p.fat
    val carbs get() = p.carbs
    val training get() = p.training
    val inset get() = p.inset
    val tick get() = p.tick
    val segment get() = p.segment
    val still get() = p.still
    val backdrop get() = p.backdrop
    val done get() = p.done
    val outline get() = p.outline
    val edge get() = p.edge

    fun zone(z: Volume.Zone) = when (z) {
        Volume.Zone.NONE -> p.untrained
        Volume.Zone.LOW -> p.low
        Volume.Zone.GROWTH -> p.growth
        Volume.Zone.HIGH -> p.high
    }
}

/** Numbers are shown in these units everywhere. */
val LocalMeasures = compositionLocalOf { Measures.METRIC }

val LocalTheme = staticCompositionLocalOf { Theme.STANDARD }

fun isDark(look: Look, phoneIsDark: Boolean) = if (look.theme == Theme.OLED) true else when (look.background) {
    Background.SYSTEM -> phoneIsDark
    Background.LIGHT -> false
    else -> true
}

private fun on(c: Color) = if (c.luminance() > 0.35f) Color.Black else Color.White

/** The page behind everything. */
fun pageColor(look: Look, dark: Boolean) = when (look.theme) {
    Theme.OLED -> Color.Black
    Theme.ONE_UI -> if (dark) Color.Black else Color(0xFFF6F6F6)
    Theme.STANDARD -> if (!dark) Color(0xFFF3F3F6) else if (look.background == Background.BLACK) Color.Black else Color(0xFF0E0E0E)
}

fun accentFor(look: Look, dark: Boolean, context: Context) = when {
    look.wallpaper && Build.VERSION.SDK_INT >= 31 -> (if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)).primary
    look.accent != null -> Color(if (dark) look.accent.dark else look.accent.light)
    else -> plainAccent(look.theme, dark)
}

/** Samsung's blue is a little deeper here in light mode, so that white text on it stays readable. */
fun plainAccent(theme: Theme, dark: Boolean) =
    if (theme == Theme.ONE_UI) Color(if (dark) 0xFF387AFF else 0xFF0B6FE0) else if (dark) Color.White else Color(0xFF161618)

fun schemeFor(look: Look, dark: Boolean, accent: Color): ColorScheme {
    val black = look.background == Background.BLACK
    val base = if (dark) darkColorScheme(
        secondary = Color(0xFFC8C8C8), onSecondary = Color.Black, secondaryContainer = Color(0xFF3A3A3A), onSecondaryContainer = Color.White,
        background = if (black) Color.Black else Color(0xFF0E0E0E), onBackground = Color(0xFFF5F5F5),
        surface = if (black) Color.Black else Color(0xFF0E0E0E), onSurface = Color(0xFFF5F5F5),
        surfaceVariant = Color(0xFF2E2E2E), onSurfaceVariant = Color(0xFFA6A6A6),
        surfaceContainerLowest = if (black) Color(0xFF161616) else Color(0xFF1F1F1F), surfaceContainerLow = Color(0xFF1F1F1F),
        surfaceContainer = if (black) Color(0xFF0A0A0A) else Color(0xFF1A1A1A), surfaceContainerHigh = Color(0xFF262626), surfaceContainerHighest = Color(0xFF2E2E2E),
        outline = Color(0xFF6E6E6E), outlineVariant = Color(0xFF333333),
        inverseSurface = Color(0xFFF0F0F0), inverseOnSurface = Color(0xFF191919), inversePrimary = Color(0xFF1B55B8),
        error = Color(0xFFFF8080), onError = Color.Black,
    ) else lightColorScheme(
        secondary = Color(0xFF4A4A50), onSecondary = Color.White, secondaryContainer = Color(0xFFDDDDE3), onSecondaryContainer = Color(0xFF161618),
        background = Color(0xFFF3F3F6), onBackground = Color(0xFF161618), surface = Color(0xFFF3F3F6), onSurface = Color(0xFF161618),
        surfaceVariant = Color(0xFFE9E9ED), onSurfaceVariant = Color(0xFF5C5C63),
        surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White, surfaceContainer = Color.White,
        surfaceContainerHigh = Color(0xFFECECF0), surfaceContainerHighest = Color(0xFFE9E9ED),
        outline = Color(0xFF85858C), outlineVariant = Color(0xFFDFDFE4),
        inverseSurface = Color(0xFF2A2A2D), inverseOnSurface = Color(0xFFF3F3F6), inversePrimary = Color(0xFF9CC0FF),
        error = Color(0xFFB3261E), onError = Color.White,
    )
    val page = pageColor(look, dark)
    val styled = when (look.theme) {
        Theme.STANDARD -> base
        // The grays of Samsung's own apps: black or light gray pages with cards that stand out just enough.
        Theme.ONE_UI -> if (dark) base.copy(
            background = page, surface = page, onBackground = Color(0xFFFAFAFA), onSurface = Color(0xFFFAFAFA), onSurfaceVariant = Color(0xFF999999),
            surfaceContainerLowest = Color(0xFF171717), surfaceContainerLow = Color(0xFF171717), surfaceContainer = Color(0xFF1F1F1F), outlineVariant = Color(0xFF2D2D2D), error = Color(0xFFF76F68),
        ) else base.copy(
            background = page, surface = page, onBackground = Color(0xFF010101), onSurface = Color(0xFF010101), onSurfaceVariant = Color(0xFF666666),
            surfaceContainerLowest = Color(0xFFFCFCFC), surfaceContainerLow = Color(0xFFFCFCFC), surfaceContainer = Color(0xFFFCFCFC), outlineVariant = Color(0xFFE4E4E4), error = Color(0xFFCF2A21),
        )
        // Nothing but black, so these pixels stay off. Thin lines take over from gray cards.
        Theme.OLED -> base.copy(
            background = page, surface = page, surfaceVariant = Color(0xFF1C1C1C), secondaryContainer = Color(0xFF2A2A2A),
            surfaceContainerLowest = Color.Black, surfaceContainerLow = Color.Black, surfaceContainer = Color.Black,
            surfaceContainerHigh = Color(0xFF141414), surfaceContainerHighest = Color(0xFF1C1C1C), outlineVariant = Color(0xFF303030),
        )
    }
    // Small grey words and thin lines get a little stronger when there is something behind them.
    val grey = if (look.wall == Wall.NONE) styled.onSurfaceVariant else if (dark) Color(0xFFC8C8C8) else Color(0xFF424246)
    val line = if (look.wall == Wall.NONE) styled.outlineVariant else if (dark) Color(0x52FFFFFF) else Color(0x47000000)
    return styled.copy(onSurfaceVariant = grey, outlineVariant = line, primary = accent, onPrimary = on(accent), primaryContainer = accent, onPrimaryContainer = on(accent), tertiary = accent, onTertiary = on(accent), surfaceTint = accent)
}

@OptIn(ExperimentalTextApi::class)
private fun weights(font: (FontWeight, FontVariation.Settings) -> Font) =
    FontFamily(listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map { font(it, FontVariation.Settings(FontVariation.weight(it.weight))) })

/** [font] as stored in [Look.font]. Anything that can't be loaded falls back to DM Sans. */
@OptIn(ExperimentalTextApi::class)
fun familyFor(context: Context, font: String): FontFamily {
    fun file(name: String, w: FontWeight) = Font("fonts/$name.ttf", context.assets, w)
    val asset = when (AppFont.entries.find { it.name == font }) {
        AppFont.PHONE -> return FontFamily.Default
        // These have a file per weight. Where one is missing, Android thickens the closest.
        AppFont.ALTE_HAAS -> return FontFamily(file("alte_haas_grotesk_regular", FontWeight.Normal), file("alte_haas_grotesk_bold", FontWeight.Bold))
        // Its lighter weights are too thin to read at this app's sizes.
        AppFont.WALKWAY -> return FontFamily(file("walkway_bold", FontWeight.Normal), file("walkway_ultrabold", FontWeight.Medium), file("walkway_black", FontWeight.SemiBold))
        AppFont.MAYONICE -> return FontFamily(file("mayonice", FontWeight.Normal))
        AppFont.ATKINSON -> "atkinson"
        AppFont.LEXEND -> "lexend"
        AppFont.NUNITO -> "nunito"
        AppFont.SPACE_GROTESK -> "space_grotesk"
        AppFont.LORA -> "lora"
        AppFont.DM_SANS -> "dm_sans"
        null -> {
            PhoneFont.parse(font)?.takeIf { it.present }?.let { p ->
                val one = File(p.files.values.first())
                return if (Fonts.hasWeights(one)) weights { w, v -> Font(one, w, variationSettings = v) } else FontFamily(p.files.map { (w, f) -> Font(File(f), FontWeight(w)) })
            }
            val f = Fonts.file(context, font)
            if (Fonts.usable(f)) return if (Fonts.hasWeights(f)) weights { w, v -> Font(f, w, variationSettings = v) } else FontFamily(Font(f))
            "dm_sans"
        }
    }
    return weights { w, v -> Font("fonts/$asset.ttf", context.assets, w, variationSettings = v) }
}

private fun typeFor(family: FontFamily) = Typography().run {
    fun TextStyle.set(w: FontWeight? = null) = copy(fontFamily = family, letterSpacing = 0.sp, fontWeight = w ?: fontWeight)
    copy(
        displayMedium = displayMedium.set(FontWeight.Medium).copy(fontSize = 44.sp, lineHeight = 48.sp, letterSpacing = (-1).sp),
        displaySmall = displaySmall.set(FontWeight.Medium).copy(fontSize = 30.sp, lineHeight = 36.sp, letterSpacing = (-0.5).sp),
        headlineSmall = headlineSmall.set(FontWeight.SemiBold),
        titleLarge = titleLarge.set(FontWeight.SemiBold), titleMedium = titleMedium.set(FontWeight.SemiBold), titleSmall = titleSmall.set(FontWeight.SemiBold),
        bodyLarge = bodyLarge.set(), bodyMedium = bodyMedium.set(), bodySmall = bodySmall.set(),
        labelLarge = labelLarge.set(FontWeight.SemiBold), labelMedium = labelMedium.set(), labelSmall = labelSmall.set(),
    )
}

private fun shapesFor(c: Corners): Shapes {
    fun r(share: Float) = RoundedCornerShape((c.dp * share).dp)
    return Shapes(extraSmall = r(.5f), small = r(.67f), medium = r(.83f), large = r(1f), extraLarge = r(1.17f))
}

@Composable
fun MacroTheme(look: Look = Look(), content: @Composable () -> Unit) {
    val dark = isDark(look, isSystemInDarkTheme())
    val context = LocalContext.current
    val accent = remember(look, dark, context) { accentFor(look, dark, context) }
    Hue.use(remember(look, dark) { paletteFor(look, dark) })
    MaterialTheme(remember(look, dark, accent) { schemeFor(look, dark, accent) }, typography = remember(look.font) { typeFor(familyFor(context, look.font)) }, shapes = remember(look.corners) { shapesFor(look.corners) }) {
        CompositionLocalProvider(LocalTheme provides look.theme, LocalPanelAlpha provides if (look.wall == Wall.NONE) 1f else .92f, content = content)
    }
}
