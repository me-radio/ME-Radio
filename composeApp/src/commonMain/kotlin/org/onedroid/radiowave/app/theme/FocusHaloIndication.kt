package org.onedroid.radiowave.app.theme

import androidx.compose.foundation.Indication
import androidx.compose.foundation.IndicationInstance
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/**
 * Shared focus indication for controls navigated with a remote or D-pad.
 * It appears only while the control is focused, leaving its idle appearance unchanged.
 */
@Stable
object FocusHaloIndication : Indication {
    @Composable
    override fun rememberUpdatedInstance(
        interactionSource: InteractionSource
    ): IndicationInstance {
        val isFocused = interactionSource.collectIsFocusedAsState()
        return rememberFocusHaloInstance(isFocused.value)
    }
}

@Composable
private fun rememberFocusHaloInstance(isFocused: Boolean): IndicationInstance =
    remember(isFocused) {
        object : IndicationInstance {
            override fun androidx.compose.ui.graphics.drawscope.ContentDrawScope.drawIndication() {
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
    }
