package com.lexiang.tv.tool.ui

import android.content.Context
import android.content.res.Configuration
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** How the theme is chosen: follow the OS, or pin scheme A (bright) / B (dark). */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** A complete color set. Every screen reads colors through [Ink], which resolves against the active palette. */
internal data class Palette(
    val bg: Color,
    val bgSoft: Color,
    val card: Color,
    val cardHigh: Color,
    val line: Color,
    val text: Color,
    val dim: Color,
    val faint: Color,
    val amber: Color,
    val amberSoft: Color,
    val mint: Color,
    val blue: Color,
    val red: Color,
    val violet: Color,
)

/** Scheme A - soft white surfaces, warm orange for what to press, green for what worked. */
private val LightPalette = Palette(
    bg = Color(0xFFF5F6F8),
    bgSoft = Color(0xFFEEF1F5),
    card = Color(0xFFFFFFFF),
    cardHigh = Color(0xFFFBFBFD),
    line = Color(0xFFE4E8EF),
    text = Color(0xFF1D2433),
    dim = Color(0xFF596478),
    faint = Color(0xFF909AA9),
    amber = Color(0xFFF2701D),
    amberSoft = Color(0xFFD26316),
    mint = Color(0xFF12996A),
    blue = Color(0xFF2D6BE0),
    red = Color(0xFFDC4A4A),
    violet = Color(0xFF7555D8),
)

/** Scheme B - dark glass surfaces, same warm orange accent, brighter semantic colors. */
private val DarkPalette = Palette(
    bg = Color(0xFF0F1419),
    bgSoft = Color(0xFF191E2B),
    card = Color(0xFF202434),
    cardHigh = Color(0xFF272C3D),
    line = Color(0xFF33384A),
    text = Color(0xFFF3F4F7),
    dim = Color(0xFFC2C7D6),
    faint = Color(0xFF8B90A0),
    amber = Color(0xFFFF8A3D),
    amberSoft = Color(0xFFFFA96B),
    mint = Color(0xFF4ADE9E),
    blue = Color(0xFF7FA8FF),
    red = Color(0xFFF08A8A),
    violet = Color(0xFFA78BFA),
)

/** Theme state and persistence. Both states are snapshot-backed so every [Ink] read recomposes on change. */
object ThemeSettings {
    private const val PREFS = "theme"
    private const val KEY_MODE = "mode"

    private val modeState = mutableStateOf(ThemeMode.SYSTEM)
    val mode: State<ThemeMode> get() = modeState

    private val systemDarkState = mutableStateOf(false)

    /** True when the palette currently on screen is the dark scheme. */
    val isDark: Boolean get() = resolved() === DarkPalette

    /** Load the persisted choice at app start, before the first composition. */
    fun load(context: Context) {
        val saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_MODE, ThemeMode.SYSTEM.name)
        modeState.value = runCatching { ThemeMode.valueOf(saved ?: ThemeMode.SYSTEM.name) }
            .getOrDefault(ThemeMode.SYSTEM)
        val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
            Configuration.UI_MODE_NIGHT_YES
        systemDarkState.value = night
    }

    fun set(context: Context, mode: ThemeMode) {
        modeState.value = mode
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_MODE, mode.name).apply()
    }

    /** Keep the OS night-mode state current; called from composition as a side effect. */
    fun setSystemDark(dark: Boolean) {
        if (systemDarkState.value != dark) systemDarkState.value = dark
    }

    internal fun resolved(): Palette = when (modeState.value) {
        ThemeMode.SYSTEM -> if (systemDarkState.value) DarkPalette else LightPalette
        ThemeMode.LIGHT -> LightPalette
        ThemeMode.DARK -> DarkPalette
    }
}

/** Color tokens. Properties resolve against the active palette so a switch repaints the whole app. */
object Ink {
    val bg: Color get() = ThemeSettings.resolved().bg
    val bgSoft: Color get() = ThemeSettings.resolved().bgSoft
    val card: Color get() = ThemeSettings.resolved().card
    val cardHigh: Color get() = ThemeSettings.resolved().cardHigh
    val line: Color get() = ThemeSettings.resolved().line
    val text: Color get() = ThemeSettings.resolved().text
    val dim: Color get() = ThemeSettings.resolved().dim
    val faint: Color get() = ThemeSettings.resolved().faint
    val amber: Color get() = ThemeSettings.resolved().amber
    val amberSoft: Color get() = ThemeSettings.resolved().amberSoft
    val mint: Color get() = ThemeSettings.resolved().mint
    val blue: Color get() = ThemeSettings.resolved().blue
    val red: Color get() = ThemeSettings.resolved().red
    val violet: Color get() = ThemeSettings.resolved().violet
}

val CardShape = RoundedCornerShape(22.dp)
val SmallShape = RoundedCornerShape(12.dp)

@Composable
fun Label(
    text: String,
    size: TextUnit = 14.sp,
    color: Color = Ink.text,
    weight: FontWeight = FontWeight.Normal,
    modifier: Modifier = Modifier,
    letterSpacing: TextUnit = 0.sp,
    align: TextAlign = TextAlign.Start,
    maxLines: Int = Int.MAX_VALUE,
    lineHeight: TextUnit = TextUnit.Unspecified,
) {
    BasicText(
        text = text,
        modifier = modifier,
        style = TextStyle(
            color = color,
            fontSize = size,
            fontWeight = weight,
            letterSpacing = letterSpacing,
            textAlign = align,
            lineHeight = lineHeight,
        ),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
fun Card(
    modifier: Modifier = Modifier,
    corner: Dp = 22.dp,
    glow: Boolean = false,
    content: @Composable () -> Unit,
) {
    Box(
        modifier
            .background(
                Brush.verticalGradient(listOf(Ink.card, Ink.cardHigh)),
                RoundedCornerShape(corner),
            )
            .border(
                1.dp,
                if (glow) Ink.amber.copy(alpha = 0.42f) else Ink.line.copy(alpha = 0.9f),
                RoundedCornerShape(corner),
            ),
    ) { content() }
}

@Composable
fun PrimaryButton(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    busy: Boolean = false,
    tone: Color = Ink.amber,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    val alpha = if (enabled && !busy) 1f else 0.4f
    Box(
        modifier
            .height(50.dp)
            .background(
                Brush.horizontalGradient(listOf(tone.copy(alpha = alpha), tone.copy(alpha = alpha * 0.78f))),
                shape,
            )
            .clickable(enabled = enabled && !busy, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (busy) {
                Spinner(color = Color.White, size = 16.dp)
                Spacer(Modifier.width(8.dp))
            }
            Label(text, size = 15.sp, weight = FontWeight.SemiBold, color = Color.White)
        }
    }
}

@Composable
fun GhostButton(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .height(50.dp)
            .background(Ink.cardHigh, RoundedCornerShape(16.dp))
            .border(1.dp, Ink.line, RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Label(text, size = 14.sp, color = if (enabled) Ink.text else Ink.faint, weight = FontWeight.Medium)
    }
}

@Composable
fun Pill(text: String, color: Color = Ink.mint, modifier: Modifier = Modifier) {
    Box(
        modifier
            .background(color.copy(alpha = 0.14f), RoundedCornerShape(50))
            .padding(horizontal = 9.dp, vertical = 4.dp),
    ) {
        Label(text, size = 11.sp, color = color, weight = FontWeight.Medium, letterSpacing = 0.2.sp)
    }
}

@Composable
fun SectionTitle(title: String, hint: String? = null, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(3.dp, 14.dp).background(Ink.amber, RoundedCornerShape(50)))
        Spacer(Modifier.width(8.dp))
        Label(title, size = 15.sp, weight = FontWeight.SemiBold)
        if (hint != null) {
            Spacer(Modifier.width(8.dp))
            Label(hint, size = 11.sp, color = Ink.faint)
        }
    }
}

@Composable
fun Divider(modifier: Modifier = Modifier, color: Color = Ink.line) {
    Box(modifier.fillMaxWidth().height(1.dp).background(color))
}

@Composable
fun Spinner(color: Color = Ink.amber, size: Dp = 20.dp) {
    val transition = rememberInfiniteTransition(label = "spin")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart),
        label = "angle",
    )
    Canvas(Modifier.size(size)) {
        val stroke = this.size.minDimension * 0.12f
        drawArc(
            color = color,
            startAngle = angle,
            sweepAngle = 280f,
            useCenter = false,
            topLeft = Offset(stroke, stroke),
            size = Size(this.size.width - stroke * 2, this.size.height - stroke * 2),
            style = Stroke(stroke, cap = StrokeCap.Round),
        )
    }
}

/** A thin bar with the used share filled. */
@Composable
fun UsageBar(used: Float, color: Color, modifier: Modifier = Modifier, height: Dp = 6.dp) {
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .background(Ink.line, RoundedCornerShape(50)),
    ) {
        Box(
            Modifier
                .fillMaxWidth(used.coerceIn(0.02f, 1f))
                .height(height)
                .background(
                    Brush.horizontalGradient(listOf(color, color.copy(alpha = 0.65f))),
                    RoundedCornerShape(50),
                ),
        )
    }
}

@Composable
fun CheckDot(checked: Boolean, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(7.dp)
    Box(
        modifier
            .size(22.dp)
            .background(if (checked) Ink.amber else Color.Transparent, shape)
            .border(1.5.dp, if (checked) Ink.amber else Ink.faint, shape),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) {
            Canvas(Modifier.size(13.dp)) {
                val w = size.width
                val p = Path().apply {
                    moveTo(w * 0.16f, w * 0.52f)
                    lineTo(w * 0.42f, w * 0.76f)
                    lineTo(w * 0.86f, w * 0.26f)
                }
                drawPath(p, Color.White, style = Stroke(w * 0.16f, cap = StrokeCap.Round))
            }
        }
    }
}

@Composable
fun GlyphIcon(
    glyph: Glyph,
    color: Color,
    size: Dp = 22.dp,
    modifier: Modifier = Modifier,
    strokeWidth: Float = 1.7f,
) {
    Canvas(modifier.size(size)) {
        val unit = this.size.minDimension / 24f
        drawGlyph(glyph, color, unit, strokeWidth)
    }
}

@Composable
fun GlyphBadge(
    glyph: Glyph,
    tint: Color,
    size: Dp = 40.dp,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .size(size)
            .background(tint.copy(alpha = 0.13f), RoundedCornerShape(size * 0.32f))
            .border(1.dp, tint.copy(alpha = 0.18f), RoundedCornerShape(size * 0.32f)),
        contentAlignment = Alignment.Center,
    ) {
        GlyphIcon(glyph, tint, size * 0.5f)
    }
}

enum class Glyph {
    Tv, Trash, Picture, Box, Grid, Remote, Bolt, Check, ArrowRight, ChevronLeft, ChevronRight,
    Up, Down, Refresh, Close, Search, Lock, Warning, Wifi, Power, Plus, Minus, Mute, Home, Back, Play, Link, Spark,
    Copy, Download, Shield, Git, Theme, Person, Heart, Monitor,
}

private fun DrawScope.drawGlyph(glyph: Glyph, color: Color, u: Float, sw: Float) {
    val stroke = sw * u
    fun rr(x: Float, y: Float, w: Float, h: Float, r: Float) =
        drawRoundRect(color, Offset(x * u, y * u), Size(w * u, h * u), CornerRadius(r * u), style = Stroke(stroke))
    fun line(x1: Float, y1: Float, x2: Float, y2: Float) =
        drawLine(color, Offset(x1 * u, y1 * u), Offset(x2 * u, y2 * u), stroke, StrokeCap.Round)

    when (glyph) {
        Glyph.Tv -> {
            rr(2.5f, 4.5f, 19f, 13f, 2.4f)
            line(9f, 20.5f, 15f, 20.5f)
            line(12f, 17.5f, 12f, 20.5f)
        }
        Glyph.Trash -> {
            line(4.5f, 7f, 19.5f, 7f)
            line(9.5f, 7f, 10.2f, 4.2f)
            line(14.5f, 7f, 13.8f, 4.2f)
            line(10.2f, 4.2f, 13.8f, 4.2f)
            rr(6.5f, 7f, 11f, 13f, 2f)
            line(10f, 10.5f, 10f, 16.5f)
            line(14f, 10.5f, 14f, 16.5f)
        }
        Glyph.Picture -> {
            rr(3f, 5f, 18f, 14f, 2.2f)
            drawCircle(color, 1.5f * u, Offset(8f * u, 10f * u))
            val p = Path().apply {
                moveTo(4.5f * u, 17.5f * u)
                lineTo(10f * u, 12f * u)
                lineTo(13.5f * u, 15.5f * u)
                lineTo(16f * u, 13.2f * u)
                lineTo(19.5f * u, 17.5f * u)
            }
            drawPath(p, color, style = Stroke(stroke, cap = StrokeCap.Round))
        }
        Glyph.Box -> {
            rr(4f, 8f, 16f, 12f, 2f)
            line(4f, 8f, 12f, 3.5f)
            line(20f, 8f, 12f, 3.5f)
            line(12f, 3.5f, 12f, 8f)
        }
        Glyph.Grid -> {
            val s = 6.2f * u
            listOf(4f to 4f, 13.8f to 4f, 4f to 13.8f, 13.8f to 13.8f).forEach { (x, y) ->
                rr(x, y, s / u, s / u, 1.8f)
            }
        }
        Glyph.Remote -> {
            rr(8f, 2.5f, 8f, 19f, 3.5f)
            drawCircle(color, 1.2f * u, Offset(12f * u, 7f * u))
            line(12f, 11f, 12f, 12.5f)
            line(12f, 15f, 12f, 16.5f)
        }
        Glyph.Bolt -> {
            val p = Path().apply {
                moveTo(13.5f * u, 2.5f * u)
                lineTo(5f * u, 13.5f * u)
                lineTo(11f * u, 13.5f * u)
                lineTo(10f * u, 21.5f * u)
                lineTo(19f * u, 10f * u)
                lineTo(13f * u, 10f * u)
                close()
            }
            drawPath(p, color, style = Stroke(stroke, cap = StrokeCap.Round))
        }
        Glyph.Check -> {
            val p = Path().apply {
                moveTo(4.5f * u, 12.5f * u)
                lineTo(9.5f * u, 17.5f * u)
                lineTo(19.5f * u, 6.5f * u)
            }
            drawPath(p, color, style = Stroke(stroke * 1.15f, cap = StrokeCap.Round))
        }
        Glyph.ArrowRight -> {
            line(4f, 12f, 19f, 12f)
            line(13.5f, 6.5f, 19f, 12f)
            line(13.5f, 17.5f, 19f, 12f)
        }
        Glyph.ChevronLeft -> {
            line(15f, 5f, 8.5f, 12f)
            line(15f, 19f, 8.5f, 12f)
        }
        Glyph.ChevronRight -> {
            line(9f, 5f, 15.5f, 12f)
            line(9f, 19f, 15.5f, 12f)
        }
        Glyph.Up -> {
            line(5f, 15f, 12f, 8f)
            line(19f, 15f, 12f, 8f)
        }
        Glyph.Down -> {
            line(5f, 9f, 12f, 16f)
            line(19f, 9f, 12f, 16f)
        }
        Glyph.Refresh -> {
            drawArc(
                color, startAngle = 40f, sweepAngle = 280f, useCenter = false,
                topLeft = Offset(4f * u, 4f * u), size = Size(16f * u, 16f * u),
                style = Stroke(stroke, cap = StrokeCap.Round),
            )
            line(16.5f, 2.8f, 16.5f, 7.2f)
            line(16.5f, 7.2f, 12.2f, 7.2f)
        }
        Glyph.Close -> {
            line(6f, 6f, 18f, 18f)
            line(18f, 6f, 6f, 18f)
        }
        Glyph.Search -> {
            drawCircle(color, 6f * u, Offset(10.5f * u, 10.5f * u), style = Stroke(stroke))
            line(15.2f, 15.2f, 20f, 20f)
        }
        Glyph.Lock -> {
            rr(5f, 10.5f, 14f, 10f, 2.4f)
            drawArc(
                color, startAngle = 180f, sweepAngle = 180f, useCenter = false,
                topLeft = Offset(8f * u, 4.5f * u), size = Size(8f * u, 11f * u),
                style = Stroke(stroke, cap = StrokeCap.Round),
            )
        }
        Glyph.Warning -> {
            val p = Path().apply {
                moveTo(12f * u, 3f * u)
                lineTo(21.5f * u, 20f * u)
                lineTo(2.5f * u, 20f * u)
                close()
            }
            drawPath(p, color, style = Stroke(stroke))
            line(12f, 9f, 12f, 13.8f)
            drawCircle(color, 1.1f * u, Offset(12f * u, 17f * u))
        }
        Glyph.Wifi -> {
            drawArc(color, 205f, 130f, false, Offset(2.5f * u, 2f * u), Size(19f * u, 19f * u), style = Stroke(stroke, cap = StrokeCap.Round))
            drawArc(color, 215f, 110f, false, Offset(6.5f * u, 6.5f * u), Size(11f * u, 11f * u), style = Stroke(stroke, cap = StrokeCap.Round))
            drawCircle(color, 1.4f * u, Offset(12f * u, 18.5f * u))
        }
        Glyph.Power -> {
            drawArc(
                color, startAngle = -60f, sweepAngle = 300f, useCenter = false,
                topLeft = Offset(4f * u, 5f * u), size = Size(16f * u, 16f * u),
                style = Stroke(stroke, cap = StrokeCap.Round),
            )
            line(12f, 2.5f, 12f, 10f)
        }
        Glyph.Plus -> {
            line(12f, 5f, 12f, 19f)
            line(5f, 12f, 19f, 12f)
        }
        Glyph.Minus -> line(5f, 12f, 19f, 12f)
        Glyph.Mute -> {
            val p = Path().apply {
                moveTo(4f * u, 9.5f * u)
                lineTo(8f * u, 9.5f * u)
                lineTo(13f * u, 5f * u)
                lineTo(13f * u, 19f * u)
                lineTo(8f * u, 14.5f * u)
                lineTo(4f * u, 14.5f * u)
                close()
            }
            drawPath(p, color, style = Stroke(stroke, cap = StrokeCap.Round))
            line(16f, 9f, 21f, 15f)
            line(21f, 9f, 16f, 15f)
        }
        Glyph.Home -> {
            val p = Path().apply {
                moveTo(4f * u, 11f * u)
                lineTo(12f * u, 4f * u)
                lineTo(20f * u, 11f * u)
                lineTo(20f * u, 20f * u)
                lineTo(4f * u, 20f * u)
                close()
            }
            drawPath(p, color, style = Stroke(stroke, cap = StrokeCap.Round))
        }
        Glyph.Back -> {
            line(19f, 12f, 5f, 12f)
            line(10.5f, 6.5f, 5f, 12f)
            line(10.5f, 17.5f, 5f, 12f)
        }
        Glyph.Play -> {
            val p = Path().apply {
                moveTo(7f * u, 4.5f * u)
                lineTo(19.5f * u, 12f * u)
                lineTo(7f * u, 19.5f * u)
                close()
            }
            drawPath(p, color, style = Stroke(stroke, cap = StrokeCap.Round))
        }
        Glyph.Link -> {
            drawArc(color, 120f, 200f, false, Offset(2.5f * u, 7f * u), Size(11f * u, 10f * u), style = Stroke(stroke, cap = StrokeCap.Round))
            drawArc(color, -60f, 200f, false, Offset(10.5f * u, 7f * u), Size(11f * u, 10f * u), style = Stroke(stroke, cap = StrokeCap.Round))
        }
        Glyph.Spark -> {
            val p = Path().apply {
                moveTo(12f * u, 3f * u)
                lineTo(13.8f * u, 10.2f * u)
                lineTo(21f * u, 12f * u)
                lineTo(13.8f * u, 13.8f * u)
                lineTo(12f * u, 21f * u)
                lineTo(10.2f * u, 13.8f * u)
                lineTo(3f * u, 12f * u)
                lineTo(10.2f * u, 10.2f * u)
                close()
            }
            drawPath(p, color, style = Stroke(stroke, cap = StrokeCap.Round))
        }
        Glyph.Copy -> {
            rr(8.5f, 2.5f, 12f, 12f, 2.4f)
            rr(3.5f, 9.5f, 12f, 12f, 2.4f)
        }
        Glyph.Download -> {
            line(12f, 3f, 12f, 15f)
            line(7f, 10f, 12f, 15f)
            line(17f, 10f, 12f, 15f)
            line(4f, 19.5f, 20f, 19.5f)
        }
        Glyph.Shield -> {
            val p = Path().apply {
                moveTo(12f * u, 2.5f * u)
                lineTo(20f * u, 5.5f * u)
                lineTo(20f * u, 12f * u)
                lineTo(12f * u, 21.5f * u)
                lineTo(4f * u, 12f * u)
                lineTo(4f * u, 5.5f * u)
                close()
            }
            drawPath(p, color, style = Stroke(stroke, cap = StrokeCap.Round))
            line(8.5f, 12f, 11f, 14.5f)
            line(11f, 14.5f, 16f, 9.5f)
        }
        Glyph.Git -> {
            drawCircle(color, 2.2f * u, Offset(5f * u, 5f * u), style = Stroke(stroke))
            drawCircle(color, 2.2f * u, Offset(5f * u, 19f * u), style = Stroke(stroke))
            drawCircle(color, 2.2f * u, Offset(19f * u, 10f * u), style = Stroke(stroke))
            line(5f, 7.2f, 5f, 16.8f)
            line(7f, 5.6f, 16.8f, 9f)
        }
        Glyph.Theme -> {
            drawCircle(color, 9f * u, Offset(12f * u, 12f * u), style = Stroke(stroke))
            drawArc(color, -90f, 180f, true, Offset(3f * u, 3f * u), Size(18f * u, 18f * u))
        }
        Glyph.Person -> {
            drawCircle(color, 3.6f * u, Offset(12f * u, 8f * u), style = Stroke(stroke))
            drawArc(color, 190f, 160f, false, Offset(4f * u, 12f * u), Size(16f * u, 15f * u), style = Stroke(stroke, cap = StrokeCap.Round))
        }
        Glyph.Heart -> {
            val p = Path().apply {
                moveTo(12f * u, 20f * u)
                cubicTo(2f * u, 13f * u, 4f * u, 5f * u, 12f * u, 9.5f * u)
                cubicTo(20f * u, 5f * u, 22f * u, 13f * u, 12f * u, 20f * u)
                close()
            }
            drawPath(p, color, style = Stroke(stroke, cap = StrokeCap.Round))
        }
        Glyph.Monitor -> {
            rr(2.5f, 4f, 19f, 13f, 2.2f)
            line(12f, 17f, 12f, 20.5f)
            line(7.5f, 20.5f, 16.5f, 20.5f)
        }
    }
}
