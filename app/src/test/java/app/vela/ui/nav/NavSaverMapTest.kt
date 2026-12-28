package app.vela.ui.nav

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NavSaverMapTest {
    @Test fun `only roads are drawn of the network`() {
        for (id in listOf("road_minor", "road_motorway", "bridge_street", "tunnel_link", "road_service_track")) assertTrue(id, NavSaverMap.isRoad(id, "transportation"))
        for (id in listOf("road_minor_casing", "road_major_rail", "road_path_pedestrian", "vela-trails", "bridge_transit_rail_hatching")) assertFalse(id, NavSaverMap.isRoad(id, "transportation"))
        assertFalse(NavSaverMap.isRoad("waterway_river", "waterway"))
    }

    @Test fun `the route and the arrow stay`() {
        for (id in listOf("vela-route", "vela-route-ahead-b", "vela-me-arrow")) assertTrue(id, NavSaverMap.stays(id))
        for (id in listOf("vela-flock", "vela-turn-arrows", "highway-name-minor", "building", "vela-route-ol")) assertFalse(id, NavSaverMap.stays(id))
    }
}
