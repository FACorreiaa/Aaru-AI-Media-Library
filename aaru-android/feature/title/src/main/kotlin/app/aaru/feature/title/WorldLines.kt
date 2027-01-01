package app.aaru.feature.title

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import app.aaru.rules.GraphPoint
import app.aaru.rules.WorldPlan
import app.aaru.rules.WorldRung

/** A World's rails and rungs. Between two finished titles the rail is [lit], so the path walked is one line. */
internal fun DrawScope.drawLines(plan: WorldPlan, lit: Color, quiet: Color) {
    plan.rails.forEach { rail ->
        drawLine(
            if (rail.walked) lit else quiet,
            rail.from.offset,
            rail.to.offset,
            strokeWidth = (if (rail.walked) WALKED else AHEAD).toPx(),
            cap = StrokeCap.Round
        )
    }
    plan.rungs.forEach { drawRung(it, quiet) }
}

/** Dashed, leaving and arriving straight down, with a dot where it arrives. */
private fun DrawScope.drawRung(rung: WorldRung, color: Color) {
    val (from, to) = rung
    val bend = (to.y - from.y) / 2
    val path = Path().apply {
        moveTo(from.x, from.y)
        cubicTo(from.x, from.y + bend, to.x, to.y - bend, to.x, to.y)
    }
    val dash = DASH.toPx()
    drawPath(
        path,
        color,
        style = Stroke(AHEAD.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash)))
    )
    drawCircle(color, DOT.toPx(), to.offset)
}

private val GraphPoint.offset: Offset get() = Offset(x, y)

private val WALKED = 3.dp
private val AHEAD = 1.5.dp
private val DASH = 4.dp
private val DOT = 3.dp
