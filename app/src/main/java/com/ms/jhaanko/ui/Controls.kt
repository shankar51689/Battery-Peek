package com.ms.jhaanko.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
internal fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = modifier.padding(vertical = 4.dp).semantics { heading() })
}

/** Green means on, on every background. The row around it handles the taps. */
@Composable
internal fun AppSwitch(checked: Boolean, enabled: Boolean = true) {
    Switch(
        checked = checked,
        onCheckedChange = null,
        enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedThumbColor = Color.White,
            checkedTrackColor = BatteryGreen,
            uncheckedThumbColor = Color.White,
            uncheckedTrackColor = Color(0xFF8F8AAB),
            uncheckedBorderColor = Color(0xFF8F8AAB),
        ),
    )
}

@Composable
internal fun ToggleRow(
    title: String,
    checked: Boolean,
    body: String? = null,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
            .heightIn(min = 50.dp)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (body != null) {
                Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        AppSwitch(checked, enabled)
    }
}

@Composable
internal fun LabeledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueText: String? = null,
    onValueChange: (Float) -> Unit,
) {
    Column {
        Row {
            Text(label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            if (valueText != null) {
                Text(valueText, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            }
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest),
            modifier = Modifier.semantics { contentDescription = label },
        )
    }
}

// Five small icons are not worth an icon library.

@Composable
private fun LineIcon(size: Dp = 26.dp, modifier: Modifier = Modifier, draw: DrawScope.(Color, Stroke) -> Unit) {
    val color = LocalContentColor.current
    Canvas(modifier.size(size)) {
        draw(color, Stroke(this.size.width * 0.1f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

private fun DrawScope.at(x: Float, y: Float) = Offset(size.width * x, size.height * y)

private fun DrawScope.lines(color: Color, stroke: Stroke, points: List<Offset>) {
    val path = Path()
    points.forEachIndexed { i, p -> if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y) }
    drawPath(path, color, style = stroke)
}

@Composable
internal fun PlusIcon() = LineIcon { color, stroke ->
    lines(color, stroke, listOf(at(0.5f, 0.12f), at(0.5f, 0.88f)))
    lines(color, stroke, listOf(at(0.12f, 0.5f), at(0.88f, 0.5f)))
}

@Composable
internal fun ClockIcon() = LineIcon { color, stroke ->
    drawCircle(color, size.width * 0.4f, style = stroke)
    lines(color, stroke, listOf(at(0.5f, 0.28f), at(0.5f, 0.52f), at(0.66f, 0.62f)))
}

@Composable
internal fun BatteryIcon() = LineIcon { color, stroke ->
    drawRoundRect(color, at(0.06f, 0.28f), Size(size.width * 0.74f, size.height * 0.44f), CornerRadius(size.width * 0.14f), stroke)
    lines(color, stroke, listOf(at(0.94f, 0.45f), at(0.94f, 0.55f)))
    lines(color, stroke, listOf(at(0.24f, 0.45f), at(0.24f, 0.55f)))
    lines(color, stroke, listOf(at(0.41f, 0.45f), at(0.41f, 0.55f)))
}

@Composable
internal fun ChevronIcon(modifier: Modifier = Modifier) = LineIcon(22.dp, modifier) { color, stroke ->
    lines(color, stroke, listOf(at(0.2f, 0.36f), at(0.5f, 0.66f), at(0.8f, 0.36f)))
}

/** Several gestures can be chosen, which a border alone does not tell. */
@Composable
internal fun CheckBadge(modifier: Modifier = Modifier) {
    val back = MaterialTheme.colorScheme.primary
    val front = MaterialTheme.colorScheme.onPrimary
    Canvas(modifier.size(18.dp)) {
        drawCircle(back)
        lines(
            front, Stroke(size.width * 0.13f, cap = StrokeCap.Round, join = StrokeJoin.Round),
            listOf(at(0.28f, 0.52f), at(0.44f, 0.68f), at(0.73f, 0.36f)),
        )
    }
}
