package app.vela.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import app.vela.MainActivity
import app.vela.R
import app.vela.core.google.GoogleAccount
import app.vela.core.model.PlaceList
import app.vela.reports.Reports
import app.vela.ui.map.PoiIcons
import app.vela.ui.nav.NavBarPick
import app.vela.ui.nav.NavPick
import app.vela.ui.settings.GroupDivider
import app.vela.ui.settings.SettingsGroup
import app.vela.ui.settings.SubHead
import app.vela.ui.settings.ToggleRow

/** Fork: one on/off choice kept in Vela's settings, so Vela's own backup carries it. */
class ForkSwitch internal constructor(private val key: String, private val default: Boolean) {
    val on = mutableStateOf(default)

    internal fun init(c: Context) { on.value = prefs(c).getBoolean(key, default) }

    fun set(c: Context, value: Boolean) {
        on.value = value
        prefs(c).edit().putBoolean(key, value).apply()
    }

    private fun prefs(c: Context) = c.getSharedPreferences("vela_settings", Context.MODE_PRIVATE)
}

/** Fork: the small choices that came over from the Google Maps module. */
object ForkOptions {
    /** Search results start nearest first. */
    val sortNearest = ForkSwitch("fork_sort_nearest", true)
    /** The arrow that copies a suggestion into the search box. */
    val fillArrows = ForkSwitch("fork_fill_arrows", false)
    /** The screen's fastest rate everywhere, see [NavRefreshRate]. */
    val fastScreen = ForkSwitch("fork_fast_screen", false)
    /** Bottom sheets and the drive's bar as cards clear of the screen's edges. */
    val floating = ForkSwitch("fork_floating", true)
    val drivingShortcut = ForkSwitch("fork_driving_shortcut", true)
    val navCompass = ForkSwitch("fork_nav_compass", true)
    val navOverview = ForkSwitch("fork_nav_overview", true)
    val navSound = ForkSwitch("fork_nav_sound", true)
    val navPause = ForkSwitch("fork_nav_pause", true)
    val navSearch = ForkSwitch("fork_nav_search", true)
    val navReport = ForkSwitch("fork_nav_report", true)
    val mapLocate = ForkSwitch("fork_map_locate", true)
    val mapReport = ForkSwitch("fork_report_button", true)
    /** The OpenStreetMap and imagery credits over the map. Settings > About names the sources either way. */
    val mapCredits = ForkSwitch("fork_map_credits", true)
    /** Google's photos in satellite view, see [SatelliteSource]. */
    val googleSatellite = ForkSwitch("fork_google_satellite", false)

    fun init(c: Context) {
        listOf(sortNearest, fillArrows, fastScreen, floating, drivingShortcut, navCompass, navOverview, navSound, navPause, navSearch, navReport, mapLocate, mapReport, mapCredits, googleSatellite).forEach { it.init(c) }
        NavBarPick.init(c)
        DrivingShortcut.sync(c)
    }

    /** The order the results list opens in, as SearchResults counts them: 0 relevance, 2 distance.
     *  An opened list keeps its own order. */
    fun startSort(listName: String?): Int = if (sortNearest.on.value && listName == null) 2 else 0

    fun labels(lists: List<PlaceList>): PlaceList? = lists.firstOrNull { it.id == GoogleAccount.LABELS_ID }
}

/** Fork: "Driving" in the app icon's menu: driving mode, no destination. */
object DrivingShortcut {
    const val ACTION = "app.vela.action.DRIVING"
    private const val ID = "fork-driving"

    /** Puts the entry in the icon's menu or takes it out. */
    fun sync(context: Context) {
        val app = context.applicationContext
        val on = ForkOptions.drivingShortcut.on.value
        kotlin.concurrent.thread(name = "driving-shortcut") {
            runCatching {
                if (!on) { ShortcutManagerCompat.removeDynamicShortcuts(app, listOf(ID)); return@runCatching }
                val label = app.getString(R.string.fork_driving)
                val icon = runCatching { IconCompat.createWithAdaptiveBitmap(PoiIcons.shortcutIcon(app, "drive", false)) }
                    .getOrElse { IconCompat.createWithResource(app, R.mipmap.ic_launcher) }
                ShortcutManagerCompat.addDynamicShortcuts(
                    app,
                    listOf(
                        ShortcutInfoCompat.Builder(app, ID).setShortLabel(label).setIcon(icon)
                            .setIntent(Intent(app, MainActivity::class.java).setAction(ACTION).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP))
                            .build(),
                    ),
                )
            }.onFailure { android.util.Log.w("VelaShortcut", "driving shortcut", it) }
        }
    }
}

/** Fork: the floating theme. Sheets take their place and shape from here. */
object Floating {
    private val SIDE = 8.dp
    private val UNDER = 4.dp

    /** Clear of the edges and of the system's bar, whose space the sheet then no longer keeps inside. */
    @Composable
    fun Modifier.floatingSheet(): Modifier =
        if (ForkOptions.floating.on.value) navigationBarsPadding().padding(start = SIDE, end = SIDE, bottom = UNDER) else this

    @Composable
    fun shape(top: Dp = 20.dp): Shape =
        if (ForkOptions.floating.on.value) RoundedCornerShape(app.vela.ui.theme.AppSkin.now.sheetCorner) else RoundedCornerShape(topStart = top, topEnd = top)
}

/** The rows the choices take in Settings, one group per page. */
@Composable
internal fun ForkRow(option: ForkSwitch, label: Int, hint: Int? = null, changed: (Context) -> Unit = {}) {
    val context = LocalContext.current
    ToggleRow(
        label = stringResource(label), hint = hint?.let { stringResource(it) }, checked = option.on.value,
        onCheckedChange = { option.set(context, it); changed(context) },
    )
}

@Composable
internal fun NavButtonRows() {
    GroupDivider()
    SubHead(stringResource(R.string.fork_nav_buttons))
    // The one on the navigation bar does not float, whatever its switch says.
    val onBar = NavBarPick.now()
    fun hint(pick: NavPick, own: Int? = null) = if (onBar == pick) R.string.fork_nav_on_bar else own
    ForkRow(ForkOptions.navCompass, R.string.fork_nav_compass, R.string.fork_nav_compass_hint)
    ForkRow(ForkOptions.navOverview, R.string.fork_nav_overview, hint(NavPick.OVERVIEW))
    ForkRow(ForkOptions.navSound, R.string.fork_nav_sound, hint(NavPick.SOUND))
    ForkRow(ForkOptions.navPause, R.string.fork_nav_pause, hint(NavPick.PAUSE, R.string.fork_nav_pause_hint))
    ForkRow(ForkOptions.navSearch, R.string.fork_nav_search, hint(NavPick.SEARCH))
    if (Reports.possible()) ForkRow(ForkOptions.navReport, R.string.fork_nav_report, hint(NavPick.REPORT, R.string.fork_nav_report_hint))
}

/** The browse map's four buttons, top to bottom as they stand. */
@Composable
internal fun MapButtonRows() {
    val context = LocalContext.current
    SettingsGroup(stringResource(R.string.fork_map_buttons)) {
        ToggleRow(stringResource(R.string.map_layers), LayersButton.on.value, { LayersButton.set(context, it) })
        GroupDivider()
        if (Reports.possible()) {
            ForkRow(ForkOptions.mapReport, R.string.fork_nav_report)
            GroupDivider()
        }
        ToggleRow(
            stringResource(R.string.settings_parking_button), ParkingButton.on.value, { ParkingButton.set(context, it) },
            hint = stringResource(R.string.fork_map_parking_hint),
        )
        GroupDivider()
        ForkRow(ForkOptions.mapLocate, R.string.fork_map_locate)
    }
}
