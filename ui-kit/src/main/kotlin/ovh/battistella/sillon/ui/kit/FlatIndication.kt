package ovh.battistella.sillon.ui.kit

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateDraw
import kotlinx.coroutines.launch

object FlatIndication : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = FlatIndicationNode(interactionSource)
    override fun hashCode(): Int = -1
    override fun equals(other: Any?): Boolean = other === this
}

private class FlatIndicationNode(private val source: InteractionSource) :
    Modifier.Node(), DrawModifierNode, CompositionLocalConsumerModifierNode {
    private var hovers = 0
    private var focuses = 0
    private var presses = 0

    override fun onAttach() {
        hovers = 0
        focuses = 0
        presses = 0
        coroutineScope.launch {
            source.interactions.collect {
                when (it) {
                    is HoverInteraction.Enter -> hovers++
                    is HoverInteraction.Exit -> hovers--
                    is FocusInteraction.Focus -> focuses++
                    is FocusInteraction.Unfocus -> focuses--
                    is PressInteraction.Press -> presses++
                    is PressInteraction.Release, is PressInteraction.Cancel -> presses--
                }
                invalidateDraw()
            }
        }
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        val alpha = when {
            presses > 0 -> 0.10f
            focuses > 0 -> 0.12f
            hovers > 0 -> 0.05f
            else -> return
        }
        drawRect(currentValueOf(LocalContentColor).copy(alpha = alpha))
    }
}
