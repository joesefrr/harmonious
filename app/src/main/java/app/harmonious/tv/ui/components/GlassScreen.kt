package app.harmonious.tv.ui.components

import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.harmonious.tv.glass.Backdrop
import app.harmonious.tv.glass.GlassPanel
import app.harmonious.tv.glass.GlassTier
import app.harmonious.tv.glass.backdropSource
import app.harmonious.tv.glass.rememberBackdrop
import app.harmonious.tv.glass.shadeAlpha

/** What the panels of one screen share: the background they sample and how well this device can. */
class Glass(val backdrop: Backdrop, val tier: GlassTier)

/** Background art with [content] on top; panels made with [Panel] show it through. */
@Composable
fun GlassScreen(background: ScreenArt, content: @Composable BoxScope.(Glass) -> Unit) {
    val backdrop = rememberBackdrop()
    val glass = remember(backdrop) { Glass(backdrop, GlassTier.best(Build.VERSION.SDK_INT)) }
    LaunchedEffect(background) {
        backdrop.blurredArt = background.blurred
        backdrop.brightness = background.brightness
    }
    Box(Modifier.fillMaxSize()) {
        Image(
            bitmap = background.art,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().onSizeChanged { backdrop.size = it }.backdropSource(backdrop),
        )
        // Headings and names sit straight on the art, so dim it when it is pale. Drawn outside the
        // panels' source, as they have a tint of their own.
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = shadeAlpha(background.brightness))))
        Box(Modifier.fillMaxSize().drawBehind { backdrop.light?.invoke(this, size) })
        content(glass)
    }
}

@Composable
fun Glass.Panel(modifier: Modifier = Modifier, padding: Dp = 12.dp, content: @Composable BoxScope.() -> Unit) =
    GlassPanel(backdrop, tier, modifier, contentPadding = padding, content = content)
