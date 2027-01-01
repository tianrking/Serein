package eu.w0x7ce.serein.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import eu.w0x7ce.serein.i18n.LocalSereinLanguageTag
import eu.w0x7ce.serein.i18n.LocalSereinStrings
import eu.w0x7ce.serein.i18n.SereinStringPackRegistry
import eu.w0x7ce.serein.model.SereinThemeId
import java.util.Locale

@Immutable
data class SereinPalette(
    val themeId: SereinThemeId,
    val defaultName: String,
    val defaultSubtitle: String,
    val swatchLight: Color,
    val swatchAccent: Color,
    val canvas: Color,
    val card: Color,
    val recessed: Color,
    val secondary: Color,
    val hairline: Color,
    val cardBorder: Color,
    val ink: Color,
    val muted: Color,
    val accent: Color,
    val onAccent: Color,
    val success: Color,
    val warning: Color,
    val error: Color,
    val washTop: Color,
    val isDark: Boolean
)

object SereinPalettes {

    val Daylight = SereinPalette(
        themeId = SereinThemeId.DAYLIGHT,
        defaultName = "Daylight",
        defaultSubtitle = "Porcelain white with crisp Apple blue",
        swatchLight = Color(0xFFFFFFFF),
        swatchAccent = Color(0xFF0071E3),
        canvas = Color(0xFFF5F5F7),
        card = Color(0xFFFFFFFF),
        recessed = Color(0xFFEFEFF4),
        secondary = Color(0xFFEBEBF0),
        hairline = Color(0xFFD9D9E0),
        cardBorder = Color(0xFFE2E2E8),
        ink = Color(0xFF1D1D1F),
        muted = Color(0xFF6E6E73),
        accent = Color(0xFF0071E3),
        onAccent = Color(0xFFFFFFFF),
        success = Color(0xFF34C759),
        warning = Color(0xFFD97706),
        error = Color(0xFFE53935),
        washTop = Color(0xFFFFFFFF),
        isDark = false
    )

    val Midnight = SereinPalette(
        themeId = SereinThemeId.MIDNIGHT,
        defaultName = "Midnight",
        defaultSubtitle = "Quiet obsidian dark with translucent ice blue",
        swatchLight = Color(0xFF12141A),
        swatchAccent = Color(0xFF4DA3FF),
        canvas = Color(0xFF0A0B0E),
        card = Color(0xFF16181F),
        recessed = Color(0xFF101218),
        secondary = Color(0xFF22252F),
        hairline = Color(0xFF2E323E),
        cardBorder = Color(0xFF232630),
        ink = Color(0xFFF5F5F7),
        muted = Color(0xFF8E929E),
        accent = Color(0xFF4DA3FF),
        onAccent = Color(0xFF0A0B0E),
        success = Color(0xFF30D158),
        warning = Color(0xFFF59E0B),
        error = Color(0xFFFF5A5F),
        washTop = Color(0xFF18263A),
        isDark = true
    )

    val Rose = SereinPalette(
        themeId = SereinThemeId.ROSE,
        defaultName = "Rose",
        defaultSubtitle = "Twilight blush mist with warm rose crimson",
        swatchLight = Color(0xFFF8D7E2),
        swatchAccent = Color(0xFFC44569),
        canvas = Color(0xFFFAF4F6),
        card = Color(0xFFFFFFFF),
        recessed = Color(0xFFF4E9ED),
        secondary = Color(0xFFF0E1E7),
        hairline = Color(0xFFE6D3DB),
        cardBorder = Color(0xFFEBDADF),
        ink = Color(0xFF2D1B22),
        muted = Color(0xFF856672),
        accent = Color(0xFFC44569),
        onAccent = Color(0xFFFFFFFF),
        success = Color(0xFFC44569),
        warning = Color(0xFFC97A2B),
        error = Color(0xFFC0392B),
        washTop = Color(0xFFF8D0DF),
        isDark = false
    )

    val Azure = SereinPalette(
        themeId = SereinThemeId.AZURE,
        defaultName = "Azure",
        defaultSubtitle = "Breezy coastal sky with luminous ultramarine",
        swatchLight = Color(0xFFD5E8FB),
        swatchAccent = Color(0xFF1B6FD8),
        canvas = Color(0xFFF2F7FC),
        card = Color(0xFFFFFFFF),
        recessed = Color(0xFFE7F0FA),
        secondary = Color(0xFFE1ECF7),
        hairline = Color(0xFFCEDEEE),
        cardBorder = Color(0xFFD9E6F4),
        ink = Color(0xFF142334),
        muted = Color(0xFF5E748B),
        accent = Color(0xFF1B6FD8),
        onAccent = Color(0xFFFFFFFF),
        success = Color(0xFF1B6FD8),
        warning = Color(0xFFC97A2B),
        error = Color(0xFFD64545),
        washTop = Color(0xFFCBE4FD),
        isDark = false
    )

    val Lavender = SereinPalette(
        themeId = SereinThemeId.LAVENDER,
        defaultName = "Lavender",
        defaultSubtitle = "Soft lilac haze with serene iris violet",
        swatchLight = Color(0xFFE2D9F8),
        swatchAccent = Color(0xFF6D4CD6),
        canvas = Color(0xFFF6F3FB),
        card = Color(0xFFFFFFFF),
        recessed = Color(0xFFEDE8F6),
        secondary = Color(0xFFE6E0F2),
        hairline = Color(0xFFD9D0EC),
        cardBorder = Color(0xFFE2DAF2),
        ink = Color(0xFF221A36),
        muted = Color(0xFF6F648A),
        accent = Color(0xFF6D4CD6),
        onAccent = Color(0xFFFFFFFF),
        success = Color(0xFF6D4CD6),
        warning = Color(0xFFC97A2B),
        error = Color(0xFFD6455D),
        washTop = Color(0xFFDCD0FA),
        isDark = false
    )

    val Sage = SereinPalette(
        themeId = SereinThemeId.SAGE,
        defaultName = "Sage",
        defaultSubtitle = "After-rain mist with balanced emerald green",
        swatchLight = Color(0xFFD5EFE3),
        swatchAccent = Color(0xFF2A8865),
        canvas = Color(0xFFF3F7F5),
        card = Color(0xFFFFFFFF),
        recessed = Color(0xFFE8F0EC),
        secondary = Color(0xFFE0EBE5),
        hairline = Color(0xFFCEDFD6),
        cardBorder = Color(0xFFD8E6DF),
        ink = Color(0xFF192B23),
        muted = Color(0xFF5D746A),
        accent = Color(0xFF2A8865),
        onAccent = Color(0xFFFFFFFF),
        success = Color(0xFF2A8865),
        warning = Color(0xFFB87B24),
        error = Color(0xFFC84B4B),
        washTop = Color(0xFFC7EEDB),
        isDark = false
    )

    val all: List<SereinPalette> = listOf(Daylight, Midnight, Rose, Azure, Lavender, Sage)

    fun forId(themeId: SereinThemeId): SereinPalette = when (themeId) {
        SereinThemeId.DAYLIGHT -> Daylight
        SereinThemeId.MIDNIGHT -> Midnight
        SereinThemeId.ROSE -> Rose
        SereinThemeId.AZURE -> Azure
        SereinThemeId.LAVENDER -> Lavender
        SereinThemeId.SAGE -> Sage
    }
}

val LocalSereinPalette = staticCompositionLocalOf { SereinPalettes.Daylight }

private val SereinTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.5).sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.3).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = (-0.2).sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 21.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp
    )
)

@Composable
fun SereinTheme(
    themeId: SereinThemeId,
    languageTag: String = SereinStringPackRegistry.SYSTEM_TAG,
    content: @Composable () -> Unit
) {
    val configuration = LocalConfiguration.current
    val systemLocale = remember(configuration) {
        configuration.locales.get(0) ?: Locale.getDefault()
    }
    val registryVersion by SereinStringPackRegistry.registryVersion.collectAsState()
    val resolvedStrings = remember(languageTag, systemLocale, registryVersion) {
        SereinStringPackRegistry.resolve(languageTag, systemLocale)
    }
    val layoutDirection = if (resolvedStrings.languageSpec.isRtl) {
        LayoutDirection.Rtl
    } else {
        LayoutDirection.Ltr
    }

    val target = SereinPalettes.forId(themeId)
    val animSpec = tween<Color>(durationMillis = 280)

    val canvas by animateColorAsState(target.canvas, animSpec, label = "canvas")
    val card by animateColorAsState(target.card, animSpec, label = "card")
    val recessed by animateColorAsState(target.recessed, animSpec, label = "recessed")
    val secondary by animateColorAsState(target.secondary, animSpec, label = "secondary")
    val hairline by animateColorAsState(target.hairline, animSpec, label = "hairline")
    val cardBorder by animateColorAsState(target.cardBorder, animSpec, label = "cardBorder")
    val ink by animateColorAsState(target.ink, animSpec, label = "ink")
    val muted by animateColorAsState(target.muted, animSpec, label = "muted")
    val accent by animateColorAsState(target.accent, animSpec, label = "accent")
    val onAccent by animateColorAsState(target.onAccent, animSpec, label = "onAccent")
    val success by animateColorAsState(target.success, animSpec, label = "success")
    val washTop by animateColorAsState(target.washTop, animSpec, label = "washTop")

    val animatedPalette = target.copy(
        canvas = canvas,
        card = card,
        recessed = recessed,
        secondary = secondary,
        hairline = hairline,
        cardBorder = cardBorder,
        ink = ink,
        muted = muted,
        accent = accent,
        onAccent = onAccent,
        success = success,
        washTop = washTop
    )

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val activity = view.context.findActivity()
            if (activity != null) {
                val controller = WindowCompat.getInsetsController(activity.window, view)
                controller.isAppearanceLightStatusBars = !target.isDark
                controller.isAppearanceLightNavigationBars = !target.isDark
            }
        }
    }

    val colorScheme = if (target.isDark) {
        darkColorScheme(
            primary = animatedPalette.accent,
            onPrimary = animatedPalette.onAccent,
            background = animatedPalette.canvas,
            onBackground = animatedPalette.ink,
            surface = animatedPalette.card,
            onSurface = animatedPalette.ink,
            surfaceVariant = animatedPalette.secondary,
            onSurfaceVariant = animatedPalette.muted,
            outline = animatedPalette.hairline,
            error = animatedPalette.error
        )
    } else {
        lightColorScheme(
            primary = animatedPalette.accent,
            onPrimary = animatedPalette.onAccent,
            background = animatedPalette.canvas,
            onBackground = animatedPalette.ink,
            surface = animatedPalette.card,
            onSurface = animatedPalette.ink,
            surfaceVariant = animatedPalette.secondary,
            onSurfaceVariant = animatedPalette.muted,
            outline = animatedPalette.hairline,
            error = animatedPalette.error
        )
    }

    CompositionLocalProvider(
        LocalSereinPalette provides animatedPalette,
        LocalSereinStrings provides resolvedStrings,
        LocalSereinLanguageTag provides resolvedStrings.languageSpec.tag,
        LocalLayoutDirection provides layoutDirection
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = SereinTypography,
            content = content
        )
    }
}

/**
 * Whisper-soft top poetic watercolor atmospheric wash matching the 6 curated themes.
 */
@Composable
fun SereinAtmosphericWash(modifier: Modifier = Modifier) {
    val palette = LocalSereinPalette.current
    val topAlpha = when (palette.themeId) {
        SereinThemeId.DAYLIGHT -> 0.90f
        SereinThemeId.MIDNIGHT -> 0.55f
        else -> 0.52f
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(340.dp)
            .background(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.0f to palette.washTop.copy(alpha = topAlpha),
                        0.62f to palette.washTop.copy(alpha = topAlpha * 0.25f),
                        1.0f to Color.Transparent
                    ),
                    center = Offset(540f, -120f),
                    radius = 980f
                )
            )
    )
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
