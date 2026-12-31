package app.vela.ui

import androidx.compose.runtime.Composable
import app.vela.R
import app.vela.core.config.CalibrationStore
import app.vela.ui.map.SatDeep

/** Fork: whose photos satellite view shows. Esri's (Vela's own way, Google only past Esri's last
 *  level), or Google's at every zoom. "Use Vela without Google" always means Esri. */
internal object SatelliteSource {
    /** Google's deepest level, as in Vela's own close-ups. */
    private const val GOOGLE_MAX = 21f

    val google: Boolean get() = ForkOptions.googleSatellite.on.value && !GoogleFree.on.value

    /** Part of the map's style key, so a change reloads the style at once. */
    fun key(satelliteOn: Boolean): String = if (satelliteOn && google) "google" else "$satelliteOn"

    /** The base imagery's tile address and deepest level. */
    fun base(esri: String): Pair<String, Float> =
        if (google) CalibrationStore.latest.satelliteTileUrl to GOOGLE_MAX else esri to SatDeep.BASE_MAX.toFloat()

    /** The cover past Esri's last level ([SatDeep.forStyle]); none over Google's own photos. */
    fun deep(satDeep: Int): Int = if (google) 0 else SatDeep.forStyle(satDeep, GoogleFree.on.value)
}

@Composable
internal fun SatelliteSourceRow() {
    ForkRow(ForkOptions.googleSatellite, R.string.fork_google_satellite, R.string.fork_google_satellite_hint)
}
