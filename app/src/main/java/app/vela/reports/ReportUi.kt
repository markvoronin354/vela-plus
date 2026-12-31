package app.vela.reports

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.vela.R
import app.vela.ui.icons.Sym
import app.vela.ui.map.mapButtonColor
import app.vela.ui.map.mapButtonInk
import app.vela.ui.nav.NavFab
import app.vela.ui.settings.GroupDivider
import app.vela.ui.settings.Hint
import app.vela.ui.settings.SettingsGroup
import app.vela.ui.settings.ToggleRow

/** The report button among a drive's round buttons. */
@Composable
internal fun ReportNavButton() {
    if (Reports.shown()) NavFab(onClick = Reports::open) { Icon(Sym.Warning, contentDescription = stringResource(R.string.rep_title)) }
}

/** The report button on the browse map, [bottom] above the edge: over the parking button, or in its place. */
@Composable
internal fun BoxScope.ReportMapButton(dark: Boolean, bottom: Dp) {
    if (!Reports.onMap()) return
    val shape = app.vela.ui.MapButtonShape.shape()
    Surface(
        onClick = Reports::open, shape = shape, color = mapButtonColor(dark), contentColor = mapButtonInk(dark), shadowElevation = 6.dp, border = app.vela.ui.map.mapButtonRing(dark),
        modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 20.dp, bottom = bottom).size(48.dp),
    ) { Box(contentAlignment = Alignment.Center) { Icon(Sym.Warning, contentDescription = stringResource(R.string.rep_title)) } }
}

/** The report sheet and the strip that follows it; drawn once, above everything ([app.vela.MainActivity]). */
@Composable
internal fun ReportOverlay() {
    // The strip on its way out keeps the words it last had.
    val last = remember { arrayOfNulls<Reports.Strip>(1) }
    val strip = Reports.strip ?: last[0]
    last[0] = strip
    AnimatedVisibility(Reports.strip != null, enter = slideInVertically(RISE) { it / 6 } + fadeIn(), exit = slideOutVertically(DROP) { it / 6 } + fadeOut(tween(DROP_MS))) {
        strip?.let { ReportStrip(it) }
    }
    // The shade fades while the card slides, so each part carries its own motion.
    AnimatedVisibility(Reports.sheet, enter = EnterTransition.None, exit = ExitTransition.None) { ReportSheet() }
}

private const val DROP_MS = 200
private val RISE = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow, visibilityThreshold = IntOffset(1, 1))
private val DROP = tween<IntOffset>(DROP_MS, easing = FastOutLinearInEasing)

@Composable
private fun AnimatedVisibilityScope.ReportSheet() {
    // Drawn in the app, not a Dialog: a dialog window is placed under the status bar at full height,
    // which pushes its bottom off the screen.
    BackHandler(enabled = Reports.sheet, onBack = Reports::close)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        Box(
            Modifier.animateEnterExit(fadeIn(), fadeOut(tween(DROP_MS))).fillMaxSize().background(Color.Black.copy(alpha = 0.5f))
                .clickable(remember { MutableInteractionSource() }, indication = null, onClick = Reports::close),
        )
        Surface(
            // Takes taps that miss a tile, so they do not close the sheet.
            onClick = {}, shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.animateEnterExit(slideInVertically(RISE) { it }, slideOutVertically(DROP) { it }).statusBarsPadding().navigationBarsPadding().padding(12.dp).widthIn(max = 560.dp).fillMaxWidth(),
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.rep_title), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    IconButton(Reports::close) { Icon(Sym.Close, contentDescription = stringResource(R.string.rep_close)) }
                }
                if (Reports.practice) Note(R.string.rep_practice_note, MaterialTheme.colorScheme.primary)
                // Said only when it stands in the way; a report can be tapped while Maps wakes.
                if (Reports.state != null && Reports.state !is MapsBridge.State.Ready) Note(Reports.stateText, MaterialTheme.colorScheme.error)
                ReportKind.shown(Reports.offered).chunked(3).forEach { row ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                        row.forEach { Tile(it, Modifier.weight(1f)) }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Note(text: Int, color: Color) =
    Text(stringResource(text), style = MaterialTheme.typography.bodyMedium, color = color, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))

@Composable
private fun Tile(kind: ReportKind, modifier: Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(20.dp)).clickable { Reports.report(kind) }.padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(64.dp).background(kind.color, CircleShape), contentAlignment = Alignment.Center) {
            Icon(kind.icon(), contentDescription = null, tint = Color.White, modifier = Modifier.size(34.dp))
        }
        Spacer(Modifier.height(8.dp))
        Text(stringResource(kind.label), style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center, maxLines = 2)
    }
}

@Composable
private fun ReportStrip(s: Reports.Strip) {
    Box(Modifier.fillMaxSize().navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 210.dp), contentAlignment = Alignment.BottomCenter) {
        Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.inverseSurface, shadowElevation = 6.dp, modifier = Modifier.widthIn(max = 480.dp)) {
            Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(32.dp).background(s.kind.color, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(s.kind.icon(), contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                }
                val name = stringResource(s.kind.label)
                Text(
                    when {
                        s.result != null -> stringResource(s.result.text, name)
                        s.secondsLeft > 0 -> stringResource(if (s.practice) R.string.rep_practicing_in else R.string.rep_sending_in, name, s.secondsLeft)
                        else -> stringResource(if (s.practice) R.string.rep_practicing else R.string.rep_sending, name)
                    },
                    style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f, fill = false).padding(vertical = 10.dp),
                )
                if (s.secondsLeft > 0) TextButton(Reports::dismiss) {
                    Text(stringResource(R.string.rep_undo), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.inversePrimary)
                } else if (s.result != null) IconButton(Reports::dismiss) { Icon(Sym.Close, contentDescription = stringResource(R.string.rep_close)) }
            }
        }
    }
}

/** The reports part of Settings > Google account. */
@Composable
internal fun ReportSettings() {
    if (!Reports.possible()) { Hint(stringResource(R.string.rep_unsupported)); return }
    var asked by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { if (asked) Reports.letGo() } }
    SettingsGroup(stringResource(R.string.rep_settings)) {
        ToggleRow(stringResource(R.string.rep_practice), Reports.practice, Reports::choosePractice, hint = stringResource(R.string.rep_practice_hint))
        GroupDivider()
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            FilledTonalButton({ asked = true; Reports.check() }) { Text(stringResource(R.string.rep_check)) }
            if (asked) Text(stringResource(Reports.stateText), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f).padding(start = 12.dp))
        }
    }
    Hint(stringResource(R.string.rep_how))
}
