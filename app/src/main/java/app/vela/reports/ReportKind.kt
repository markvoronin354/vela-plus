package app.vela.reports

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import app.vela.R
import app.vela.ui.icons.Sym

/** What can be reported, in the order of Google Maps' own menu. [type] is Maps' name for it. */
enum class ReportKind(val type: String, val label: Int, val color: Color, val icon: () -> ImageVector) {
    CRASH("INCIDENT_CRASH", R.string.rep_crash, Color(0xFFD93025), { Sym.DirectionsCar }),
    POLICE("INCIDENT_POLICE_PRESENCE", R.string.rep_police, Color(0xFF1A73E8), { Sym.Shield }),
    SPEED_TRAP("INCIDENT_MOBILE_CAMERA", R.string.rep_speed_trap, Color(0xFF1A73E8), { Sym.Speed }),
    SPEED_CAMERA("INCIDENT_MOBILE_SPEED_CAMERA", R.string.rep_speed_camera, Color(0xFF1A73E8), { Sym.Videocam }),
    SLOWDOWN("INCIDENT_SUSPECTED_JAM", R.string.rep_slowdown, Color(0xFFC26401), { Sym.Traffic }),
    CONSTRUCTION("INCIDENT_CONSTRUCTION", R.string.rep_construction, Color(0xFFC26401), { Sym.Warning }),
    LANE_CLOSURE("INCIDENT_LANE_CLOSURE", R.string.rep_lane_closure, Color(0xFFC26401), { Sym.Remove }),
    STALLED("INCIDENT_STALLED_VEHICLE", R.string.rep_stalled, Color(0xFFC26401), { Sym.Pause }),
    OBJECT("INCIDENT_OBJECT_ON_ROAD", R.string.rep_object, Color(0xFFC26401), { Sym.Category });

    companion object {
        private val usual = listOf(CRASH, POLICE, SLOWDOWN, CONSTRUCTION, LANE_CLOSURE, OBJECT)

        /** The kinds to show for the types Maps said it offers; the usual ones before it has said. */
        fun shown(offered: Collection<String>): List<ReportKind> = entries.filter { it.type in offered }.ifEmpty { usual }
    }
}

/** Where a report is made from. */
data class Fix(val lat: Double, val lng: Double, val time: Long, val accuracy: Float, val bearing: Float?, val speed: Float?)

/** What is asked of Maps. [real] is the one thing that lets a report leave; the module rehearses without it. */
data class ReportRequest(val type: String, val fix: Fix, val real: Boolean)

/** How a request ended, from the module's word for it. */
enum class ReportResult(val status: String?, val text: Int) {
    ACCEPTED("accepted", R.string.rep_accepted),
    REHEARSED("rehearsed", R.string.rep_rehearsed),
    UNCONFIRMED("unconfirmed", R.string.rep_unconfirmed),
    UNAVAILABLE("unavailable", R.string.rep_unavailable),
    NOT_READY("not_ready", R.string.rep_not_ready),
    BAD_LOCATION("bad_location", R.string.rep_no_location),
    BUSY("busy", R.string.rep_busy),
    FAILED("failed", R.string.rep_failed),
    /** The request was handed over and nothing came back, so it may have left. */
    NO_ANSWER(null, R.string.rep_no_answer);

    companion object {
        fun of(status: String?): ReportResult = entries.firstOrNull { it.status == status } ?: NO_ANSWER
    }
}
