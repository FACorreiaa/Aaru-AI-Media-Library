package app.aaru.feature.title

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.Relation
import app.aaru.api.generated.models.RelationGraph
import app.aaru.design.AaruTheme
import app.aaru.rules.GraphLine
import app.aaru.rules.isStep

/** The words on the graph's lines, measured. */
@Composable
internal fun lineLabels(graph: RelationGraph): Map<Relation, TextLayoutResult> {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelSmall.copy(color = AaruTheme.colors.muted)
    return graph.edges.map { it.relation }.distinct()
        .mapNotNull { relation -> lineWords(relation)?.let { relation to measurer.measure(it, style, maxLines = 1) } }
        .toMap()
}

internal fun DrawScope.drawLine(line: GraphLine, color: Color) {
    val dash = DASH.toPx()
    val stroke = if (line.relation.isStep) {
        Stroke(2.dp.toPx())
    } else {
        Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash)))
    }
    val path = Path().apply {
        moveTo(line.start.x, line.start.y)
        lineTo(line.bend.x, line.bend.y)
        // Level at both ends. In one column both are the same place, and it is straight.
        val middle = (line.bend.x + line.end.x) / 2
        cubicTo(middle, line.bend.y, middle, line.end.y, line.end.x, line.end.y)
    }
    drawPath(path, color, style = stroke)
}

internal fun DrawScope.drawLabel(words: TextLayoutResult, line: GraphLine, paper: Color) {
    val corner = Offset(line.label.x - words.size.width / 2f, line.label.y - words.size.height / 2f)
    drawRect(paper, corner, Size(words.size.width.toFloat(), words.size.height.toFloat()))
    drawText(words, topLeft = corner)
}

private val DASH = 4.dp
