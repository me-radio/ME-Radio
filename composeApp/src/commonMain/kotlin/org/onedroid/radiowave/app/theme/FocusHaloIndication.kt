package org.onedroid.radiowave.app.theme

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.ui.Modifier
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * Shared gold focus/hover indication for controls navigated with a remote, D-pad or air mouse.
 * It appears only while the control is focused or hovered, leaving its idle appearance unchanged.
 */
object FocusHaloIndication : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): Modifier.Node =
        FocusHaloNode(interactionSource)

    override fun equals(other: Any?): Boolean = other === this

    override fun hashCode(): Int = javaClass.hashCode()
}

private class FocusHaloNode(
    private val interactionSource: InteractionSource
) : Modifier.Node(), DrawModifierNode {

    private var isFocused by mutableStateOf(false)
    private var isHovered by mutableStateOf(false)

    override fun onAttach() {
        coroutineScope.launch {
            interactionSource.interactions.collect { interaction ->
                when (interaction) {
                    // Air-mouse hover shows same frame as D-pad focus, any button.
                    is HoverInteraction.Enter -> isHovered = true
                    is HoverInteraction.Exit -> isHovered = false
                    is FocusInteraction.Focus -> {
                        isFocused = true
                    }
                    is FocusInteraction.Unfocus -> {
                        isFocused = false
                    }
                }
            }
        }
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        if (isFocused || isHovered) {
            drawRoundRect(
                color = Color(0x66C5A059),
                cornerRadius = CornerRadius(14.dp.toPx()),
                style = Stroke(width = 9.dp.toPx())
            )
            drawRoundRect(
                color = Color(0xFFE8CC8B),
                cornerRadius = CornerRadius(14.dp.toPx()),
                style = Stroke(width = 3.dp.toPx())
            )
        }
    }
}
