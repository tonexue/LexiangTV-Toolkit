package com.lexiang.tv.tv.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.focusable

/**
 * The TV palette. A television is watched in a dim room from three metres away, so the app uses a
 * deep navy surface, bright text and one warm amber accent that is also the focus colour.
 */
object Tv {
    val bg = Color(0xFF0B0F19)
    val bgSoft = Color(0xFF121826)
    val card = Color(0xFF171F30)
    val cardHigh = Color(0xFF1F2940)
    val line = Color(0xFF2A3550)
    val text = Color(0xFFF5F7FB)
    val dim = Color(0xFFB9C2D6)
    val faint = Color(0xFF7C87A0)
    val amber = Color(0xFFFF8A3D)
    val amberSoft = Color(0xFFFFB06B)
    val mint = Color(0xFF3DDC97)
    val blue = Color(0xFF6FA8FF)
    val red = Color(0xFFFF6B6B)
    val violet = Color(0xFFA78BFA)
    val white = Color.White
}

val CardShape = RoundedCornerShape(20.dp)
val SmallShape = RoundedCornerShape(12.dp)

@Composable
fun Label(
    text: String,
    size: TextUnit = 14.sp,
    color: Color = Tv.text,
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

private val ACTIVATE_KEYS = setOf(
    Key.DirectionCenter,
    Key.Enter,
    Key.NumPadEnter,
    Key.Spacebar,
    Key.ButtonA,
)

/**
 * D-pad OK / Enter / Space activates the focused item.
 *
 * Fire on KeyDown, not KeyUp: on a TV remote the physical press-and-release can take 150-300 ms,
 * and waiting for the release makes every click feel laggy. A timestamp guard swallows the
 * auto-repeat events produced by holding a button, so one deliberate press still means one action.
 */
private fun handleKey(
    event: KeyEvent,
    enabled: Boolean,
    lastTrigger: Long,
    onTriggered: (Long) -> Unit,
    onClick: () -> Unit,
): Boolean {
    if (!enabled || event.key !in ACTIVATE_KEYS) return false
    if (event.type == KeyEventType.KeyDown) {
        val now = android.os.SystemClock.uptimeMillis()
        if (now - lastTrigger >= 260L) {
            onTriggered(now)
            onClick()
        }
        return true
    }
    if (event.type == KeyEventType.KeyUp) return true
    return false
}

/**
 * The one focusable surface every TV button and card uses. Focused items grow slightly and get a
 * thick amber outline so the remote user can always see where OK will land. Non-clickable surfaces
 * pass `onClick = null` and stay out of the focus path.
 */
@Composable
fun TvSurface(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    shape: Shape = CardShape,
    brush: Brush? = null,
    bgColor: Color = Tv.card,
    borderColor: Color = Tv.line,
    focusedBorder: Color = Tv.amber,
    focusScale: Float = 1.035f,
    focused: ((Boolean) -> Unit)? = null,
    contentAlignment: Alignment = Alignment.CenterStart,
    content: @Composable BoxScope.(focused: Boolean) -> Unit,
) {
    var isFocused by remember { mutableStateOf(false) }
    var lastTrigger by remember { mutableLongStateOf(0L) }
    val scale by animateFloatAsState(if (isFocused) focusScale else 1f, tween(100), label = "tvScale")
    val border by animateColorAsState(if (isFocused) focusedBorder else borderColor, tween(100), label = "tvBorder")
    val alpha = if (enabled) 1f else 0.42f
    val base = modifier
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
            this.alpha = alpha
        }
        .onFocusChanged {
            val now = it.isFocused
            if (now != isFocused) {
                isFocused = now
                focused?.invoke(now)
            }
        }
        .then(
            if (onClick != null) {
                Modifier
                    .focusable(enabled = enabled)
                    .onKeyEvent { event ->
                        handleKey(event, enabled, lastTrigger, { lastTrigger = it }, onClick)
                    }
                    .pointerInput(enabled, onClick) {
                        detectTapGestures { if (enabled) onClick() }
                    }
            } else Modifier
        )
        .clip(shape)
        .then(if (brush != null) Modifier.background(brush, shape) else Modifier.background(bgColor, shape))
        .border(if (isFocused) 3.dp else 1.dp, border, shape)
    Box(base, contentAlignment = contentAlignment) { content(isFocused) }
}

/** A focusable button. Primary buttons use the amber gradient; the rest stay on card colours. */
@Composable
fun TvButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = true,
    enabled: Boolean = true,
    glyph: Glyph? = null,
    tone: Color = Tv.amber,
    height: Dp = 46.dp,
    fontSize: TextUnit = 14.sp,
    busy: Boolean = false,
) {
    TvSurface(
        modifier = modifier.height(height),
        onClick = { if (!busy) onClick() },
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        brush = if (primary) Brush.horizontalGradient(listOf(tone, tone.copy(alpha = 0.82f))) else null,
        bgColor = if (primary) tone else Tv.cardHigh,
        borderColor = if (primary) tone else Tv.line,
        focusedBorder = if (primary) Color.White else Tv.amber,
        focusScale = 1.05f,
        contentAlignment = Alignment.Center,
    ) { focused ->
        Row(
            modifier = Modifier.padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (busy) {
                Spinner(color = if (primary) Color.White else Tv.amber, size = 16.dp)
                Spacer(Modifier.width(8.dp))
            } else if (glyph != null) {
                GlyphIcon(glyph, if (primary) Color.White else if (focused) Tv.amber else Tv.dim, 17.dp)
                Spacer(Modifier.width(7.dp))
            }
            Label(
                text,
                size = fontSize,
                weight = FontWeight.SemiBold,
                color = if (primary) Color.White else if (focused) Tv.text else Tv.dim,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun Pill(text: String, color: Color = Tv.mint, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.15f))
            .padding(horizontal = 9.dp, vertical = 3.dp),
    ) {
        Label(text, size = 10.sp, color = color, weight = FontWeight.Medium, letterSpacing = 0.2.sp, maxLines = 1)
    }
}

@Composable
fun SectionTitle(title: String, hint: String? = null, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(4.dp, 15.dp).background(Tv.amber, RoundedCornerShape(50)))
        Spacer(Modifier.width(8.dp))
        Label(title, size = 15.sp, weight = FontWeight.SemiBold)
        if (hint != null) {
            Spacer(Modifier.width(8.dp))
            Label(hint, size = 11.sp, color = Tv.faint, maxLines = 1)
        }
    }
}

@Composable
fun UsageBar(used: Float, color: Color, modifier: Modifier = Modifier, height: Dp = 7.dp) {
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(50))
            .background(Tv.line),
    ) {
        Box(
            Modifier
                .fillMaxWidth(used.coerceIn(0.02f, 1f))
                .height(height)
                .background(Brush.horizontalGradient(listOf(color, color.copy(alpha = 0.65f))), RoundedCornerShape(50)),
        )
    }
}

@Composable
fun Spinner(color: Color = Tv.amber, size: Dp = 20.dp) {
    val transition = androidx.compose.animation.core.rememberInfiniteTransition(label = "spin")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            tween(900, easing = androidx.compose.animation.core.LinearEasing),
            androidx.compose.animation.core.RepeatMode.Restart,
        ),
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

/** A round or rounded-square badge with a glyph inside. */
@Composable
fun GlyphBadge(glyph: Glyph, tint: Color, size: Dp = 40.dp, modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(size * 0.32f)) {
    Box(
        modifier
            .size(size)
            .clip(shape)
            .background(tint.copy(alpha = 0.14f))
            .border(1.dp, tint.copy(alpha = 0.22f), shape),
        contentAlignment = Alignment.Center,
    ) {
        GlyphIcon(glyph, tint, size * 0.52f)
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

enum class Glyph {
    Tv, Trash, Picture, Box, Grid, Remote, Bolt, Check, ArrowRight, ChevronLeft, ChevronRight,
    Up, Down, Refresh, Close, Search, Lock, Warning, Wifi, Power, Plus, Minus, Mute, Home, Back, Play, Link, Spark,
    Copy, Download, Upload, Shield, Git, Theme, Person, Heart, Monitor, Info,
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
            val s = 6.2f
            listOf(4f to 4f, 13.8f to 4f, 4f to 13.8f, 13.8f to 13.8f).forEach { (x, y) ->
                rr(x, y, s, s, 1.8f)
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
        Glyph.Upload -> {
            line(12f, 16f, 12f, 4f)
            line(7f, 9f, 12f, 4f)
            line(17f, 9f, 12f, 4f)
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
        Glyph.Info -> {
            drawCircle(color, 9f * u, Offset(12f * u, 12f * u), style = Stroke(stroke))
            line(12f, 11f, 12f, 17f)
            drawCircle(color, 1.1f * u, Offset(12f * u, 7.6f * u))
        }
    }
}

/** A card that holds static content (no focus). */
@Composable
fun TvCard(
    modifier: Modifier = Modifier,
    shape: Shape = CardShape,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Tv.card, Tv.cardHigh)), shape)
            .border(1.dp, Tv.line.copy(alpha = 0.9f), shape),
    ) { content() }
}
