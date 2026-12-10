package app.orchard.tv.ui.newhome

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.orchard.tv.R
import app.orchard.tv.system.MemoryBooster
import app.orchard.tv.ui.home.CornerClock
import app.orchard.tv.ui.theme.Type
import java.time.LocalDateTime
import kotlinx.coroutines.launch

/** How far the finger travels before letting go frees memory. */
private val SwipeDistance = 140.dp

/**
 * Home's corner clock, with a touch-only swipe to the right that frees memory. The arrows stay with
 * the remote: a right press is how focus walks the shelf, so only a finger starts this. A small
 * gauge under the clock follows the finger, and the result goes through Home's own notice line.
 */
@Composable
internal fun MemorySwipeClock(
    now: LocalDateTime,
    enabled: Boolean,
    onClean: suspend () -> MemoryBooster.Result,
    onDone: (String) -> Unit,
    modifier: Modifier = Modifier,
    clockModifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val swipePx = with(density) { SwipeDistance.toPx() }
    var progress by remember { mutableFloatStateOf(0f) }
    var cleaning by remember { mutableStateOf(false) }

    val label = when {
        cleaning -> stringResource(R.string.memory_cleaning)
        progress >= 1f -> stringResource(R.string.memory_swipe_ready)
        else -> stringResource(R.string.memory_swipe_hint)
    }

    Box(
        modifier.pointerInput(enabled) {
            if (!enabled) return@pointerInput
            detectHorizontalDragGestures(
                onHorizontalDrag = { change, amount ->
                    change.consume()
                    progress = (progress + amount / swipePx).coerceIn(0f, 1f)
                },
                onDragEnd = {
                    if (progress >= 1f && !cleaning) {
                        cleaning = true
                        scope.launch {
                            val result = onClean()
                            onDone(
                                if (result.freedMb > 0) {
                                    context.getString(R.string.memory_cleaned, result.freedMb, result.stopped)
                                } else {
                                    context.getString(R.string.memory_nothing)
                                },
                            )
                            cleaning = false
                            progress = 0f
                        }
                    } else if (!cleaning) {
                        progress = 0f
                    }
                },
                onDragCancel = { if (!cleaning) progress = 0f },
            )
        },
        contentAlignment = Alignment.TopStart,
    ) {
        CornerClock(now = now, modifier = clockModifier)
        if (progress > 0.02f || cleaning) {
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .offset(y = 40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.Black.copy(alpha = 0.62f))
                    .padding(horizontal = 12.dp, vertical = 7.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BasicText(label, style = Type.Callout.copy(color = Color.White), maxLines = 1)
                    if (!cleaning) {
                        Spacer(Modifier.width(10.dp))
                        Box(
                            Modifier
                                .width(48.dp)
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(Color.White.copy(alpha = 0.25f)),
                        ) {
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(Color.White)
                                    .graphicsLayer {
                                        transformOrigin = TransformOrigin(0f, 0.5f)
                                        scaleX = progress
                                    },
                            )
                        }
                    }
                }
            }
        }
    }
}
