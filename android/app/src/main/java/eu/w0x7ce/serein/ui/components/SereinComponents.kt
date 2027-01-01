package eu.w0x7ce.serein.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import eu.w0x7ce.serein.i18n.LocalSereinStrings
import eu.w0x7ce.serein.ui.theme.LocalSereinPalette
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Strips leading Unicode regional-indicator flag emojis so UI renders crisp CircularFlagIcon
 * without any emoji clutter.
 */
fun stripFlagEmojis(raw: String): String {
    val sb = StringBuilder()
    var i = 0
    while (i < raw.length) {
        val cp = raw.codePointAt(i)
        val charCount = Character.charCount(cp)
        val isRegionalIndicator = cp in 0x1F1E6..0x1F1FF
        val isMiscSymbol = cp in 0x1F300..0x1FAFF || cp == 0xFE0F || cp == 0x200D
        if (!isRegionalIndicator && !isMiscSymbol) {
            sb.appendCodePoint(cp)
        }
        i += charCount
    }
    return sb.toString().trim().ifEmpty { raw.trim() }
}

/**
 * Crisp Compose Canvas circular vector flags for 27 common regions with clean monogram disk
 * fallback for other ISO codes, framed with a delicate 0.5.dp ring.
 */
@Composable
fun CircularFlagIcon(
    countryCode: String,
    size: Dp = 32.dp,
    modifier: Modifier = Modifier
) {
    val palette = LocalSereinPalette.current
    val normalized = remember(countryCode) {
        when (val c = countryCode.trim().uppercase()) {
            "UK" -> "GB"
            else -> c.take(2).ifEmpty { "UN" }
        }
    }
    val supported = normalized in setOf(
        "JP", "US", "HK", "SG", "GB", "DE", "KR", "TW", "NL", "CA",
        "FR", "IT", "RU", "BE", "IE", "PL", "ID", "UA", "CH", "SE",
        "FI", "VN", "TH", "CN", "TR", "IN", "AU"
    )

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(if (supported) Color.White else palette.secondary),
        contentAlignment = Alignment.Center
    ) {
        if (supported) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                when (normalized) {
                    "JP" -> drawFlagJP()
                    "US" -> drawFlagUS()
                    "HK" -> drawFlagHK()
                    "SG" -> drawFlagSG()
                    "GB" -> drawFlagGB()
                    "DE" -> drawFlagDE()
                    "KR" -> drawFlagKR()
                    "TW" -> drawFlagTW()
                    "NL" -> drawFlagNL()
                    "CA" -> drawFlagCA()
                    "FR" -> drawVTricolor(Color(0xFF0055A4), Color(0xFFFFFFFF), Color(0xFFEF4135))
                    "IT" -> drawVTricolor(Color(0xFF009246), Color(0xFFFFFFFF), Color(0xFFCE2B37))
                    "BE" -> drawVTricolor(Color(0xFF151515), Color(0xFFFDDA24), Color(0xFFEF3340))
                    "IE" -> drawVTricolor(Color(0xFF169B62), Color(0xFFFFFFFF), Color(0xFFFF883E))
                    "RU" -> drawHTricolor(Color(0xFFFFFFFF), Color(0xFF0039A6), Color(0xFFD52B1E))
                    "PL" -> drawHBicolor(Color(0xFFFFFFFF), Color(0xFFDC143C))
                    "ID" -> drawHBicolor(Color(0xFFFF0000), Color(0xFFFFFFFF))
                    "UA" -> drawHBicolor(Color(0xFF0057B7), Color(0xFFFFD700))
                    "CH" -> drawFlagCH()
                    "SE" -> drawNordicCross(Color(0xFF006AA7), Color(0xFFFECC00))
                    "FI" -> drawNordicCross(Color(0xFFFFFFFF), Color(0xFF003580))
                    "VN" -> drawFlagSolidStar(Color(0xFFDA251D), Color(0xFFFFFF00))
                    "TH" -> drawFlagTH()
                    "CN" -> drawFlagCN()
                    "TR" -> drawFlagTR()
                    "IN" -> drawFlagIN()
                    "AU" -> drawFlagAU()
                }
            }
        } else {
            Text(
                text = normalized,
                color = palette.muted,
                fontSize = (size.value * 0.34f).sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace,
                maxLines = 1
            )
        }

        // Delicate 0.5.dp outer ring
        Box(
            modifier = Modifier
                .fillMaxSize()
                .border(
                    width = 0.5.dp,
                    color = if (palette.isDark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.12f),
                    shape = CircleShape
                )
        )
    }
}

private fun DrawScope.drawFlagJP() {
    drawRect(Color(0xFFFFFFFF))
    drawCircle(
        color = Color(0xFFBC002D),
        radius = size.minDimension * 0.28f,
        center = center
    )
}

private fun DrawScope.drawFlagUS() {
    val stripeHeight = size.height / 13f
    for (i in 0 until 13) {
        drawRect(
            color = if (i % 2 == 0) Color(0xFFB22234) else Color(0xFFFFFFFF),
            topLeft = Offset(0f, i * stripeHeight),
            size = Size(size.width, stripeHeight + 0.5f)
        )
    }
    val cantonW = size.width * 0.52f
    val cantonH = stripeHeight * 7f
    drawRect(
        color = Color(0xFF3C3B6E),
        topLeft = Offset.Zero,
        size = Size(cantonW, cantonH)
    )
    // Subtle crisp star dots
    val starColor = Color.White.copy(alpha = 0.92f)
    val dotR = size.minDimension * 0.025f
    for (row in 0 until 4) {
        for (col in 0 until 4) {
            val x = cantonW * (0.18f + col * 0.21f)
            val y = cantonH * (0.20f + row * 0.20f)
            drawCircle(starColor, radius = dotR, center = Offset(x, y))
        }
    }
}

private fun DrawScope.drawFlagHK() {
    drawRect(Color(0xFFDE2910))
    val r = size.minDimension * 0.22f
    val petalR = size.minDimension * 0.105f
    for (i in 0 until 5) {
        val angle = (i * 72.0 - 90.0) * PI / 180.0
        val px = center.x + (r * 0.72f * cos(angle)).toFloat()
        val py = center.y + (r * 0.72f * sin(angle)).toFloat()
        drawCircle(
            color = Color.White,
            radius = petalR,
            center = Offset(px, py)
        )
        drawCircle(
            color = Color(0xFFDE2910),
            radius = petalR * 0.22f,
            center = Offset(px, py)
        )
    }
    drawCircle(
        color = Color(0xFFDE2910),
        radius = size.minDimension * 0.045f,
        center = center
    )
}

private fun DrawScope.drawFlagSG() {
    drawRect(Color(0xFFEF3340), topLeft = Offset.Zero, size = Size(size.width, size.height * 0.5f))
    drawRect(Color(0xFFFFFFFF), topLeft = Offset(0f, size.height * 0.5f), size = Size(size.width, size.height * 0.5f))
    val crescentCenter = Offset(size.width * 0.34f, size.height * 0.27f)
    val crescentR = size.minDimension * 0.14f
    drawCircle(Color.White, radius = crescentR, center = crescentCenter)
    drawCircle(Color(0xFFEF3340), radius = crescentR * 0.85f, center = Offset(crescentCenter.x + crescentR * 0.38f, crescentCenter.y))
    val starRingCenter = Offset(size.width * 0.50f, size.height * 0.27f)
    val ringR = size.minDimension * 0.08f
    val dotR = size.minDimension * 0.022f
    for (i in 0 until 5) {
        val angle = (i * 72.0 - 90.0) * PI / 180.0
        drawCircle(
            color = Color.White,
            radius = dotR,
            center = Offset(
                starRingCenter.x + (ringR * cos(angle)).toFloat(),
                starRingCenter.y + (ringR * sin(angle)).toFloat()
            )
        )
    }
}

private fun DrawScope.drawFlagGB() {
    drawRect(Color(0xFF012169))
    val diagWhite = size.minDimension * 0.16f
    val diagRed = size.minDimension * 0.07f
    drawLine(Color.White, Offset(0f, 0f), Offset(size.width, size.height), strokeWidth = diagWhite)
    drawLine(Color.White, Offset(size.width, 0f), Offset(0f, size.height), strokeWidth = diagWhite)
    drawLine(Color(0xFFC8102E), Offset(0f, 0f), Offset(size.width, size.height), strokeWidth = diagRed)
    drawLine(Color(0xFFC8102E), Offset(size.width, 0f), Offset(0f, size.height), strokeWidth = diagRed)
    val crossWhite = size.minDimension * 0.28f
    val crossRed = size.minDimension * 0.16f
    drawLine(Color.White, Offset(center.x, 0f), Offset(center.x, size.height), strokeWidth = crossWhite)
    drawLine(Color.White, Offset(0f, center.y), Offset(size.width, center.y), strokeWidth = crossWhite)
    drawLine(Color(0xFFC8102E), Offset(center.x, 0f), Offset(center.x, size.height), strokeWidth = crossRed)
    drawLine(Color(0xFFC8102E), Offset(0f, center.y), Offset(size.width, center.y), strokeWidth = crossRed)
}

private fun DrawScope.drawFlagDE() {
    val h = size.height / 3f
    drawRect(Color(0xFF151515), topLeft = Offset(0f, 0f), size = Size(size.width, h + 0.5f))
    drawRect(Color(0xFFDD0000), topLeft = Offset(0f, h), size = Size(size.width, h + 0.5f))
    drawRect(Color(0xFFFFCE00), topLeft = Offset(0f, h * 2f), size = Size(size.width, h + 0.5f))
}

private fun DrawScope.drawFlagKR() {
    drawRect(Color(0xFFFFFFFF))
    val r = size.minDimension * 0.24f
    // Upper red, lower blue Taegeuk
    drawArc(
        color = Color(0xFFCD2E3A),
        startAngle = 180f,
        sweepAngle = 180f,
        useCenter = true,
        topLeft = Offset(center.x - r, center.y - r),
        size = Size(r * 2, r * 2)
    )
    drawArc(
        color = Color(0xFF0047A0),
        startAngle = 0f,
        sweepAngle = 180f,
        useCenter = true,
        topLeft = Offset(center.x - r, center.y - r),
        size = Size(r * 2, r * 2)
    )
    drawCircle(Color(0xFFCD2E3A), radius = r * 0.5f, center = Offset(center.x - r * 0.5f, center.y))
    drawCircle(Color(0xFF0047A0), radius = r * 0.5f, center = Offset(center.x + r * 0.5f, center.y))

    // 4 subtle corner trigram marks
    val barColor = Color(0xFF1D1D1F)
    val barStroke = size.minDimension * 0.042f
    val d = size.minDimension * 0.30f
    val len = size.minDimension * 0.08f
    drawLine(barColor, Offset(center.x - d - len, center.y - d + len), Offset(center.x - d + len, center.y - d - len), barStroke, StrokeCap.Round)
    drawLine(barColor, Offset(center.x + d - len, center.y - d - len), Offset(center.x + d + len, center.y - d + len), barStroke, StrokeCap.Round)
    drawLine(barColor, Offset(center.x - d - len, center.y + d - len), Offset(center.x - d + len, center.y + d + len), barStroke, StrokeCap.Round)
    drawLine(barColor, Offset(center.x + d - len, center.y + d + len), Offset(center.x + d + len, center.y + d - len), barStroke, StrokeCap.Round)
}

private fun DrawScope.drawFlagTW() {
    drawRect(Color(0xFFFE0000))
    val cantonW = size.width * 0.54f
    val cantonH = size.height * 0.54f
    drawRect(Color(0xFF000095), topLeft = Offset.Zero, size = Size(cantonW, cantonH))
    val sunCenter = Offset(cantonW * 0.56f, cantonH * 0.56f)
    val outerR = size.minDimension * 0.14f
    val innerR = size.minDimension * 0.08f
    for (i in 0 until 12) {
        val angle = (i * 30.0) * PI / 180.0
        drawLine(
            color = Color.White,
            start = sunCenter,
            end = Offset(
                sunCenter.x + (outerR * cos(angle)).toFloat(),
                sunCenter.y + (outerR * sin(angle)).toFloat()
            ),
            strokeWidth = size.minDimension * 0.028f,
            cap = StrokeCap.Round
        )
    }
    drawCircle(Color(0xFF000095), radius = innerR * 1.15f, center = sunCenter)
    drawCircle(Color.White, radius = innerR * 0.85f, center = sunCenter)
}

private fun DrawScope.drawFlagNL() {
    val h = size.height / 3f
    drawRect(Color(0xFFAE1C28), topLeft = Offset(0f, 0f), size = Size(size.width, h + 0.5f))
    drawRect(Color(0xFFFFFFFF), topLeft = Offset(0f, h), size = Size(size.width, h + 0.5f))
    drawRect(Color(0xFF21468B), topLeft = Offset(0f, h * 2f), size = Size(size.width, h + 0.5f))
}

private fun DrawScope.drawFlagCA() {
    val w = size.width
    drawRect(Color(0xFFD80621), topLeft = Offset.Zero, size = Size(w * 0.27f, size.height))
    drawRect(Color(0xFFFFFFFF), topLeft = Offset(w * 0.27f, 0f), size = Size(w * 0.46f, size.height))
    drawRect(Color(0xFFD80621), topLeft = Offset(w * 0.73f, 0f), size = Size(w * 0.27f, size.height))
    // Stylized minimal maple diamond/leaf
    val path = Path().apply {
        val r = size.minDimension * 0.17f
        moveTo(center.x, center.y - r)
        lineTo(center.x + r * 0.35f, center.y - r * 0.2f)
        lineTo(center.x + r * 0.95f, center.y - r * 0.15f)
        lineTo(center.x + r * 0.5f, center.y + r * 0.35f)
        lineTo(center.x + r * 0.12f, center.y + r * 0.35f)
        lineTo(center.x + r * 0.12f, center.y + r * 0.9f)
        lineTo(center.x - r * 0.12f, center.y + r * 0.9f)
        lineTo(center.x - r * 0.12f, center.y + r * 0.35f)
        lineTo(center.x - r * 0.5f, center.y + r * 0.35f)
        lineTo(center.x - r * 0.95f, center.y - r * 0.15f)
        lineTo(center.x - r * 0.35f, center.y - r * 0.2f)
        close()
    }
    drawPath(path, Color(0xFFD80621))
}

private fun DrawScope.drawVTricolor(left: Color, mid: Color, right: Color) {
    val w = size.width / 3f
    drawRect(left, Offset(0f, 0f), Size(w + 0.5f, size.height))
    drawRect(mid, Offset(w, 0f), Size(w + 0.5f, size.height))
    drawRect(right, Offset(w * 2f, 0f), Size(w + 0.5f, size.height))
}

private fun DrawScope.drawHTricolor(top: Color, mid: Color, bottom: Color) {
    val h = size.height / 3f
    drawRect(top, Offset(0f, 0f), Size(size.width, h + 0.5f))
    drawRect(mid, Offset(0f, h), Size(size.width, h + 0.5f))
    drawRect(bottom, Offset(0f, h * 2f), Size(size.width, h + 0.5f))
}

private fun DrawScope.drawHBicolor(top: Color, bottom: Color) {
    val h = size.height / 2f
    drawRect(top, Offset(0f, 0f), Size(size.width, h + 0.5f))
    drawRect(bottom, Offset(0f, h), Size(size.width, h + 0.5f))
}

private fun DrawScope.drawFlagCH() {
    drawRect(Color(0xFFFF0000))
    val bar = size.minDimension * 0.19f
    val half = size.minDimension * 0.28f
    drawLine(Color.White, Offset(center.x - half, center.y), Offset(center.x + half, center.y), bar)
    drawLine(Color.White, Offset(center.x, center.y - half), Offset(center.x, center.y + half), bar)
}

private fun DrawScope.drawNordicCross(bg: Color, cross: Color) {
    drawRect(bg)
    val w = size.minDimension * 0.19f
    drawLine(cross, Offset(size.width * 0.36f, 0f), Offset(size.width * 0.36f, size.height), w)
    drawLine(cross, Offset(0f, center.y), Offset(size.width, center.y), w)
}

private fun DrawScope.drawFlagSolidStar(bg: Color, starColor: Color) {
    drawRect(bg)
    drawCircle(starColor, radius = size.minDimension * 0.18f, center = center)
}

private fun DrawScope.drawFlagTH() {
    val h = size.height / 6f
    drawRect(Color(0xFFA51931), Offset(0f, 0f), Size(size.width, h + 0.5f))
    drawRect(Color(0xFFF4F5F8), Offset(0f, h), Size(size.width, h + 0.5f))
    drawRect(Color(0xFF2D2A4A), Offset(0f, h * 2f), Size(size.width, h * 2f + 0.5f))
    drawRect(Color(0xFFF4F5F8), Offset(0f, h * 4f), Size(size.width, h + 0.5f))
    drawRect(Color(0xFFA51931), Offset(0f, h * 5f), Size(size.width, h + 0.5f))
}

private fun DrawScope.drawFlagCN() {
    drawRect(Color(0xFFDE2910))
    val starColor = Color(0xFFFFDE00)
    drawCircle(starColor, radius = size.minDimension * 0.12f, center = Offset(size.width * 0.28f, size.height * 0.30f))
    val smallR = size.minDimension * 0.036f
    drawCircle(starColor, smallR, Offset(size.width * 0.45f, size.height * 0.18f))
    drawCircle(starColor, smallR, Offset(size.width * 0.52f, size.height * 0.26f))
    drawCircle(starColor, smallR, Offset(size.width * 0.52f, size.height * 0.37f))
    drawCircle(starColor, smallR, Offset(size.width * 0.45f, size.height * 0.45f))
}

private fun DrawScope.drawFlagTR() {
    drawRect(Color(0xFFE30A17))
    val c = Offset(size.width * 0.43f, center.y)
    val r = size.minDimension * 0.22f
    drawCircle(Color.White, r, c)
    drawCircle(Color(0xFFE30A17), r * 0.80f, Offset(c.x + r * 0.30f, c.y))
    drawCircle(Color.White, size.minDimension * 0.07f, Offset(size.width * 0.67f, center.y))
}

private fun DrawScope.drawFlagIN() {
    drawHTricolor(Color(0xFFFF9933), Color(0xFFFFFFFF), Color(0xFF138808))
    drawCircle(Color(0xFF000080), radius = size.minDimension * 0.11f, center = center, style = Stroke(width = size.minDimension * 0.03f))
}

private fun DrawScope.drawFlagAU() {
    drawRect(Color(0xFF00008B))
    val cw = size.width * 0.5f
    val ch = size.height * 0.5f
    drawLine(Color.White, Offset(0f, 0f), Offset(cw, ch), size.minDimension * 0.08f)
    drawLine(Color.White, Offset(cw, 0f), Offset(0f, ch), size.minDimension * 0.08f)
    drawLine(Color.White, Offset(cw / 2f, 0f), Offset(cw / 2f, ch), size.minDimension * 0.12f)
    drawLine(Color.White, Offset(0f, ch / 2f), Offset(cw, ch / 2f), size.minDimension * 0.12f)
    drawLine(Color(0xFFFF0000), Offset(cw / 2f, 0f), Offset(cw / 2f, ch), size.minDimension * 0.06f)
    drawLine(Color(0xFFFF0000), Offset(0f, ch / 2f), Offset(cw, ch / 2f), size.minDimension * 0.06f)
    val starR = size.minDimension * 0.045f
    drawCircle(Color.White, starR * 1.4f, Offset(size.width * 0.25f, size.height * 0.72f))
    drawCircle(Color.White, starR, Offset(size.width * 0.75f, size.height * 0.30f))
    drawCircle(Color.White, starR, Offset(size.width * 0.82f, size.height * 0.52f))
    drawCircle(Color.White, starR, Offset(size.width * 0.70f, size.height * 0.72f))
    drawCircle(Color.White, starR, Offset(size.width * 0.63f, size.height * 0.48f))
}

/**
 * Precision animated Apple-style tactile capsule toggle switch.
 */
@Composable
fun AppleToggleSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    small: Boolean = false,
    enabled: Boolean = true,
    useSuccessTrack: Boolean = true,
    modifier: Modifier = Modifier
) {
    val palette = LocalSereinPalette.current
    val trackW = if (small) 44.dp else 52.dp
    val trackH = if (small) 26.dp else 31.dp
    val thumbSize = if (small) 22.dp else 27.dp
    val pad = 2.dp
    val travel = trackW - thumbSize - pad * 2

    val trackColor by animateColorAsState(
        targetValue = if (checked) {
            if (useSuccessTrack) palette.success else palette.accent
        } else {
            palette.secondary
        },
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "swTrack"
    )

    val thumbOffset by animateDpAsState(
        targetValue = if (checked) travel else 0.dp,
        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
        label = "swThumb"
    )

    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .size(width = trackW, height = trackH)
            .clip(CircleShape)
            .background(trackColor)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Switch
            ) { onCheckedChange(!checked) }
            .padding(pad),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(thumbSize)
                .shadow(
                    elevation = 3.dp,
                    shape = CircleShape,
                    ambientColor = Color.Black.copy(alpha = 0.25f),
                    spotColor = Color.Black.copy(alpha = 0.28f)
                )
                .clip(CircleShape)
                .background(Color.White)
                .border(0.5.dp, Color.Black.copy(alpha = 0.06f), CircleShape)
        )
    }
}

/**
 * Serene Apple porcelain Inset Grouped Card with 0.5.dp hairline border and subtle elevation.
 */
@Composable
fun InsetGroupedCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 20.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = LocalSereinPalette.current
    val shape = RoundedCornerShape(cornerRadius)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = if (palette.isDark) 0.dp else 4.dp,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = 0.05f),
                spotColor = Color.Black.copy(alpha = 0.07f)
            ),
        shape = shape,
        color = palette.card,
        border = BorderStroke(0.5.dp, palette.cardBorder)
    ) {
        Column(modifier = Modifier.fillMaxWidth(), content = content)
    }
}

/**
 * Signature 0.5.dp Apple inset hairline divider.
 */
@Composable
fun InsetHairline(
    startIndent: Dp = 16.dp,
    modifier: Modifier = Modifier
) {
    val palette = LocalSereinPalette.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = startIndent)
            .height(0.5.dp)
            .background(palette.hairline.copy(alpha = 0.85f))
    )
}

/**
 * Quiet 2-way or 3-way Apple recessed segmented control.
 */
@Composable
fun AppleSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSereinPalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(palette.secondary)
            .padding(2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        options.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            val bg by animateColorAsState(
                targetValue = if (selected) palette.card else Color.Transparent,
                animationSpec = tween(180),
                label = "segBg"
            )
            val fg by animateColorAsState(
                targetValue = if (selected) palette.ink else palette.muted,
                animationSpec = tween(180),
                label = "segFg"
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(32.dp)
                    .then(
                        if (selected && !palette.isDark) {
                            Modifier.shadow(1.5.dp, RoundedCornerShape(10.dp), spotColor = Color.Black.copy(alpha = 0.10f))
                        } else Modifier
                    )
                    .clip(RoundedCornerShape(10.dp))
                    .background(bg)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onSelect(index) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    color = fg,
                    fontSize = 12.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Section label above an InsetGroupedCard.
 */
@Composable
fun SectionHeaderRow(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    val palette = LocalSereinPalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            color = palette.muted,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )
        if (trailing != null) {
            trailing()
        }
    }
}

/**
 * Apple-style translucent top bar for full-screen Push Subpages.
 */
@Composable
fun PushSubpageTopBar(
    title: String,
    cancelLabel: String? = null,
    doneLabel: String? = null,
    doneEnabled: Boolean = true,
    onCancel: () -> Unit,
    onDone: (() -> Unit)? = null
) {
    val palette = LocalSereinPalette.current
    val strings = LocalSereinStrings.current
    val resolvedCancel = cancelLabel ?: strings.common.cancel
    val resolvedDone = doneLabel ?: if (onDone != null) strings.common.save else null
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.card.copy(alpha = 0.94f))
            .statusBarsPadding()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .padding(horizontal = 18.dp)
        ) {
            Text(
                text = resolvedCancel,
                color = palette.muted,
                fontSize = 15.sp,
                fontWeight = FontWeight.Normal,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onCancel
                    )
                    .padding(vertical = 8.dp)
            )

            Text(
                text = title,
                color = palette.ink,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 72.dp)
            )

            if (resolvedDone != null && onDone != null) {
                Text(
                    text = resolvedDone,
                    color = if (doneEnabled) palette.accent else palette.muted.copy(alpha = 0.45f),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .clickable(
                            enabled = doneEnabled,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onDone
                        )
                        .padding(vertical = 8.dp)
                )
            }
        }
        InsetHairline(startIndent = 0.dp)
    }
}

/**
 * Clean Apple-style Google Play VpnService Prominent Disclosure modal.
 */
@Composable
fun VpnConsentDisclosureDialog(
    onDismiss: () -> Unit,
    onAccept: () -> Unit
) {
    val palette = LocalSereinPalette.current
    val strings = LocalSereinStrings.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 32.dp),
            shape = RoundedCornerShape(24.dp),
            color = palette.card,
            border = BorderStroke(0.5.dp, palette.cardBorder),
            shadowElevation = 18.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = strings.sheets.consentTitle,
                        color = palette.ink,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = strings.sheets.consentBody,
                        color = palette.muted,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        textAlign = TextAlign.Center
                    )
                }

                InsetHairline(startIndent = 0.dp)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = strings.sheets.consentDeny,
                            color = palette.muted,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Normal
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(0.5.dp)
                            .fillMaxHeight()
                            .background(palette.hairline)
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(onClick = onAccept),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = strings.sheets.consentAccept,
                            color = palette.accent,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

/**
 * Subtle disclosure chevron rendered cleanly on Canvas (zero material icon bloat).
 */
@Composable
fun AppleChevron(
    modifier: Modifier = Modifier,
    color: Color = LocalSereinPalette.current.muted.copy(alpha = 0.65f),
    size: Dp = 15.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val stroke = 1.6.dp.toPx()
        val path = Path().apply {
            moveTo(this@Canvas.size.width * 0.36f, this@Canvas.size.height * 0.22f)
            lineTo(this@Canvas.size.width * 0.66f, this@Canvas.size.height * 0.50f)
            lineTo(this@Canvas.size.width * 0.36f, this@Canvas.size.height * 0.78f)
        }
        drawPath(path, color = color, style = Stroke(width = stroke, cap = StrokeCap.Round))
    }
}

/**
 * Minimal checkmark drawn crisply on Canvas.
 */
@Composable
fun AppleCheckmark(
    modifier: Modifier = Modifier,
    color: Color = LocalSereinPalette.current.accent,
    size: Dp = 15.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val stroke = 2.dp.toPx()
        val path = Path().apply {
            moveTo(this@Canvas.size.width * 0.18f, this@Canvas.size.height * 0.52f)
            lineTo(this@Canvas.size.width * 0.42f, this@Canvas.size.height * 0.76f)
            lineTo(this@Canvas.size.width * 0.84f, this@Canvas.size.height * 0.26f)
        }
        drawPath(path, color = color, style = Stroke(width = stroke, cap = StrokeCap.Round))
    }
}

/**
 * Serein's minimalist dewdrop + protective arc brand emblem rendered crisply on Canvas.
 */
@Composable
fun SereinDewdropMark(
    modifier: Modifier = Modifier,
    tint: Color = LocalSereinPalette.current.accent,
    size: Dp = 28.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        // Protective upper arc
        drawArc(
            color = tint.copy(alpha = 0.55f),
            startAngle = 200f,
            sweepAngle = 140f,
            useCenter = false,
            topLeft = Offset(w * 0.08f, h * 0.08f),
            size = Size(w * 0.84f, h * 0.84f),
            style = Stroke(width = (size.value * 0.065f).dp.toPx(), cap = StrokeCap.Round)
        )
        // Minimal dewdrop silhouette
        val drop = Path().apply {
            moveTo(w * 0.50f, h * 0.25f)
            cubicTo(w * 0.50f, h * 0.25f, w * 0.74f, h * 0.54f, w * 0.74f, h * 0.68f)
            cubicTo(w * 0.74f, h * 0.82f, w * 0.63f, h * 0.90f, w * 0.50f, h * 0.90f)
            cubicTo(w * 0.37f, h * 0.90f, w * 0.26f, h * 0.82f, w * 0.26f, h * 0.68f)
            cubicTo(w * 0.26f, h * 0.54f, w * 0.50f, h * 0.25f, w * 0.50f, h * 0.25f)
            close()
        }
        drawPath(drop, color = tint)
    }
}

enum class SereinBadgeKind {
    LANGUAGE,
    SHIELD,
    WIFI,
    GLOBE,
    PULSE,
    SYNC,
    BACKUP,
    LOCK,
    QR_CODE,
    CLIPBOARD,
    PLUS_NODE,
    YAML_DOC,
    SPARKLE,
    TRASH,
    INFO
}

/**
 * Apple Settings-style tinted rounded-square container with crisp Canvas vector glyphs.
 */
@Composable
fun SettingBadgeIcon(
    kind: SereinBadgeKind,
    tint: Color,
    size: Dp = 30.dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.28f))
            .background(tint.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size * 0.54f)) {
            val w = this.size.width
            val h = this.size.height
            val s = Stroke(width = 1.65.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            when (kind) {
                SereinBadgeKind.LANGUAGE, SereinBadgeKind.GLOBE -> {
                    drawCircle(tint, radius = w * 0.44f, style = s)
                    drawOval(tint, topLeft = Offset(w * 0.28f, h * 0.06f), size = Size(w * 0.44f, h * 0.88f), style = s)
                    drawLine(tint, Offset(w * 0.08f, h * 0.5f), Offset(w * 0.92f, h * 0.5f), 1.4.dp.toPx(), StrokeCap.Round)
                }
                SereinBadgeKind.SHIELD -> {
                    val path = Path().apply {
                        moveTo(w * 0.5f, h * 0.06f)
                        lineTo(w * 0.88f, h * 0.22f)
                        lineTo(w * 0.88f, h * 0.52f)
                        cubicTo(w * 0.88f, h * 0.76f, w * 0.70f, h * 0.88f, w * 0.5f, h * 0.94f)
                        cubicTo(w * 0.30f, h * 0.88f, w * 0.12f, h * 0.76f, w * 0.12f, h * 0.52f)
                        lineTo(w * 0.12f, h * 0.22f)
                        close()
                    }
                    drawPath(path, color = tint, style = s)
                }
                SereinBadgeKind.WIFI -> {
                    drawArc(tint, 210f, 120f, false, Offset(w * 0.04f, h * 0.20f), Size(w * 0.92f, h * 0.92f), style = s)
                    drawArc(tint, 215f, 110f, false, Offset(w * 0.22f, h * 0.40f), Size(w * 0.56f, h * 0.56f), style = s)
                    drawCircle(tint, radius = w * 0.09f, center = Offset(w * 0.5f, h * 0.78f))
                }
                SereinBadgeKind.PULSE -> {
                    val path = Path().apply {
                        moveTo(w * 0.05f, h * 0.52f)
                        lineTo(w * 0.28f, h * 0.52f)
                        lineTo(w * 0.42f, h * 0.16f)
                        lineTo(w * 0.58f, h * 0.86f)
                        lineTo(w * 0.72f, h * 0.52f)
                        lineTo(w * 0.95f, h * 0.52f)
                    }
                    drawPath(path, tint, style = s)
                }
                SereinBadgeKind.SYNC -> {
                    drawArc(tint, 200f, 140f, false, Offset(w * 0.10f, h * 0.10f), Size(w * 0.80f, h * 0.80f), style = s)
                    drawArc(tint, 20f, 140f, false, Offset(w * 0.10f, h * 0.10f), Size(w * 0.80f, h * 0.80f), style = s)
                }
                SereinBadgeKind.BACKUP -> {
                    drawRoundRect(tint, Offset(w * 0.12f, h * 0.54f), Size(w * 0.76f, h * 0.34f), CornerRadius(3.dp.toPx(), 3.dp.toPx()), style = s)
                    drawLine(tint, Offset(w * 0.5f, h * 0.12f), Offset(w * 0.5f, h * 0.60f), 1.65.dp.toPx(), StrokeCap.Round)
                    drawLine(tint, Offset(w * 0.32f, h * 0.32f), Offset(w * 0.5f, h * 0.12f), 1.65.dp.toPx(), StrokeCap.Round)
                    drawLine(tint, Offset(w * 0.68f, h * 0.32f), Offset(w * 0.5f, h * 0.12f), 1.65.dp.toPx(), StrokeCap.Round)
                }
                SereinBadgeKind.LOCK -> {
                    drawRoundRect(tint, Offset(w * 0.16f, h * 0.44f), Size(w * 0.68f, h * 0.46f), CornerRadius(3.dp.toPx(), 3.dp.toPx()), style = s)
                    drawArc(tint, 180f, 180f, false, Offset(w * 0.28f, h * 0.12f), Size(w * 0.44f, h * 0.58f), style = s)
                }
                SereinBadgeKind.QR_CODE -> {
                    val corner = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
                    drawRoundRect(tint, Offset(w * 0.08f, h * 0.08f), Size(w * 0.34f, h * 0.34f), corner, style = s)
                    drawRoundRect(tint, Offset(w * 0.58f, h * 0.08f), Size(w * 0.34f, h * 0.34f), corner, style = s)
                    drawRoundRect(tint, Offset(w * 0.08f, h * 0.58f), Size(w * 0.34f, h * 0.34f), corner, style = s)
                    drawRect(tint, Offset(w * 0.62f, h * 0.62f), Size(w * 0.14f, h * 0.14f))
                    drawRect(tint, Offset(w * 0.78f, h * 0.78f), Size(w * 0.14f, h * 0.14f))
                }
                SereinBadgeKind.CLIPBOARD -> {
                    drawRoundRect(tint, Offset(w * 0.16f, h * 0.18f), Size(w * 0.68f, h * 0.72f), CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx()), style = s)
                    drawRoundRect(tint, Offset(w * 0.34f, h * 0.08f), Size(w * 0.32f, h * 0.16f), CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx()), style = s)
                }
                SereinBadgeKind.PLUS_NODE -> {
                    drawCircle(tint, radius = w * 0.42f, style = s)
                    drawLine(tint, Offset(w * 0.5f, h * 0.28f), Offset(w * 0.5f, h * 0.72f), 1.65.dp.toPx(), StrokeCap.Round)
                    drawLine(tint, Offset(w * 0.28f, h * 0.5f), Offset(w * 0.72f, h * 0.5f), 1.65.dp.toPx(), StrokeCap.Round)
                }
                SereinBadgeKind.YAML_DOC -> {
                    val doc = Path().apply {
                        moveTo(w * 0.20f, h * 0.08f)
                        lineTo(w * 0.60f, h * 0.08f)
                        lineTo(w * 0.82f, h * 0.30f)
                        lineTo(w * 0.82f, h * 0.92f)
                        lineTo(w * 0.20f, h * 0.92f)
                        close()
                    }
                    drawPath(doc, tint, style = s)
                    drawLine(tint, Offset(w * 0.34f, h * 0.52f), Offset(w * 0.68f, h * 0.52f), 1.4.dp.toPx(), StrokeCap.Round)
                    drawLine(tint, Offset(w * 0.34f, h * 0.70f), Offset(w * 0.60f, h * 0.70f), 1.4.dp.toPx(), StrokeCap.Round)
                }
                SereinBadgeKind.SPARKLE -> {
                    val star = Path().apply {
                        moveTo(w * 0.5f, h * 0.06f)
                        quadraticTo(w * 0.54f, h * 0.46f, w * 0.94f, h * 0.5f)
                        quadraticTo(w * 0.54f, h * 0.54f, w * 0.5f, h * 0.94f)
                        quadraticTo(w * 0.46f, h * 0.54f, w * 0.06f, h * 0.5f)
                        quadraticTo(w * 0.46f, h * 0.46f, w * 0.5f, h * 0.06f)
                        close()
                    }
                    drawPath(star, tint, style = s)
                }
                SereinBadgeKind.TRASH -> {
                    drawLine(tint, Offset(w * 0.14f, h * 0.26f), Offset(w * 0.86f, h * 0.26f), 1.65.dp.toPx(), StrokeCap.Round)
                    drawRoundRect(tint, Offset(w * 0.24f, h * 0.26f), Size(w * 0.52f, h * 0.64f), CornerRadius(2.dp.toPx(), 2.dp.toPx()), style = s)
                    drawLine(tint, Offset(w * 0.38f, h * 0.14f), Offset(w * 0.62f, h * 0.14f), 1.65.dp.toPx(), StrokeCap.Round)
                }
                SereinBadgeKind.INFO -> {
                    drawCircle(tint, radius = w * 0.44f, style = s)
                    drawCircle(tint, radius = w * 0.06f, center = Offset(w * 0.5f, h * 0.30f))
                    drawLine(tint, Offset(w * 0.5f, h * 0.46f), Offset(w * 0.5f, h * 0.72f), 1.65.dp.toPx(), StrokeCap.Round)
                }
            }
        }
    }
}

/**
 * Compact 52dp iOS-style translucent top navigation bar shared by all root tabs.
 * Maximizes screen real estate for nodes, rules, and live data instead of oversized headers.
 */
@Composable
fun CompactTopNavBar(
    title: String? = null,
    leading: (@Composable () -> Unit)? = null,
    center: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    val palette = LocalSereinPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.card.copy(alpha = 0.94f))
            .statusBarsPadding()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .padding(horizontal = 14.dp)
        ) {
            if (leading != null) {
                Box(modifier = Modifier.align(Alignment.CenterStart)) {
                    leading()
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 56.dp),
                contentAlignment = Alignment.Center
            ) {
                if (center != null) {
                    center()
                } else if (title != null) {
                    Text(
                        text = title,
                        color = palette.ink,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (trailing != null) {
                Box(modifier = Modifier.align(Alignment.CenterEnd)) {
                    trailing()
                }
            }
        }
        InsetHairline(startIndent = 0.dp)
    }
}

/**
 * Minimalist QR viewfinder icon for the Home top-left 1-tap scanner shortcut.
 */
@Composable
fun QrScanNavIcon(
    color: Color,
    size: Dp = 20.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val s = Stroke(width = 1.75.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val arm = w * 0.24f
        val pad = w * 0.08f
        drawPath(Path().apply {
            moveTo(pad, pad + arm); lineTo(pad, pad); lineTo(pad + arm, pad)
        }, color, style = s)
        drawPath(Path().apply {
            moveTo(w - pad - arm, pad); lineTo(w - pad, pad); lineTo(w - pad, pad + arm)
        }, color, style = s)
        drawPath(Path().apply {
            moveTo(pad, h - pad - arm); lineTo(pad, h - pad); lineTo(pad + arm, h - pad)
        }, color, style = s)
        drawPath(Path().apply {
            moveTo(w - pad - arm, h - pad); lineTo(w - pad, h - pad); lineTo(w - pad, h - pad - arm)
        }, color, style = s)
        drawLine(color, Offset(w * 0.26f, h * 0.5f), Offset(w * 0.74f, h * 0.5f), 1.6.dp.toPx(), StrokeCap.Round)
    }
}

/**
 * Minimalist iOS-style circled 'i' disclosure icon (like Shadowrocket node detail button).
 */
@Composable
fun InfoCircleIcon(
    color: Color = LocalSereinPalette.current.accent,
    size: Dp = 20.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        drawCircle(color = color, radius = w * 0.44f, style = Stroke(width = 1.4.dp.toPx()))
        drawCircle(color = color, radius = w * 0.065f, center = Offset(w * 0.5f, h * 0.31f))
        drawLine(color, Offset(w * 0.5f, h * 0.46f), Offset(w * 0.5f, h * 0.71f), 1.5.dp.toPx(), StrokeCap.Round)
    }
}

/**
 * Clean Apple-style two-button confirmation modal (used for destructive actions like deleting a profile).
 */
@Composable
fun AppleConfirmDialog(
    title: String,
    body: String,
    cancelLabel: String,
    confirmLabel: String,
    destructive: Boolean = true,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val palette = LocalSereinPalette.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 36.dp),
            shape = RoundedCornerShape(24.dp),
            color = palette.card,
            border = BorderStroke(0.5.dp, palette.cardBorder),
            shadowElevation = 18.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = title,
                        color = palette.ink,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = body,
                        color = palette.muted,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        textAlign = TextAlign.Center
                    )
                }
                InsetHairline(startIndent = 0.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = cancelLabel,
                            color = palette.muted,
                            fontSize = 15.sp
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(0.5.dp)
                            .fillMaxHeight()
                            .background(palette.hairline)
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(onClick = onConfirm),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = confirmLabel,
                            color = if (destructive) palette.error else palette.accent,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}
