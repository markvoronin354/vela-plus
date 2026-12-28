package app.vela.ui.map

import app.vela.ui.MapColors
import org.maplibre.android.style.layers.PropertyFactory

/** Fork: the map colors an app theme brings ([app.vela.ui.theme.Skin.mapPalette]), chosen by eye
 *  and not sampled: warm land, white streets with a soft edge, yellow freeways. */
internal val APPLE_DARK = DarkPalette(
    land = "#2c2d30", water = "#17344c", green = "#2a3f30", pitch = "#30503a",
    minor = "#4e5056", service = "#404247", major = "#63666e", motorway = "#85734a",
    building = "#3a3b3f", buildingLine = "#4a4b50",
    other = "#323337", commercial = "#35332f", plaza = "#3a3b3f",
    label = "#e5e5ea", halo = "#232427", trails = "#5d8f5a", bike = "#4fae74",
    hillShadow = "#141416", hillHighlight = "#55565c", hillExaggeration = 0.4f,
)

internal object AppleLight {
    const val LAND = "#f5f2ea"
    const val WATER = "#a6d8f0"
    const val BUILDING = "#e9e4d9"
    const val BUILDING_LINE = "#d8d2c5"
}

/** Classic by day has the same bones (white streets, yellow freeways), so this recolors it. */
internal fun applyAppleLight(style: StyleLayers) {
    applyClassicLight(style)
    fun fill(color: String, vararg ids: String) = ids.forEach { style.getLayer(it)?.setProperties(PropertyFactory.fillColor(color)) }
    fun line(color: String, vararg ids: String) = ids.forEach { style.getLayer(it)?.setProperties(PropertyFactory.lineColor(color)) }
    style.getLayer("background")?.setProperties(PropertyFactory.backgroundColor(AppleLight.LAND))
    // Classic paints every neutral landuse in its own land color.
    style.layers.forEach { l ->
        if (l is org.maplibre.android.style.layers.FillLayer && (l.id.startsWith("landuse") || l.id.startsWith("landcover"))) fill(AppleLight.LAND, l.id)
    }
    fill(AppleLight.WATER, "water")
    fill("#cbe8b5", "park")
    fill("#d9edc6", "landcover_grass")
    fill("#c2e2ae", "landcover_wood")
    fill("#cfe6c9", "vela-wetland")
    fill("#b5dd9c", "vela-pitch", "landuse_pitch", "landuse_track")
    fill("#ece7dc", "vela-plaza")
    fill("#f8eedb", "vela-commercial")
    fill("#f1e9dc", "landuse_school")
    style.getLayer("building")?.setProperties(
        PropertyFactory.fillColor(AppleLight.BUILDING), PropertyFactory.fillOutlineColor(AppleLight.BUILDING_LINE),
    )
    style.getLayer("building-3d")?.setProperties(PropertyFactory.fillExtrusionColor(AppleLight.BUILDING))
    line("#8fbf7f", "vela-trails")
    line("#3a9d5d", "vela-bikeroutes")
    line("#fbd574", "road_motorway", "road_motorway_link", "bridge_motorway", "bridge_motorway_link")
    line("#e3ac4c", "road_motorway_casing", "road_motorway_link_casing", "bridge_motorway_casing", "bridge_motorway_link_casing")
    line("#d0cabd", "road_trunk_primary_casing", "bridge_trunk_primary_casing", "road_secondary_tertiary_casing", "bridge_secondary_tertiary_casing")
    line("#dcd7cc", "road_minor_casing", "road_link_casing", "road_service_track_casing", "bridge_street_casing", "bridge_link_casing", "bridge_service_track_casing")
}

/** What draws beside or over the basemap in its own colors, for a theme's palette; null for Vela's. */
internal object SkinMap {
    fun land(dark: Boolean): String? = pick(dark, APPLE_DARK.land, AppleLight.LAND)
    fun building(dark: Boolean): String? = pick(dark, APPLE_DARK.building, AppleLight.BUILDING)
    fun buildingLine(dark: Boolean): String? = pick(dark, APPLE_DARK.buildingLine, AppleLight.BUILDING_LINE)

    private fun pick(dark: Boolean, night: String, day: String) = if (!MapColors.apple()) null else if (dark) night else day
}
