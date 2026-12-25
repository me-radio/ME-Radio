package org.onedroid.radiowave.app.theme

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.FocusInteraction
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
 * Shared focus indication for controls navigated with a remote or D-pad.
 * It appears only while the control is focused, leaving its idle appearance unchanged.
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

    override fun onAttach() {
        coroutineScope.launch {
            interactionSource.interactions.collect { interaction ->
                when (interaction) {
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
        if (isFocused) {
            drawRoundRect(
                color = Color(0x66FF2020),
                cornerRadius = CornerRadius(14.dp.toPx()),
                style = Stroke(width = 9.dp.toPx())
            )
            drawRoundRect(
                color = Color(0xFFFF3030),
                cornerRadius = CornerRadius(14.dp.toPx()),
                style = Stroke(width = 3.dp.toPx())
            )
        }
    }
}
