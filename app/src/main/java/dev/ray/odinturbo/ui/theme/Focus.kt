package dev.ray.odinturbo.ui.theme

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** Thick violet frame over the element's own border; violet is used for nothing else. */
fun DrawScope.drawFocusRing(radius: Dp) {
    val out = 2.dp.toPx()
    val w = 6.dp.toPx()
    val inset = w / 2 - out
    drawRoundRect(
        Brutal.Focus, topLeft = Offset(inset, inset),
        size = Size(size.width - 2 * inset, size.height - 2 * inset),
        cornerRadius = CornerRadius((radius.toPx() - inset).coerceAtLeast(0f)),
        style = Stroke(w),
    )
}

/**
 * The app's indication for everything clickable: shows which element the gamepad is on
 * (focus does not exist in touch mode) and tints it while pressed.
 */
data class BrutalIndication(val radius: Dp = Brutal.Radius, val pressTint: Boolean = true) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = IndicationNode(interactionSource, this)
}

private class IndicationNode(
    private val source: InteractionSource,
    private val style: BrutalIndication,
) : Modifier.Node(), DrawModifierNode {
    private var focused = false
    private var pressed = false

    override fun onAttach() {
        coroutineScope.launch {
            source.interactions.collect {
                when (it) {
                    is FocusInteraction.Focus -> focused = true
                    is FocusInteraction.Unfocus -> focused = false
                    is PressInteraction.Press -> pressed = true
                    is PressInteraction.Release, is PressInteraction.Cancel -> pressed = false
                }
                invalidateDraw()
            }
        }
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        if (pressed && style.pressTint) {
            drawRoundRect(Brutal.Ink.copy(alpha = 0.12f), cornerRadius = CornerRadius(style.radius.toPx()))
        }
        if (focused) drawFocusRing(style.radius)
    }
}

/**
 * For a screen or dialog: when it appears (or [key] changes) while the gamepad is in use, its
 * first element gets the focus. Not a focus group on purpose: a group is searched to the end
 * before leaving it, so "right" would jump to another row instead of the navigation rail.
 */
@Composable
fun Modifier.gamepadEntry(key: Any? = Unit): Modifier {
    val requester = remember { FocusRequester() }
    val input = LocalInputModeManager.current
    LaunchedEffect(key) {
        if (input.inputMode == InputMode.Keyboard) {
            withFrameNanos { } // wait until the new content is laid out
            runCatching { requester.requestFocus() }
        }
    }
    return this.focusRequester(requester)
}
