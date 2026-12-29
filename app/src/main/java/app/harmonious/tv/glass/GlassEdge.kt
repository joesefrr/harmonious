package app.harmonious.tv.glass

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** How far the glow reaches in from the edge. */
private val GLOW_WIDTH = 12.dp
private const val GLOW_STEPS = 6
private const val GLOW_STEP_ALPHA = 0.035f
private val RIM_WIDTH = 2.dp

/**
 * The lit edge of a blurred panel, standing in for the highlights the liquid shader draws: a bright
 * rim over a soft inner glow, both strongest where light from the top left would catch them.
 * Plain strokes, so it costs next to nothing on top of the blur. The panel must clip to its shape.
 */
fun Modifier.glassEdge(cornerRadius: Dp): Modifier = drawWithCache {
    val radius = cornerRadius.toPx()
    val glow = litFromTopLeft(size, strong = 1f, faint = 0.35f)
    val rim = litFromTopLeft(size, strong = 0.75f, faint = 0.15f)
    // Centred on the edge, so the clip leaves the inner half. Stacking narrower strokes over wider
    // ones makes the glow fade inwards.
    val glowStrokes = List(GLOW_STEPS) { Stroke(GLOW_WIDTH.toPx() * 2 * (it + 1) / GLOW_STEPS) }
    val rimWidth = RIM_WIDTH.toPx()
    // Inset by half its width, so the whole rim is inside the panel.
    val rimOffset = Offset(rimWidth / 2, rimWidth / 2)
    val rimSize = Size(size.width - rimWidth, size.height - rimWidth)
    val rimRadius = CornerRadius(radius - rimWidth / 2)
    val rimStroke = Stroke(rimWidth)

    onDrawBehind {
        for (stroke in glowStrokes) {
            drawRoundRect(glow, cornerRadius = CornerRadius(radius), alpha = GLOW_STEP_ALPHA, style = stroke)
        }
        drawRoundRect(rim, rimOffset, rimSize, rimRadius, style = rimStroke)
    }
}

/** White along the diagonal: [strong] at the top left, a little less at the bottom right. */
private fun litFromTopLeft(size: Size, strong: Float, faint: Float) = Brush.linearGradient(
    0f to Color.White.copy(alpha = strong),
    0.4f to Color.White.copy(alpha = faint),
    0.65f to Color.White.copy(alpha = faint),
    1f to Color.White.copy(alpha = strong * 0.65f),
    end = Offset(size.width, size.height),
)
