package app.vela.core.data

import app.vela.core.model.TravelMode
import java.net.URLDecoder

/**
 * Fork: Apple Maps web links as a [MapLink], read on the phone without asking Apple.
 *  - `maps.apple.com/place?coordinate=47.6,-122.3&name=Pike+Place&address=...` and the older
 *    `maps.apple.com/?ll=47.6,-122.3&q=Pike+Place`: a named point
 *  - `maps.apple.com/search?query=coffee&center=...` and the older `?q=coffee&sll=...`: a search
 *  - `maps.apple.com/directions?source=A&destination=B&mode=walking` and the older
 *    `?saddr=A&daddr=B&dirflg=w`: directions
 * A short `maps.apple/p/...` link is resolved first, by [ShortLinks].
 */
object AppleMapsLink {
    private val LINK = Regex("""^(?:https?://)?(?:beta\.)?maps\.apple\.com(?:[/?].*)?$""", RegexOption.IGNORE_CASE)
    private val SHORT = Regex("""^(?:https?://)?maps\.apple/\S+$""", RegexOption.IGNORE_CASE)
    private val HERE = setOf("current location", "current+location", "my location", "here")

    fun isLink(raw: String): Boolean = LINK.matches(raw.trim())
    fun isShort(raw: String): Boolean = SHORT.matches(raw.trim())

    fun parse(raw: String): MapLink? {
        if (!isLink(raw)) return null
        val all = raw.trim().substringAfter('?', "").substringBefore('#').split('&').mapNotNull { p ->
            val value = decode(p.substringAfter('=', "")).trim()
            if (value.isEmpty()) null else p.substringBefore('=').lowercase() to value
        }
        fun of(vararg keys: String): String? = keys.firstNotNullOfOrNull { k -> all.firstOrNull { it.first == k }?.second }

        of("daddr", "destination")?.let { d ->
            val dest = end(d) ?: return null
            val mode = when (of("mode", "dirflg")?.lowercase()) {
                "driving", "d" -> TravelMode.DRIVE
                "walking", "w" -> TravelMode.WALK
                "transit", "r" -> TravelMode.TRANSIT
                "cycling", "c", "b" -> TravelMode.BICYCLE
                else -> null
            }
            return dest.copy(
                directions = true, origin = of("saddr", "source")?.let(::end), mode = mode,
                stops = all.filter { it.first == "waypoint" }.mapNotNull { end(it.second) },
            )
        }
        val zoom = of("z")?.toDoubleOrNull()?.takeIf { it in 1.0..21.0 }
        val at = of("coordinate", "ll")?.let(MapLinkParser::pairOf)
        val name = of("name", "q", "query")
        name?.let(MapLinkParser::pairOf)?.takeIf { at == null }?.let { (la, ln) -> return MapLink(lat = la, lng = ln, zoom = zoom) }
        if (at != null) return MapLink(query = name ?: of("address"), lat = at.first, lng = at.second, zoom = zoom, pinned = name != null)
        // No point of its own: a search, near the place the link gives.
        val near = of("center", "sll", "near")?.let(MapLinkParser::pairOf)
        val text = of("address")?.let { a -> if (name != null && name !in a) "$name, $a" else a } ?: name
        return MapLink(query = text, lat = near?.first, lng = near?.second, zoom = zoom).takeIf { it.hasTarget }
    }

    private fun end(v: String): MapLink? = when {
        v.lowercase() in HERE -> null
        else -> MapLinkParser.pairOf(v)?.let { MapLink(lat = it.first, lng = it.second) } ?: MapLink(query = v)
    }

    private fun decode(s: String) = runCatching { URLDecoder.decode(s, "UTF-8") }.getOrDefault(s)
}
