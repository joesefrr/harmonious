package app.harmonious.tv.ui

import android.os.Build
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import app.harmonious.tv.glass.GlassPanel
import app.harmonious.tv.glass.GlassTier
import app.harmonious.tv.glass.backdropSource
import app.harmonious.tv.glass.rememberBackdrop
import app.harmonious.tv.perf.rememberFrameStats

/** M0 spike: compare glass tiers over changing art and read their frame times. */
@Composable
fun PrototypeScreen() {
    val albums = remember { sampleAlbums() }
    val supported = remember { GlassTier.supported(Build.VERSION.SDK_INT) }
    var tier by rememberSaveable { mutableStateOf(GlassTier.best(Build.VERSION.SDK_INT)) }
    var motion by rememberSaveable { mutableStateOf(false) }
    var selected by remember { mutableIntStateOf(0) }
    val backdrop = rememberBackdrop()
    val firstCard = remember { FocusRequester() }
    val stats = rememberFrameStats(tier to motion)

    LaunchedEffect(Unit) { firstCard.requestFocus() }
    LaunchedEffect(selected) {
        backdrop.blurredArt = albums[selected].blurred
        backdrop.brightness = albums[selected].brightness
    }

    Box(Modifier.fillMaxSize()) {
        // Continuous movement forces a redraw every frame, the worst case for blur.
        // Read only inside graphicsLayer, so motion doesn't recompose the screen and skew the timings.
        val drift = if (motion && tier != GlassTier.FROSTED) driftAmount() else null
        Box(
            Modifier
                .fillMaxSize()
                .onSizeChanged { backdrop.size = it }
                .backdropSource(backdrop),
        ) {
            Crossfade(targetState = selected, label = "art") { index ->
                Image(
                    bitmap = albums[index].art,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val zoom = 1f + (drift?.value ?: 0f) * 0.15f
                            scaleX = zoom
                            scaleY = zoom
                        },
                )
            }
        }

        Column(
            Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 27.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(Modifier.align(Alignment.End)) {
                GlassPanel(backdrop, tier, cornerRadius = 18.dp, contentPadding = 14.dp) {
                    Text(
                        "${tier.label} · API ${Build.VERSION.SDK_INT}\n" +
                            "avg %.1f ms · p95 %.1f ms · slow %.0f%% (%d frames)"
                                .format(stats.averageMs, stats.p95Ms, stats.slowPercent, stats.frames),
                        color = Color.White,
                        fontSize = 14.sp,
                    )
                }
            }

            GlassPanel(backdrop, tier) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(albums[selected].title, color = Color.White, fontSize = 32.sp)
                    Text(albums[selected].artist, color = Color.White.copy(alpha = 0.9f), fontSize = 18.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(onClick = { tier = supported[(supported.indexOf(tier) + 1) % supported.size] }) {
                            Text("Glass: ${tier.label}")
                        }
                        Button(onClick = { motion = !motion }) {
                            Text(if (motion) "Motion: on" else "Motion: off")
                        }
                    }
                }
            }

            GlassPanel(backdrop, tier, contentPadding = 20.dp) {
                Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    albums.forEachIndexed { index, album ->
                        Surface(
                            onClick = { selected = index },
                            modifier = Modifier
                                .width(128.dp)
                                .then(if (index == 0) Modifier.focusRequester(firstCard) else Modifier)
                                .onFocusChanged { if (it.isFocused) selected = index },
                            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(16.dp)),
                            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.12f),
                            border = ClickableSurfaceDefaults.border(
                                focusedBorder = Border(BorderStroke(3.dp, Color.White)),
                            ),
                        ) {
                            Image(
                                bitmap = album.art,
                                contentDescription = album.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(128.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun driftAmount(): State<Float> {
    val transition = rememberInfiniteTransition(label = "drift")
    return transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(6000, easing = LinearEasing), RepeatMode.Reverse),
        label = "drift",
    )
}
