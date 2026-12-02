package com.bharath.studypulseai.presentation.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bharath.studypulseai.data.local.entity.StressAssessment
import com.bharath.studypulseai.data.local.entity.StressCheckIn
import com.bharath.studypulseai.ui.theme.CalmAmber500
import com.bharath.studypulseai.ui.theme.CalmCoral500
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class ChartPoint(
    val timestamp: Long,
    val score: Int,
    val level: Int,
)

@Composable
fun StressTrendChart(
    assessments: List<StressAssessment>,
    checkIns: List<StressCheckIn>,
    modifier: Modifier = Modifier,
) {
    val usingScores = assessments.isNotEmpty()
    val ordered = remember(assessments, checkIns) {
        if (assessments.isNotEmpty()) {
            assessments.reversed().map { ChartPoint(it.timestamp, it.totalScore.coerceIn(0, 32), it.stressLevel) }
        } else {
            checkIns.reversed().map { ChartPoint(it.timestamp, it.stressLevel.coerceIn(1, 5), it.stressLevel) }
        }
    }

    val dateFormatter = remember { SimpleDateFormat("MMM d", Locale.getDefault()) }
    val textMeasurer: TextMeasurer = rememberTextMeasurer()

    val lineColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val surfaceColor = MaterialTheme.colorScheme.surface
    val labelTextColor = MaterialTheme.colorScheme.onSurface
    val lowColor = MaterialTheme.colorScheme.primary
    val midColor = CalmAmber500
    val highColor = CalmCoral500

    val maxScale = if (usingScores) 32f else 5f
    val minScale = if (usingScores) 0f else 1f
    val yAxisLabels = if (usingScores) listOf("32", "24", "16", "8", "0") else listOf("5", "4", "3", "2", "1")

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = if (usingScores) "Stress Score (0–32)" else "Stress Level (1–5)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "Last ${ordered.size} check-in${if (ordered.size == 1) "" else "s"}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(Modifier.height(8.dp))

        Row(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .height(165.dp)
                    .padding(end = 8.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                yAxisLabels.forEach { label ->
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .height(165.dp)
            ) {
                val width = size.width
                val height = size.height
                val topPad = 20.dp.toPx()
                val bottomPad = 10.dp.toPx()
                val usableHeight = (height - topPad - bottomPad).coerceAtLeast(1f)
                val horizPad = 14.dp.toPx()
                val usableWidth = (width - horizPad * 2).coerceAtLeast(1f)

                for (i in 0..4) {
                    val y = topPad + (i / 4f) * usableHeight
                    drawLine(
                        color = gridColor.copy(alpha = 0.7f),
                        start = Offset(0f, y),
                        end = Offset(width, y),
                        strokeWidth = 1.dp.toPx(),
                    )
                }

                if (ordered.isEmpty()) return@Canvas

                val points = ordered.mapIndexed { index, entry ->
                    val x = if (ordered.size == 1) {
                        width / 2f
                    } else {
                        horizPad + (index.toFloat() / (ordered.size - 1)) * usableWidth
                    }
                    val fraction = ((entry.score - minScale) / (maxScale - minScale)).coerceIn(0f, 1f)
                    val y = topPad + (1f - fraction) * usableHeight
                    Triple(Offset(x, y), entry.score, entry.level)
                }

                if (points.size > 1) {
                    val linePath = Path().apply {
                        moveTo(points[0].first.x, points[0].first.y)
                        for (i in 1 until points.size) {
                            val prev = points[i - 1].first
                            val curr = points[i].first
                            val midX = (prev.x + curr.x) / 2f
                            cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
                        }
                    }

                    val fillPath = Path().apply {
                        addPath(linePath)
                        lineTo(points.last().first.x, height - bottomPad)
                        lineTo(points.first().first.x, height - bottomPad)
                        close()
                    }

                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                lineColor.copy(alpha = 0.25f),
                                Color.Transparent,
                            ),
                            startY = topPad,
                            endY = height - bottomPad,
                        ),
                    )

                    drawPath(
                        path = linePath,
                        color = lineColor,
                        style = Stroke(
                            width = 2.8.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                        ),
                    )
                }

                points.forEach { (pt, score, level) ->
                    val dotColor = when {
                        level >= 4 -> highColor
                        level == 3 -> midColor
                        else -> lowColor
                    }
                    drawCircle(
                        color = surfaceColor,
                        radius = 6.dp.toPx(),
                        center = pt,
                    )
                    drawCircle(
                        color = dotColor,
                        radius = 4.2.dp.toPx(),
                        center = pt,
                    )

                    val measured = textMeasurer.measure(
                        text = "$score",
                        style = TextStyle(
                            color = labelTextColor,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                    drawText(
                        textLayoutResult = measured,
                        topLeft = Offset(
                            x = (pt.x - measured.size.width / 2f).coerceIn(0f, width - measured.size.width),
                            y = (pt.y - measured.size.height - 6.dp.toPx()).coerceAtLeast(0f),
                        ),
                    )
                }
            }
        }

        if (ordered.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 24.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                ordered.forEach { entry ->
                    Text(
                        text = dateFormatter.format(Date(entry.timestamp)),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Clip,
                    )
                }
            }
        }
    }
}
