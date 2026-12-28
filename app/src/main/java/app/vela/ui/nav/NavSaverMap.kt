package app.vela.ui.nav

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import app.vela.core.model.LatLng
import app.vela.core.util.RoadNameShort
import app.vela.ui.PuckStyle
import app.vela.ui.map.MapUiState
import app.vela.ui.map.TurnCallout
import app.vela.ui.map.navPuckBitmap
import app.vela.ui.map.sideOf
import app.vela.ui.map.turnCalloutRoadOf
import kotlinx.coroutines.delay
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.BackgroundLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point

/**
 * Fork: the map of the power saving screen, as Google Maps draws its own: gray roads on black, the
 * route in white, the next two turns named in gray bubbles, and nothing else. The style is loaded
 * anew when the screen opens and closes, so what [paint] changes never has to be put back.
 */
internal object NavSaverMap {
    const val ROUTE = "#FFFFFF"
    /** Google draws its own at about this many frames a second. A chosen rate replaces it. */
    const val FPS = 20
    private const val ROAD = "#303030"
    private const val BUBBLE = 0xFF484848.toInt()
    private const val SRC = "fork-saver-turns-src"
    private const val LAYER = "fork-saver-turns"
    private const val ROUTE_DOT = "vela-route-dot"
    private val NOT_ROADS = listOf("casing", "outline", "rail", "path", "pedestrian", "hatching", "ferry", "area")

    data class Turn(val at: LatLng, val road: String, val side: String)

    val turns = mutableStateOf(emptyList<Turn>())
    /** The black map is on screen; until then the screen is plain black. */
    val ready = mutableStateOf(false)

    fun turnsOf(s: MapUiState): List<Turn> = if (!s.navigating) emptyList() else
        s.activeRoute?.maneuvers.orEmpty().drop(s.nav.stepIndex).take(2).mapNotNull { m ->
            turnCalloutRoadOf(m)?.let { Turn(m.location, RoadNameShort.inText(it, it), sideOf(m)) }
        }

    /** Whether a line of the road network is a road to draw, by its layer's name. */
    fun isRoad(id: String, sourceLayer: String?): Boolean =
        sourceLayer == "transportation" && !id.startsWith("vela-") && NOT_ROADS.none { it in id }

    /** The route and the arrow: what else stays. */
    fun stays(id: String): Boolean =
        id == LAYER || (id.startsWith("vela-route") && !id.endsWith("-ol")) || id.startsWith("vela-me")

    @Composable
    fun Apply(style: Style?) {
        val showing = NavSaver.showing
        val full = remember { arrayOfNulls<Style>(1) } // the last style of the ordinary map
        val density = LocalDensity.current.density
        val names = turns.value
        LaunchedEffect(style, showing) {
            if (!showing) { full[0] = style; ready.value = false; return@LaunchedEffect }
            if (style == null || style === full[0]) return@LaunchedEffect
            val done = HashSet<String>()
            runCatching { whiteDots(style) }
            runCatching { paint(style, done) }.onFailure { android.util.Log.w("VelaSaver", "paint", it) }
            ready.value = true
            // Layers that come later (a new area's labels, cameras) go the same way.
            while (true) { delay(1500); runCatching { paint(style, done) } }
        }
        LaunchedEffect(style, showing, names) {
            if (showing && style != null && style !== full[0]) runCatching { bubbles(style, names, density) }
                .onFailure { android.util.Log.w("VelaSaver", "bubbles", it) }
        }
    }

    /** Hides by minimum zoom, not visibility: Vela's own code turns many layers on and off. */
    private fun paint(style: Style, done: MutableSet<String>) {
        for (l in style.layers) {
            val id = l.id
            if (!done.add(id)) continue
            when {
                l is BackgroundLayer -> l.setProperties(PropertyFactory.backgroundColor(Color.BLACK), PropertyFactory.backgroundOpacity(1f))
                l is LineLayer && isRoad(id, l.sourceLayer) -> l.setProperties(PropertyFactory.lineColor(ROAD), PropertyFactory.lineOpacity(1f))
                !stays(id) -> l.minZoom = 24f
            }
        }
    }

    /** A walk's route is a chain of dots, drawn from one image. */
    private fun whiteDots(style: Style) {
        val dot = style.getImage(ROUTE_DOT)?.copy(Bitmap.Config.ARGB_8888, true) ?: return
        Canvas(dot).drawRect(0f, 0f, dot.width.toFloat(), dot.height.toFloat(), Paint().apply {
            color = Color.WHITE; xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        })
        style.addImage(ROUTE_DOT, dot)
    }

    private fun bubbles(style: Style, turns: List<Turn>, density: Float) {
        val features = turns.mapIndexed { i, t ->
            style.addImage("$LAYER-$i", bubble(t.road, t.side, density))
            Feature.fromGeometry(Point.fromLngLat(t.at.lng, t.at.lat)).apply {
                addStringProperty("img", "$LAYER-$i")
                addStringProperty("anchor", when (t.side) { TurnCallout.LEFT -> "bottom-right"; TurnCallout.RIGHT -> "bottom-left"; else -> "bottom" })
            }
        }
        val all = FeatureCollection.fromFeatures(features)
        style.getSourceAs<GeoJsonSource>(SRC)?.let { it.setGeoJson(all); return }
        style.addSource(GeoJsonSource(SRC, all))
        style.addLayer(
            SymbolLayer(LAYER, SRC).withProperties(
                PropertyFactory.iconImage(Expression.get("img")), PropertyFactory.iconAnchor(Expression.get("anchor")),
                PropertyFactory.iconAllowOverlap(true), PropertyFactory.iconIgnorePlacement(true),
            ),
        )
    }

    /** A street's name with its tail on the corner, reaching away from the turn. */
    private fun bubble(name: String, side: String, d: Float): Bitmap {
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 15f * d; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        val label = android.text.TextUtils.ellipsize(name, android.text.TextPaint(text), 170f * d, android.text.TextUtils.TruncateAt.END).toString()
        val edge = 2f * d
        val w = text.measureText(label) + 24f * d
        val h = 32f * d
        val tail = 7f * d
        val bmp = Bitmap.createBitmap((w + 2 * edge).toInt(), (h + tail + 2 * edge).toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val body = Path().apply { addRoundRect(RectF(edge, edge, edge + w, edge + h), 8f * d, 8f * d, Path.Direction.CW) }
        val tip = when (side) { TurnCallout.LEFT -> edge + w; TurnCallout.RIGHT -> edge; else -> edge + w / 2 }
        val foot = when (side) { TurnCallout.LEFT -> tip - 12f * d; TurnCallout.RIGHT -> tip + 12f * d; else -> tip }
        body.op(Path().apply {
            moveTo(foot - 6f * d, edge + h - 2 * d); lineTo(foot + 6f * d, edge + h - 2 * d); lineTo(tip, edge + h + tail); close()
        }, Path.Op.UNION)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = BUBBLE }
        c.drawPath(body, paint)
        c.drawPath(body, paint.apply { color = Color.WHITE; style = Paint.Style.STROKE; strokeWidth = edge; strokeJoin = Paint.Join.ROUND })
        c.drawText(label, edge + 12f * d, edge + h / 2 - (text.ascent() + text.descent()) / 2, text)
        return bmp
    }

    /** The phone's position mark: the drive's own, or a white dot and a gray arrow on this map. */
    fun puck(): Bitmap {
        if (!NavSaver.showing) return navPuckBitmap()
        val size = (202 * PuckStyle.phoneScale()).toInt()
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp).apply { scale(size / 176f, size / 176f) }
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val arrow = Path().apply {
            moveTo(88f, 8f); lineTo(124f, 46f); lineTo(106f, 46f); lineTo(106f, 88f); lineTo(70f, 88f); lineTo(70f, 46f); lineTo(52f, 46f); close()
        }
        c.drawCircle(88f, 88f, 80f, p.apply { color = Color.argb(150, 28, 28, 28) })
        c.drawPath(arrow, p.apply { color = BUBBLE })
        c.drawPath(arrow, p.apply { color = Color.WHITE; style = Paint.Style.STROKE; strokeWidth = 4f; strokeJoin = Paint.Join.MITER })
        p.style = Paint.Style.FILL
        c.drawCircle(88f, 88f, 40f, p.apply { color = 0xFF8A8A8A.toInt() })
        c.drawCircle(88f, 88f, 35f, p.apply { color = 0xFF303030.toInt() })
        c.drawCircle(88f, 88f, 30f, p.apply { color = Color.WHITE })
        return bmp
    }
}
