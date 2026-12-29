package app.vela.core.data

import app.vela.core.data.naming.StretchNamer
import app.vela.core.model.Route
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The waits a mid-drive reroute does not sit out (fork). The car covers 12 m or more in each second
 * the old route stays up, so a late helper service is left behind once another source has answered.
 */
object FastReroute {
    /** The open router answers a reroute in 0.2 to 0.9 s. Past this, a Google route already back is used. */
    const val OPEN_WAIT_MS = 1_500L

    /** The map matcher answers in 0.35 to 1.2 s or not at all. Past this, the map tiles' street names are used. */
    const val MATCH_WAIT_MS = 350L

    /**
     * The open router's routes, or none when it is still out after [waitMs] and Google has a route.
     * With Google out too, whichever answers first with a route decides. [open] must not be a child
     * of the caller's scope, which would wait for its blocking call.
     */
    suspend fun openOrGoogle(open: Deferred<List<Route>>, google: Deferred<List<Route>>, waitMs: Long = OPEN_WAIT_MS): List<Route> {
        withTimeoutOrNull(waitMs) { open.await() }?.let { return it }
        val googleHasRoute = select<Boolean?> {
            open.onAwait { null }
            google.onJoin { true }
        } != null && try {
            google.await().isNotEmpty()
        } catch (c: CancellationException) {
            throw c
        } catch (t: Throwable) {
            false
        }
        return if (googleHasRoute) emptyList() else open.await()
    }

    /**
     * One stretch's steps from [match] when it answers within [waitMs], else from whichever of
     * [match] and [tiles] is first with street names. The tiles are asked for at once. The matcher's
     * call blocks, so it runs outside the scope and is left to its own timeout. A match that came
     * without street names is put together with the tiles by [merge].
     */
    internal suspend fun matchOrTiles(
        match: suspend () -> StretchNamer.Named?,
        tiles: suspend () -> StretchNamer.Named?,
        waitMs: Long,
        merge: (StretchNamer.Named, StretchNamer.Named?) -> StretchNamer.Named = { m, _ -> m },
    ): StretchNamer.Named? {
        val m = CoroutineScope(Dispatchers.IO).async { runCatching { match() }.getOrNull() }
        try {
            return coroutineScope {
                val t = async { tiles() }
                val early = withTimeoutOrNull(waitMs) { m.await() }
                if (early != null && !early.noEdges) {
                    t.cancel()
                    return@coroutineScope early
                }
                val tiled = select<StretchNamer.Named?> {
                    if (!m.isCompleted) m.onAwait { got -> got?.takeIf { !it.noEdges } }
                    t.onAwait { it }
                } ?: t.await()
                val nameless = if (m.isCompleted) m.await()?.takeIf { it.noEdges } else null
                when {
                    nameless != null -> merge(nameless, tiled)
                    tiled?.source == StretchNamer.Source.MATCHED -> tiled.also { t.cancel() }
                    tiled?.source == StretchNamer.Source.TILES -> tiled
                    else -> m.await() ?: tiled // no name on the tiles: the matcher's steps are better than bends alone
                }
            }
        } finally {
            m.cancel()
        }
    }
}
