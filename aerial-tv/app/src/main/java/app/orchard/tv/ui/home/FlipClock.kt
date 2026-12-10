package app.orchard.tv.ui.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.BasicText
import app.orchard.tv.ui.theme.Motion
import app.orchard.tv.ui.theme.Type
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import kotlin.math.roundToInt

/** How wide and tall one digit card of the flip clock is. Four cards and a colon fit a 960dp TV. */
internal val FlipCardWidth = 128.dp
internal val FlipCardHeight = 184.dp
internal val FlipClockWidth = 572.dp
internal val FlipClockHeight = 240.dp

/** How long the top half takes to fall, then the bottom half to fall into place. */
private const val FLIP_MS = 560

/**
 * The clock screensaver's flipping clock: each digit is a split card, its top half turning over on
 * the minute while the next digit's bottom half follows it down. All ten glyphs are rasterised once
 * and cached; a frame is a handful of [Canvas.drawImage] calls, which matters on the cheaper TVs
 * where drawing large live text every frame showed as jagged or slow (HomeChrome.softwareText).
 *
 * Time is ticked here rather than taken from Home's half-minute [now]: a flip a few seconds late
 * reads as a broken clock. The 12/24 choice comes from the same [timeText] Home uses.
 */
@Composable
internal fun FlipClock(now: LocalDateTime, modifier: Modifier = Modifier) {
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L - System.currentTimeMillis() % 1000L)
            tick++
        }
    }
    // The screensaver's [now] only tells it which minute's scene to show; the digits tick here.
    val shown = remember(tick) { if (tick == 0) now else LocalDateTime.now() }
    val text = timeText(shown)
    val digits = remember(text) {
        val raw = text.filter { it.isDigit() }
        if (raw.length == 3) "0$raw" else raw.padStart(4, '0')
    }
    val blink = shown.second % 2 == 0

    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            digits.forEachIndexed { index, digit ->
                if (index == 2) FlipColon(blink)
                FlipDigit(digit - '0')
                if (index < digits.lastIndex) Spacer(Modifier.width(8.dp))
            }
        }
        BasicText(
            dateText(shown),
            style = Type.ClockDate.copy(color = Color.White.copy(alpha = 0.86f), textAlign = TextAlign.Center),
            modifier = Modifier.padding(top = 20.dp),
        )
    }
}

/** The two dots between the hours and the minutes, dimmed on alternate seconds. */
@Composable
private fun FlipColon(blink: Boolean) {
    val alpha = if (blink) 0.95f else 0.3f
    Canvas(Modifier.size(40.dp, FlipCardHeight)) {
        val r = 6.dp.toPx()
        drawCircle(Color.White.copy(alpha = alpha), radius = r, center = Offset(size.width / 2f, size.height * 0.38f))
        drawCircle(Color.White.copy(alpha = alpha), radius = r, center = Offset(size.width / 2f, size.height * 0.62f))
    }
}

/** One split card. [value] changes on the minute; the old top half falls, then the new bottom half. */
@Composable
private fun FlipDigit(value: Int) {
    var previous by remember { mutableIntStateOf(value) }
    val flip = remember { Animatable(1f) }
    val progress by flip.asState()
    LaunchedEffect(value) {
        if (previous != value) {
            flip.snapTo(0f)
            flip.animateTo(1f, tween(FLIP_MS, easing = Motion.EaseInOut))
            previous = value
        }
    }
    val old = previous
    val new = value
    Canvas(
        Modifier
            .size(FlipCardWidth, FlipCardHeight)
            .clip(RoundedCornerShape(12.dp)),
    ) {
        val w = size.width
        val h = size.height
        val mid = h / 2f
        // Two shades, as the two plates of a real flip clock, with a dark seam between them.
        drawRect(Color(0xFF272D39), topLeft = Offset.Zero, size = Size(w, mid))
        drawRect(Color(0xFF1B202A), topLeft = Offset(0f, mid), size = Size(w, h - mid))
        drawRect(Color.Black.copy(alpha = 0.8f), topLeft = Offset(0f, mid - 1.dp.toPx()), size = Size(w, 2.dp.toPx()))

        val bitmap = digitBitmaps[new]
        val srcHalf = IntSize(bitmap.width, bitmap.height / 2)
        val dstHalf = IntSize(w.roundToInt(), mid.roundToInt())
        // The new top is uncovered as the old one turns away; the old bottom stays until the new
        // one lands on it. At p = 0 the turning half covers the new top completely.
        drawImage(bitmap, srcOffset = IntOffset.Zero, srcSize = srcHalf, dstSize = dstHalf)
        drawImage(
            digitBitmaps[if (progress >= 1f) new else old],
            srcOffset = IntOffset(0, bitmap.height / 2), srcSize = srcHalf,
            dstOffset = IntOffset(0, mid.roundToInt()), dstSize = dstHalf,
        )
        if (progress < 1f) {
            val fallingTop = progress < 0.5f
            val open = if (fallingTop) 1f - progress * 2f else (progress - 0.5f) * 2f
            val shown = if (fallingTop) old else new
            val y = if (fallingTop) 0f else mid
            withTransform({
                translate(0f, mid)
                scale(1f, open.coerceAtLeast(0.0001f))
                translate(0f, -mid)
            }) {
                drawImage(
                    digitBitmaps[shown],
                    srcOffset = IntOffset(0, if (fallingTop) 0 else bitmap.height / 2), srcSize = srcHalf,
                    dstOffset = IntOffset(0, y.roundToInt()), dstSize = dstHalf,
                )
                // The turning plate darkens as it stands on edge.
                drawRect(
                    Color.Black.copy(alpha = (1f - open) * 0.5f),
                    topLeft = Offset(0f, y), size = Size(w, mid),
                )
            }
        }
    }
}

/** The glyphs, drawn once at a fixed size and scaled to the card by [Canvas.drawImage]. */
private val digitBitmaps: List<ImageBitmap> by lazy {
    val w = 256
    val h = 352
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
        textAlign = android.graphics.Paint.Align.CENTER
        textSize = 330f
    }
    (0..9).map { digit ->
        val bitmap = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
        val metrics = paint.fontMetrics
        android.graphics.Canvas(bitmap).drawText(
            digit.toString(), w / 2f, h / 2f - (metrics.ascent + metrics.descent) / 2f, paint,
        )
        bitmap.asImageBitmap()
    }
}
