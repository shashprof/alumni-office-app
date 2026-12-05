package com.alumnioffice.kengeri.ui.endowment

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.alumnioffice.kengeri.util.rupees

/** Single-series column chart of monthly contributions. Tap a column to read its value. */
@Composable
fun MonthlyBars(labels: List<String>, values: List<Double>, modifier: Modifier = Modifier) {
    var selected by remember(values) { mutableStateOf(values.indexOfLast { it > 0 }.takeIf { it >= 0 }) }
    val bar = MaterialTheme.colorScheme.primary
    val barMuted = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
    val grid = MaterialTheme.colorScheme.outlineVariant
    val max = (values.maxOrNull() ?: 0.0).coerceAtLeast(1.0)

    Column(modifier) {
        Text(
            selected?.let { "${labels[it]}: ${rupees(values[it])}" } ?: "Tap a month to see the amount",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Canvas(
            Modifier.fillMaxWidth().height(140.dp).pointerInput(values) {
                detectTapGestures { p ->
                    val slot = size.width / values.size.coerceAtLeast(1)
                    selected = (p.x / slot).toInt().coerceIn(0, values.lastIndex)
                }
            }
        ) {
            val n = values.size.coerceAtLeast(1)
            val slot = size.width / n
            val gap = 2.dp.toPx().coerceAtLeast(slot * 0.25f)
            val w = slot - gap
            drawLine(grid, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 1.dp.toPx())
            drawLine(grid, Offset(0f, 0f), Offset(size.width, 0f), strokeWidth = 1.dp.toPx())
            values.forEachIndexed { i, v ->
                if (v <= 0) return@forEachIndexed
                val h = (v / max * size.height).toFloat().coerceAtLeast(2.dp.toPx())
                val x = i * slot + gap / 2
                topRounded(x, size.height - h, w, h, 4.dp.toPx(), if (selected == null || selected == i) bar else barMuted)
            }
        }
        Row(Modifier.fillMaxWidth()) {
            labels.forEach { l ->
                Text(l.take(1), Modifier.weight(1f), textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text("Scale: tallest column = ${rupees(max)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Column with rounded data-end, square at the baseline. */
private fun DrawScope.topRounded(x: Float, y: Float, w: Float, h: Float, r: Float, color: androidx.compose.ui.graphics.Color) {
    val rr = r.coerceAtMost(w / 2).coerceAtMost(h)
    val path = Path().apply {
        moveTo(x, y + h)
        lineTo(x, y + rr)
        quadraticTo(x, y, x + rr, y)
        lineTo(x + w - rr, y)
        quadraticTo(x + w, y, x + w, y + rr)
        lineTo(x + w, y + h)
        close()
    }
    drawPath(path, color)
}
