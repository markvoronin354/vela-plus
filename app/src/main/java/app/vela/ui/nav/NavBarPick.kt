package app.vela.ui.nav

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.vela.R
import app.vela.reports.ReportNavButton
import app.vela.reports.Reports
import app.vela.ui.ForkOptions
import app.vela.ui.VelaMenu
import app.vela.ui.VoiceAlertsOnly
import app.vela.ui.dpadHighlight
import app.vela.ui.icons.Sym
import app.vela.ui.item
import app.vela.ui.map.MapUiState
import app.vela.ui.map.MapViewModel
import app.vela.ui.settings.GroupDivider
import app.vela.ui.settings.Hint
import app.vela.ui.settings.SelectableRow
import app.vela.ui.settings.SubHead

/** Fork: a drive's buttons, each of which can stand on the navigation bar or float over the map. */
enum class NavPick(val key: String, val label: Int) {
    PAUSE("pause", R.string.fork_nav_pause),
    OVERVIEW("overview", R.string.fork_nav_overview),
    SOUND("sound", R.string.fork_nav_sound),
    SEARCH("search", R.string.fork_nav_search),
    REPORT("report", R.string.fork_nav_report),
    SAVER("saver", R.string.saver_open),
    NONE("none", R.string.fork_bar_none),
    ;

    /** Whether the button can do anything as the app is set up now. */
    fun usable(): Boolean = when (this) {
        REPORT -> Reports.shown()
        SAVER -> NavSaver.on.value
        else -> true
    }
}

/** Fork: which button stands on the navigation bar. The one there does not float as well. */
object NavBarPick {
    val picked = mutableStateOf(NavPick.PAUSE)

    /** The button to draw: pause stands in for one that cannot be used, and a replay sends no reports. */
    fun now(replaying: Boolean = false): NavPick =
        picked.value.takeIf { it.usable() && !(replaying && it == NavPick.REPORT) } ?: NavPick.PAUSE

    fun init(c: Context) {
        val saved = prefs(c).getString(KEY, null)
        picked.value = NavPick.entries.firstOrNull { it.key == saved }
            // Vela's own switch, from before there was a choice.
            ?: if (prefs(c).getBoolean("nav_pause_in_bar", true)) NavPick.PAUSE else NavPick.NONE
    }

    fun set(c: Context, pick: NavPick) {
        picked.value = pick
        prefs(c).edit().putString(KEY, pick.key).apply()
    }

    private fun prefs(c: Context) = c.getSharedPreferences("vela_settings", Context.MODE_PRIVATE)
    private const val KEY = "fork_nav_bar_button"
}

/** What the overview and search buttons do; both work on state the map screen holds. */
class NavButtonActions(val overview: () -> Unit, val search: () -> Unit)

/** The round buttons at the map's edge, without the one on the bar ([onBar]). */
@Composable
internal fun NavFloatingButtons(state: MapUiState, vm: MapViewModel, onBar: NavPick, actions: NavButtonActions) {
    val round = Modifier.dpadHighlight(CircleShape)
    if (onBar != NavPick.OVERVIEW && ForkOptions.navOverview.on.value) NavFab(actions.overview, round) { OverviewIcon(state) }
    if (onBar != NavPick.SOUND && ForkOptions.navSound.on.value) NavVoiceButton(muted = state.voiceMuted, onVoice = vm::setVoiceMode)
    // A drive on hold always shows the way to go on.
    if (onBar != NavPick.PAUSE && (ForkOptions.navPause.on.value || state.navPaused)) NavFab(vm::toggleNavPause, round) { PauseIcon(state) }
    if (onBar != NavPick.SEARCH && ForkOptions.navSearch.on.value) NavFab(actions.search, round) { SearchIcon() }
    if (onBar != NavPick.REPORT && !state.replaying && ForkOptions.navReport.on.value) ReportNavButton()
    if (onBar != NavPick.SAVER) NavSaverButton()
}

/** The bar's right slot, or null for an empty one. [closeList] folds the open step list away
 *  before a button that works on the map under it. */
internal fun navBarSlot(state: MapUiState, vm: MapViewModel, pick: NavPick, actions: NavButtonActions, closeList: () -> Unit = {}): (@Composable () -> Unit)? =
    when (pick) {
        NavPick.NONE -> null
        NavPick.PAUSE -> ({ NavBarButton(onClick = vm::toggleNavPause, filled = state.navPaused) { PauseIcon(state, BAR_ICON) } })
        NavPick.OVERVIEW -> ({ NavBarButton(onClick = { closeList(); actions.overview() }) { OverviewIcon(state, BAR_ICON) } })
        NavPick.SOUND -> ({ BarSoundButton(state.voiceMuted, vm::setVoiceMode) })
        NavPick.SEARCH -> ({ NavBarButton(onClick = { closeList(); actions.search() }) { SearchIcon(BAR_ICON) } })
        NavPick.REPORT -> ({ NavBarButton(onClick = Reports::open) { Icon(Sym.Warning, stringResource(R.string.rep_title), BAR_ICON) } })
        NavPick.SAVER -> ({ NavBarButton(onClick = NavSaver::open) { Icon(painterResource(R.drawable.ic_moon), stringResource(R.string.saver_open), BAR_ICON) } })
    }

private val BAR_ICON = Modifier.size(26.dp)

@Composable
private fun PauseIcon(state: MapUiState, modifier: Modifier = Modifier) =
    Icon(if (state.navPaused) Sym.PlayArrow else Sym.Pause, stringResource(if (state.navPaused) R.string.nav_resume else R.string.nav_pause), modifier)

@Composable
private fun OverviewIcon(state: MapUiState, modifier: Modifier = Modifier) =
    Icon(if (state.inNavOverview) Sym.ZoomInMap else Sym.ZoomOutMap, stringResource(if (state.inNavOverview) R.string.mapscreen_recenter else R.string.nav_overview), modifier)

@Composable
private fun SearchIcon(modifier: Modifier = Modifier) =
    Icon(Sym.Search, stringResource(R.string.place_search_along_route), modifier)

/** The speaker on the bar: its three choices open as a menu, since the bar has no room for the slide-out. */
@Composable
private fun BarSoundButton(muted: Boolean, onVoice: (muted: Boolean, alertsOnly: Boolean) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        NavBarButton(onClick = { open = true }) {
            Icon(
                if (!muted) Sym.VolumeUp else if (VoiceAlertsOnly.on.value) Sym.NotificationsActive else Sym.VolumeOff,
                stringResource(R.string.nav_voice_button), BAR_ICON,
            )
        }
        VelaMenu(expanded = open, onDismissRequest = { open = false }) {
            item(stringResource(R.string.settings_voice_mode_on), Sym.VolumeUp) { open = false; onVoice(false, false) }
            item(stringResource(R.string.settings_voice_mode_alerts), Sym.NotificationsActive) { open = false; onVoice(true, true) }
            item(stringResource(R.string.settings_voice_mode_off), Sym.VolumeOff) { open = false; onVoice(true, false) }
        }
    }
}

/** The choice in Settings > Navigation. */
@Composable
internal fun NavBarPickRows() {
    val context = LocalContext.current
    GroupDivider()
    SubHead(stringResource(R.string.fork_bar_button))
    Hint(stringResource(R.string.fork_bar_button_hint))
    NavPick.entries.filter { it.usable() }.forEach { pick ->
        SelectableRow(stringResource(pick.label), selected = NavBarPick.now() == pick, onClick = { NavBarPick.set(context, pick) })
    }
}
