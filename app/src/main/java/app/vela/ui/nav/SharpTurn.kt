package app.vela.ui.nav

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** A sharp turn: up the road, then back down to the side. Material's own ends pointing up, which
 *  reads as a turn followed by straight on. */
internal object SharpTurn {
    val Left: ImageVector by lazy { draw("SharpTurnLeft") { it } }
    val Right: ImageVector by lazy { draw("SharpTurnRight") { GRID - it } }

    private const val GRID = 24f

    private fun draw(name: String, x: (Float) -> Float): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, GRID, GRID).path(
            stroke = SolidColor(Color.Black), strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(x(18f), 20f)
            lineTo(x(18f), 5f)
            lineTo(x(5.5f), 17.5f)
            moveTo(x(5.5f), 11.5f)
            lineTo(x(5.5f), 17.5f)
            lineTo(x(11.5f), 17.5f)
        }.build()
}
