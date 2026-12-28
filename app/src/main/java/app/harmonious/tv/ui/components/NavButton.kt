package app.harmonious.tv.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Text

/**
 * The app's button. Solid white only ever means focus; [current] names where the user is with a
 * faint fill, bold text and an underline.
 */
@Composable
fun NavButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, current: Boolean = false) {
    Button(
        onClick = onClick,
        modifier = modifier,
        // The default focused colour is dark, which doesn't stand out over the art.
        colors = ButtonDefaults.colors(
            containerColor = Color.White.copy(alpha = if (current) 0.3f else 0.18f),
            contentColor = Color.White,
            focusedContainerColor = Color.White,
            focusedContentColor = Color.Black,
        ),
    ) {
        val color = LocalContentColor.current
        Text(
            label,
            Modifier.drawBehind {
                if (current) {
                    val y = size.height + 1.dp.toPx()
                    drawLine(color, Offset(0f, y), Offset(size.width, y), 2.dp.toPx())
                }
            },
            fontWeight = if (current) FontWeight.Bold else null,
        )
    }
}
