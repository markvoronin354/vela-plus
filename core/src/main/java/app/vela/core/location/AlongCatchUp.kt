package app.vela.core.location

/**
 * Says when the drive's arrow has fallen behind the car. [AlongRouteFilter] trusts its own
 * reckoning over a fix with a wide accuracy, so when the position moves ahead at once (a corner cut
 * short, a fix catching up) it closes a tenth of the gap per fix and the arrow trails for seconds.
 * One fix ahead can be noise; [FIXES] in a row that far ahead are where the car is.
 */
class AlongCatchUp {
    private var ahead = 0

    /** Takes how far a fix is ahead of the estimate, in meters. True when the estimate should go to the fix. */
    fun due(gapM: Double): Boolean {
        ahead = if (gapM >= GAP_M) ahead + 1 else 0
        if (ahead < FIXES) return false
        ahead = 0
        return true
    }

    companion object {
        const val GAP_M = 8.0
        const val FIXES = 2
    }
}
