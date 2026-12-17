package io.github.sonothamin.freeken.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import io.github.sonothamin.freeken.R

private const val LOW_PERCENT = 20

@Composable
fun BatteryIndicator(percent: Int, modifier: Modifier = Modifier) {
    val level = percent.coerceIn(0, 100)
    val colors = MaterialTheme.colorScheme
    val tint = if (level <= LOW_PERCENT) colors.error else colors.onSurfaceVariant
    val description = stringResource(R.string.battery_level, level)
    Row(
        modifier = modifier.padding(horizontal = 4.dp).clearAndSetSemantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Canvas(Modifier.size(width = 26.dp, height = 13.dp)) {
            val line = 1.5.dp.toPx()
            val cap = 2.dp.toPx()
            val body = Size(size.width - cap - line, size.height - line)
            drawRoundRect(tint, Offset(line / 2, line / 2), body, CornerRadius(3.dp.toPx()), Stroke(line))
            drawRoundRect(tint, Offset(size.width - cap, size.height * 0.3f), Size(cap, size.height * 0.4f))
            val inset = line * 1.75f
            drawRoundRect(
                tint,
                Offset(inset, inset),
                Size((body.width + line - inset * 2) * level / 100f, size.height - inset * 2),
                CornerRadius(1.dp.toPx()),
            )
        }
        Text(stringResource(R.string.percent, level), style = MaterialTheme.typography.labelMedium, color = tint)
    }
}
