package app.vela.ui.nav

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.vela.R
import app.vela.core.nav.CardSteps
import app.vela.core.util.RoadNameShort
import app.vela.ui.LockScreenNav
import app.vela.ui.NavRefreshRate
import app.vela.ui.dpadHighlight
import app.vela.ui.formatArrivalClock
import app.vela.ui.formatDistance
import app.vela.ui.formatDuration
import app.vela.ui.formatSpeed
import app.vela.ui.formatSpeedLimit
import app.vela.ui.icons.Sym
import app.vela.ui.map.MapUiState
import app.vela.ui.map.MapViewModel
import app.vela.ui.settings.GroupDivider
import app.vela.ui.settings.Hint
import app.vela.ui.settings.ToggleRow

/** The moon among a drive's round buttons. */
@Composable
internal fun NavSaverButton() {
    if (NavSaver.on.value && NavSaver.button.value) {
        NavFab(onClick = NavSaver::open) { Icon(painterResource(R.drawable.ic_moon), contentDescription = stringResource(R.string.saver_open)) }
    }
}

/** The power saving screen over its map ([NavSaverMap]): the turn at the top, the trip at the
 *  bottom, white on black. A tap ends it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NavSaverScreen(vm: MapViewModel) {
    if (!NavSaver.showing || LockScreenNav.glance.value) return
    val state by vm.state.collectAsStateWithLifecycle()
    if (!state.navigating) return
    val view = LocalView.current
    DisposableEffect(view) {
        // The system bars would be the brightest thing left, and dark on black in the light theme.
        val bars = ViewCompat.getWindowInsetsController(view)
        bars?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { bars?.show(WindowInsetsCompat.Type.systemBars()) }
    }
    val top = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    Box(
        Modifier.fillMaxSize()
            .background(if (NavSaverMap.ready.value) Color.Transparent else Color.Black)
            // dpad-ok: a key press ends the screen in MainActivity.dispatchKeyEvent.
            .pointerInput(Unit) { detectTapGestures { NavSaver.end() } },
    ) {
        Box(Modifier.fillMaxWidth().height(top).background(Color.Black))
        SaverTurn(state, Modifier.align(Alignment.TopStart).padding(start = 8.dp, end = 8.dp, top = top + 6.dp))
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
            if (NavSaver.speed.value) SaverSpeed(state)
            Column(
                Modifier.fillMaxWidth().background(Color.Black).navigationBarsPadding().padding(top = 14.dp, bottom = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(formatDuration(state.nav.remainingDuration), color = Color.White, fontSize = 25.sp, lineHeight = 30.sp)
                Text(
                    formatDistance(state.nav.remainingDistance) + "  \u2022  " + formatArrivalClock(state.nav.remainingDuration),
                    color = Color.White, fontSize = 17.sp,
                )
            }
        }
    }
}

private val SaverCard = Color(0xFF131313)

/** The turn card, by the same rules as the drive's own (`CardSteps`, `DriveNames`). */
@Composable
private fun SaverTurn(state: MapUiState, modifier: Modifier) {
    val steps = state.activeRoute?.maneuvers
    val at = state.nav.stepIndex
    val off = CardSteps.offLine(state.nav)
    val m = if (off != null) null else steps?.getOrNull(at)?.let { DriveNames.step(it, state.roadNameLatin) }
    val next = if (m == null || steps == null || !isCompoundNext(CardSteps.gapM(steps, at))) null else steps.getOrNull(CardSteps.next(steps, at))
    Column(modifier) {
        Column(Modifier.fillMaxWidth().background(SaverCard, RoundedCornerShape(24.dp, 24.dp, 24.dp, if (next != null) 0.dp else 24.dp)).padding(vertical = 14.dp)) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                val glyph = when {
                    off == CardSteps.OffLine.NO_SIGNAL -> Sym.PublicOff
                    off != null -> Sym.Refresh
                    m == null -> null
                    isRoundabout(m.type) -> rememberRoundaboutGlyph(m.roundabout)
                    else -> maneuverIcon(m.type)
                }
                if (glyph != null) Icon(glyph, contentDescription = null, tint = Color.White, modifier = Modifier.size(56.dp))
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Text(
                        when (off) {
                            CardSteps.OffLine.NO_SIGNAL -> stringResource(R.string.nav_no_signal)
                            CardSteps.OffLine.REROUTING -> stringResource(R.string.nav_rerouting)
                            null -> formatDistance(state.nav.distanceToNextManeuver)
                        },
                        color = Color.White, fontSize = 22.sp, lineHeight = 26.sp,
                    )
                    val back = state.nav.backToRoute
                    val road = m?.road?.takeIf { it.isNotBlank() }
                    val line = when {
                        back != null -> AnnotatedString(stringResource(backToRouteRes(back.side), formatDistance(back.meters)))
                        off != null -> null
                        road != null -> roadNames(RoadNameShort.inText(road, road))
                        else -> AnnotatedString(DriveNames.text(state.maneuverText, state.roadNameLatin))
                    }
                    if (line != null) Text(
                        line, color = Color.White, fontSize = if (road != null) 28.sp else 22.sp, lineHeight = if (road != null) 34.sp else 28.sp,
                        fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (m?.mayBeBanned == true) TurnBanWarning(Color.White, Modifier.padding(start = 18.dp, top = 8.dp))
            if (m != null && m.lanes.isNotEmpty() && state.nav.distanceToNextManeuver < SAVER_LANES_M) {
                Box(Modifier.fillMaxWidth().padding(top = 10.dp), contentAlignment = Alignment.Center) { LaneDiagram(m.lanes, m.type, on = Color.White) }
            }
        }
        if (next != null) Row(
            Modifier.background(SaverCard, RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp)).padding(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.nav_compound_then).replaceFirstChar { it.titlecase() }, color = Color.White, fontSize = 20.sp)
            Icon(
                if (isRoundabout(next.type)) rememberRoundaboutGlyph(next.roundabout) else maneuverIcon(next.type),
                contentDescription = null, tint = Color.White, modifier = Modifier.padding(start = 6.dp).size(28.dp),
            )
        }
    }
}

private const val SAVER_LANES_M = 800.0

@Composable
private fun SaverSpeed(state: MapUiState) {
    val limit = state.speedLimitKmh ?: state.speedLimitOverlayKmh
    val speed = state.mySpeed?.takeIf { !state.myLocationStale }?.let { formatSpeed(it) }
    if (speed == null && limit == null) return
    Column(Modifier.padding(start = 12.dp, bottom = 12.dp).background(SaverCard, RoundedCornerShape(16.dp)).padding(horizontal = 14.dp, vertical = 8.dp)) {
        speed?.let { (v, unit) -> Text("$v $unit", color = Color.White, fontSize = 22.sp, fontWeight = if (limit != null && v > formatSpeedLimit(limit).first) FontWeight.Black else FontWeight.Medium) }
        limit?.let { val (v, unit) = formatSpeedLimit(it); Text(stringResource(R.string.saver_limit, "$v $unit"), color = Color(0xFFBDC1C6), fontSize = 14.sp) }
    }
}

/** The rows of Settings > Navigation, inside its first group. */
@Composable
internal fun NavPowerSettings() {
    val context = LocalContext.current
    GroupDivider()
    // Read again when the screen's resolution changes, which can change its rates.
    val rates = remember(LocalConfiguration.current) { NavRefreshRate.supported(context) }
    RateChoices(R.string.saver_rate, R.string.saver_rate_hint, rates, NavRefreshRate.hz.intValue) { NavRefreshRate.set(context, it) }
    GroupDivider()
    ToggleRow(
        label = stringResource(R.string.saver_title), hint = stringResource(R.string.saver_hint),
        checked = NavSaver.on.value, onCheckedChange = { NavSaver.setOn(context, it) },
    )
    if (!NavSaver.on.value) return
    RateChoices(R.string.saver_black_rate, R.string.saver_black_rate_hint, rates, NavRefreshRate.blackHz.intValue) { NavRefreshRate.setBlack(context, it) }
    ToggleRow(label = stringResource(R.string.saver_button), hint = if (NavBarPick.now() == NavPick.SAVER) stringResource(R.string.fork_nav_on_bar) else null, checked = NavSaver.button.value, onCheckedChange = { NavSaver.setButton(context, it) })
    ToggleRow(label = stringResource(R.string.saver_speed), checked = NavSaver.speed.value, onCheckedChange = { NavSaver.setSpeed(context, it) })
    ToggleRow(
        label = stringResource(R.string.saver_near), hint = stringResource(R.string.saver_near_hint),
        checked = NavSaver.nearTurns.value, onCheckedChange = { NavSaver.setNearTurns(context, it) },
    )
    Choices(R.string.saver_idle, null, NavSaver.IDLE_CHOICES, NavSaver.idleS.intValue, { NavSaver.setIdle(context, it) }) {
        when {
            it == 0 -> stringResource(R.string.saver_idle_off)
            it < 60 -> stringResource(R.string.saver_seconds, it)
            else -> stringResource(R.string.saver_minutes, it / 60)
        }
    }
}

/** The refresh rates, the ones not among the screen's [rates] grayed out. */
@Composable
private fun RateChoices(title: Int, hint: Int, rates: Set<Int>, picked: Int, onPick: (Int) -> Unit) =
    Choices(title, hint, NavRefreshRate.CHOICES, picked, onPick, enabled = { NavRefreshRate.available(it, rates) }) {
        if (it == 0) stringResource(R.string.saver_rate_own) else stringResource(R.string.saver_hz, it)
    }

@Composable
private fun Choices(title: Int, hint: Int?, values: List<Int>, picked: Int, onPick: (Int) -> Unit, enabled: (Int) -> Boolean = { true }, name: @Composable (Int) -> String) {
    Column(Modifier.padding(vertical = 8.dp)) {
        Text(stringResource(title), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 16.dp))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            values.forEach {
                FilterChip(selected = it == picked, enabled = enabled(it), onClick = { onPick(it) }, label = { Text(name(it)) }, shape = CircleShape, modifier = Modifier.dpadHighlight(CircleShape))
            }
        }
        if (hint != null) Hint(stringResource(hint))
    }
}
