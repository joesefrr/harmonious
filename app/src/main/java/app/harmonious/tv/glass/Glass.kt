package app.harmonious.tv.glass

import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.unit.dp

/** What glass panels sample from: the live background and a pre-blurred copy of it. */
class Backdrop(val layer: GraphicsLayer) {
    var size by mutableStateOf(IntSize.Zero)
    var blurredArt by mutableStateOf<ImageBitmap?>(null)

    /** See [artBrightness]; decides how dark the panels are tinted. */
    var brightness by mutableStateOf(0f)

    /** Extra light over the background, which panels show too. It is given the screen's size. */
    var light by mutableStateOf<(DrawScope.(screen: Size) -> Unit)?>(null)
}

@Composable
fun rememberBackdrop(): Backdrop {
    val layer = rememberGraphicsLayer()
    return remember(layer) { Backdrop(layer) }
}

/** Marks full-screen content, placed at the root origin, as the source for glass panels. */
fun Modifier.backdropSource(backdrop: Backdrop): Modifier = drawWithContent {
    backdrop.layer.record { this@drawWithContent.drawContent() }
    drawLayer(backdrop.layer)
}

@Composable
fun GlassPanel(
    backdrop: Backdrop,
    tier: GlassTier,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 28.dp,
    contentPadding: Dp = 24.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    var position by remember { mutableStateOf(Offset.Zero) }
    val liquid = remember { if (Build.VERSION.SDK_INT >= 33) LiquidEffect() else null }

    val tint by animateFloatAsState(tintAlpha(backdrop.brightness), label = "tint")

    Box(
        modifier
            .onGloballyPositioned { position = it.positionInRoot() }
            .clip(shape),
    ) {
        // The backdrop, redrawn inside the panel's bounds with the tier's effect.
        Box(
            Modifier
                .matchParentSize()
                .graphicsLayer {
                    clip = true
                    renderEffect = when {
                        Build.VERSION.SDK_INT >= 33 && tier == GlassTier.LIQUID ->
                            liquid?.create(
                                width = size.width,
                                height = size.height,
                                radiusPx = cornerRadius.toPx(),
                                bevelPx = 40.dp.toPx(),
                                strengthPx = 56.dp.toPx(),
                                blurPx = 6.dp.toPx(),
                            )
                        Build.VERSION.SDK_INT >= 31 && tier == GlassTier.BLUR ->
                            blurEffect(24.dp.toPx())
                        else -> null
                    }
                }
                .drawBehind {
                    translate(-position.x, -position.y) {
                        val art = backdrop.blurredArt
                        if (tier != GlassTier.FROSTED) {
                            drawLayer(backdrop.layer)
                        } else if (art != null) {
                            drawImage(
                                image = art,
                                dstOffset = IntOffset.Zero,
                                dstSize = IntSize(
                                    backdrop.size.width,
                                    backdrop.size.height,
                                ),
                            )
                        }
                    }
                },
        )
        // Drawn again rather than sampled: it is soft already, and the blur need not be redone for it.
        Box(
            Modifier
                .matchParentSize()
                .drawBehind {
                    val light = backdrop.light ?: return@drawBehind
                    translate(-position.x, -position.y) { light(backdrop.size.toSize()) }
                },
        )
        // Tint keeps text readable over bright art; the edge drawn on it gives the glass its shape.
        // Liquid panels get their highlights from the shader, so only need a fine border.
        Box(
            Modifier
                .matchParentSize()
                .background(Color.Black.copy(alpha = if (tier == GlassTier.FROSTED) maxOf(tint, 0.42f) else tint))
                .then(
                    if (tier == GlassTier.BLUR) {
                        Modifier.glassEdge(cornerRadius)
                    } else {
                        Modifier.border(
                            width = 1.dp,
                            brush = Brush.linearGradient(
                                listOf(Color.White.copy(alpha = 0.55f), Color.White.copy(alpha = 0.08f)),
                            ),
                            shape = shape,
                        )
                    },
                ),
        )
        Box(Modifier.padding(contentPadding), content = content)
    }
}
