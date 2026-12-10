package io.github.h7night.screentime.ui.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

@Composable fun ActionButton(label: String, onClick: () -> Unit, enabled: Boolean = true) {
    OutlinedButton(onClick, Modifier.fillMaxWidth().heightIn(min = 44.dp), enabled = enabled,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary),
        shape = MaterialTheme.shapes.medium, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)) { Text(label) }
}

@Composable fun LineIcon(kind: Int, modifier: Modifier = Modifier) {
    val color = LocalContentColor.current
    Canvas(modifier.size(20.dp)) {
        val unit = size.width / 24f
        val stroke = Stroke(width = 1.65f * unit, cap = StrokeCap.Round)
        fun line(x: Float, y: Float, x2: Float, y2: Float) = drawLine(color, Offset(x * unit, y * unit), Offset(x2 * unit, y2 * unit), stroke.width, StrokeCap.Round)
        when (kind) {
            0 -> { val p = Path().apply { moveTo(3*unit,11*unit); lineTo(12*unit,3*unit); lineTo(21*unit,11*unit); moveTo(5*unit,10*unit); lineTo(5*unit,21*unit); lineTo(19*unit,21*unit); lineTo(19*unit,10*unit); moveTo(10*unit,21*unit); lineTo(10*unit,15*unit); lineTo(14*unit,15*unit); lineTo(14*unit,21*unit) }; drawPath(p,color,style=stroke) }
            1 -> { drawRoundRect(color, Offset(4*unit,4*unit), Size(16*unit,16*unit), androidx.compose.ui.geometry.CornerRadius(2*unit), style=stroke); line(4f,9f,20f,9f); line(9f,9f,9f,20f) }
            2 -> { drawCircle(color,9*unit,Offset(12*unit,12*unit),style=stroke); line(12f,7f,12f,12f); line(12f,12f,16f,14f) }
            3 -> { drawCircle(color,7*unit,Offset(12*unit,12*unit),style=stroke); drawCircle(color,2.5f*unit,Offset(12*unit,12*unit),style=stroke); for(i in 0..3) { val a=i*Math.PI/2; val dx=kotlin.math.cos(a).toFloat();val dy=kotlin.math.sin(a).toFloat();line(12+7*dx,12+7*dy,12+10*dx,12+10*dy) } }
            4 -> { line(16f,4f,8f,12f);line(8f,12f,16f,20f) }
            5 -> { drawCircle(color,9*unit,Offset(12*unit,12*unit),style=stroke); line(7f,12f,10f,15f);line(10f,15f,17f,8f) }
            else -> { drawCircle(color,9*unit,Offset(12*unit,12*unit),style=stroke);line(12f,6f,12f,13f);drawCircle(color,unit,Offset(12*unit,17*unit)) }
        }
    }
}

@Composable fun MetricRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium)
    }
}
