package dev.ray.odinturbo.ui.theme

import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * Chunky slider: bordered track filled with [accent] up to the value, square yellow thumb
 * with a hard shadow. Snaps to whole numbers ([step]). Tap or drag anywhere on it,
 * or use D-pad left/right while it has the focus.
 */
@Composable
fun BrutalSlider(
    value: Float,
    onChange: (Float) -> Unit,
    range: ClosedFloatingPointRange<Float>,
    step: Float = 1f,
    accent: Color = Brutal.Orange,
    modifier: Modifier = Modifier,
) {
    val current by rememberUpdatedState(value)
    val change by rememberUpdatedState(onChange)
    val thumbW = 30.dp
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    fun snap(v: Float) = ((v - range.start) / step).roundToInt() * step + range.start

    Box(
        modifier
            .fillMaxWidth()
            .height(52.dp)
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(current, range)
                setProgress { target -> change(snap(target.coerceIn(range))); true }
            }
            .onKeyEvent { e ->
                val dir = when (e.key) { Key.DirectionLeft -> -1; Key.DirectionRight -> 1; else -> return@onKeyEvent false }
                if (e.type == KeyEventType.KeyDown) {
                    val v = snap((current + dir * step).coerceIn(range))
                    if (v != current) change(v)
                }
                true // left/right never leave the slider; up/down do
            }
            .focusable(interactionSource = source)
            .pointerInput(range) {
                fun valueAt(x: Float): Float {
                    val tw = thumbW.toPx()
                    val frac = ((x - tw / 2) / (size.width - tw)).coerceIn(0f, 1f)
                    return snap(range.start + frac * (range.endInclusive - range.start))
                }
                detectTapGestures { change(valueAt(it.x)) }
            }
            .pointerInput(range) {
                fun valueAt(x: Float): Float {
                    val tw = thumbW.toPx()
                    val frac = ((x - tw / 2) / (size.width - tw)).coerceIn(0f, 1f)
                    return snap(range.start + frac * (range.endInclusive - range.start))
                }
                detectHorizontalDragGestures { ch, _ ->
                    ch.consume()
                    val v = valueAt(ch.position.x)
                    if (v != current) change(v)
                }
            }
            .drawBehind {
                val tw = thumbW.toPx()
                val th = 34.dp.toPx()
                val trackH = 14.dp.toPx()
                val bw = 2.5.dp.toPx()
                val span = range.endInclusive - range.start
                val frac = if (span == 0f) 0f else ((value - range.start) / span).coerceIn(0f, 1f)
                val top = (size.height - trackH) / 2
                val left = tw / 2
                val trackW = size.width - tw
                val r = CornerRadius(trackH / 2)
                drawRoundRect(Brutal.Card, Offset(left, top), Size(trackW, trackH), r)
                drawRoundRect(accent, Offset(left, top), Size(trackW * frac, trackH), r)
                drawRoundRect(Brutal.Ink, Offset(left + bw / 2, top + bw / 2), Size(trackW - bw, trackH - bw), r, style = Stroke(bw))
                // thumb with hard shadow
                val cx = left + trackW * frac
                val tTop = (size.height - th) / 2 - 2.dp.toPx()
                val s = 3.dp.toPx()
                val tr = CornerRadius(6.dp.toPx())
                drawRoundRect(Brutal.Ink, Offset(cx - tw / 2 + s, tTop + s), Size(tw, th), tr)
                drawRoundRect(Brutal.Yellow, Offset(cx - tw / 2, tTop), Size(tw, th), tr)
                drawRoundRect(Brutal.Ink, Offset(cx - tw / 2 + 1.5.dp.toPx(), tTop + 1.5.dp.toPx()),
                    Size(tw - 3.dp.toPx(), th - 3.dp.toPx()), tr, style = Stroke(3.dp.toPx()))
                if (focused) drawFocusRing(Brutal.Radius)
            },
    )
}
