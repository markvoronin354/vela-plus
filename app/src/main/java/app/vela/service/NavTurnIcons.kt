package app.vela.service

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.graphics.vector.toPath
import androidx.core.graphics.drawable.IconCompat
import app.vela.core.model.ManeuverType
import app.vela.core.model.RoundaboutGeometry
import app.vela.core.nav.NavSession
import app.vela.ui.nav.isRoundabout
import app.vela.ui.nav.maneuverIcon
import app.vela.ui.nav.roundaboutGlyph

/**
 * The turn in the drive's notification, drawn from the turn card's own icons: white on nothing as
 * the small icon, and white on a tile as the large one. Status bar chips, Samsung's Now Bar and
 * islands show the small icon and never the large one. The icons are thickened and fill their
 * space, since they are read at the height of the clock.
 */
class NavTurnIcons {
    data class Turn(val type: ManeuverType, val roundabout: RoundaboutGeometry?)

    // Kept until the turn changes: the notification is posted on every tick.
    private var smallFor: Turn? = null
    private var small: IconCompat? = null
    private var tileFor: Pair<Turn, Int>? = null
    private var tile: Bitmap? = null

    fun small(turn: Turn, density: Float): IconCompat =
        small?.takeIf { smallFor == turn } ?: IconCompat.createWithBitmap(draw(turn, (SMALL_DP * density).toInt()))
            .also { small = it; smallFor = turn }

    fun tile(turn: Turn, sizePx: Int, background: Int): Bitmap =
        tile?.takeIf { tileFor == turn to background } ?: drawTile(turn, sizePx, background)
            .also { tile = it; tileFor = turn to background }

    companion object {
        private const val SMALL_DP = 32
        /** Added to every line, as a share of the icon's grid. Half a unit on a grid of 24. */
        private const val THICKEN = 0.5f / 24f
        private const val TILE_CORNER = 0.22f
        private const val TILE_GLYPH = 0.62f

        /** The turn the card leads with ([NavNotifText.glyph]), or null for none, as in a reroute. */
        fun turn(s: NavSession.State): Turn? = NavNotifText.glyph(s)?.let { type ->
            Turn(type, if (isRoundabout(type)) s.route?.maneuvers?.getOrNull(s.nav.stepIndex)?.roundabout else null)
        }

        fun draw(turn: Turn, sizePx: Int): Bitmap =
            Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888).also {
                paint(Canvas(it), turn, RectF(0f, 0f, sizePx.toFloat(), sizePx.toFloat()))
            }

        fun drawTile(turn: Turn, sizePx: Int, background: Int): Bitmap =
            Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888).also {
                val c = Canvas(it)
                val size = sizePx.toFloat()
                val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = background }
                c.drawRoundRect(RectF(0f, 0f, size, size), size * TILE_CORNER, size * TILE_CORNER, bg)
                val edge = size * (1f - TILE_GLYPH) / 2f
                paint(c, turn, RectF(edge, edge, size - edge, size - edge))
            }

        private class Line(val path: Path, val width: Float, val filled: Boolean)

        /** Draws the turn as large as [into] allows, centered. */
        private fun paint(c: Canvas, turn: Turn, into: RectF) {
            val icon: ImageVector = if (isRoundabout(turn.type)) roundaboutGlyph(turn.roundabout) else maneuverIcon(turn.type)
            val lines = ArrayList<Line>()
            collect(icon.root, Matrix(), icon.viewportWidth * THICKEN, lines)
            val box = RectF()
            for (l in lines) {
                val b = RectF().also { @Suppress("DEPRECATION") l.path.computeBounds(it, true) }
                b.inset(-l.width / 2f, -l.width / 2f)
                box.union(b)
            }
            if (box.isEmpty) return
            val scale = minOf(into.width() / box.width(), into.height() / box.height())
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            c.save()
            c.translate(into.centerX(), into.centerY())
            c.scale(scale, scale)
            c.translate(-box.centerX(), -box.centerY())
            for (l in lines) {
                paint.style = if (l.filled) Paint.Style.FILL_AND_STROKE else Paint.Style.STROKE
                paint.strokeWidth = l.width
                c.drawPath(l.path, paint)
            }
            c.restore()
        }

        /** The icon's paths in its own grid. The turn icons' groups only ever move their paths. */
        private fun collect(group: VectorGroup, at: Matrix, thicken: Float, out: MutableList<Line>) {
            val here = Matrix(at).apply { preTranslate(group.translationX, group.translationY) }
            for (node in group) when (node) {
                is VectorGroup -> collect(node, here, thicken, out)
                is VectorPath -> {
                    val path = node.pathData.toPath().asAndroidPath().apply { transform(here) }
                    val filled = node.fill != null
                    out += Line(path, thicken + if (node.stroke != null) node.strokeLineWidth else 0f, filled)
                }
            }
        }
    }
}
