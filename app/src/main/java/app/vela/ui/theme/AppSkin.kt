package app.vela.ui.theme

import android.content.Context
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.vela.R
import app.vela.core.data.tiles.MapStyle
import app.vela.ui.MapButtonShape
import app.vela.ui.MapLook
import app.vela.ui.settings.GroupDivider
import app.vela.ui.settings.Hint
import app.vela.ui.settings.SelectableRow
import app.vela.ui.settings.SettingsGroup

/** Fork: a color by day and by night. */
class DayNight(val day: Color, val night: Color) {
    fun of(dark: Boolean): Color = if (dark) night else day
}

/**
 * Fork: one app-wide theme. Everything Vela draws takes its colors and shapes from [AppSkin.now],
 * so a theme is one of these and nothing else. Light, dark and true black stay the user's own
 * choice ([AppTheme]) under every theme.
 */
class Skin(
    /** Stored in the settings; never renamed. */
    val key: String,
    val label: Int,
    /** Menus, settings, dialogs and accents. */
    val light: ColorScheme,
    val dark: ColorScheme,
    /** Place, route, results and step sheets ([app.vela.ui.SheetPalette]). */
    val sheet: DayNight,
    val ink: DayNight,
    val dim: DayNight,
    val row: DayNight,
    /** The round map buttons, the chips and the search bar. */
    val button: DayNight,
    val buttonInk: DayNight,
    val buttonRing: DayNight,
    /** The locate button's glyph and a saved parking spot's: "you" on the map. */
    val you: DayNight,
    val buttonShape: String,
    /** Corners of a floating sheet. */
    val sheetCorner: Dp,
    /** The drive's bottom bar by night; by day it is [sheet]. */
    val driveBarNight: Color,
    /** The turn card and the "Then" tab under it. White ink sits on both. */
    val banner: DayNight,
    val then: DayNight,
    /** The map colors the theme brings, or null to leave them to Settings > Map colors. */
    val mapPalette: String? = null,
    /** Whether "Use wallpaper colors" may replace the accents. */
    val wallpaper: Boolean = false,
) {
    /** [dark] on true black. */
    val black: ColorScheme by lazy { dark.onTrueBlack() }
}

/** Fork: the theme in use (Settings > Appearance, pref `app_skin`). A change shows at once. */
object AppSkin {
    val VELA = Skin(
        key = "vela", label = R.string.skin_vela,
        light = LightColors, dark = DarkColors,
        sheet = DayNight(Color(0xFFFFFFFF), Color(0xFF131314)),
        ink = DayNight(Color(0xFF202124), Color(0xFFE8EAED)),
        dim = DayNight(Color(0xFF5F6368), Color(0xFF9AA0A6)),
        row = DayNight(Color(0xFFF1F3F4), Color(0xFF282A2C)),
        button = DayNight(Color.White, Color(0xFF3C4043)),
        buttonInk = DayNight(Color(0xFF3C4043), Color.White),
        buttonRing = DayNight(Color(0xFFDADCE0), Color.White.copy(alpha = 0.14f)),
        you = DayNight(Color(0xFF1A73E8), Color(0xFF8AB4F8)),
        buttonShape = MapButtonShape.ROUND, sheetCorner = 28.dp,
        driveBarNight = Color(0xFF101214),
        banner = DayNight(Color(0xFF00654F), Color(0xFF015F61)),
        then = DayNight(Color(0xFF005643), Color(0xFF005153)),
        wallpaper = true,
    )

    val GOOGLE = Skin(
        key = "google", label = R.string.skin_google,
        light = LightColors.copy(
            primary = Color(0xFF0B57D0), primaryContainer = Color(0xFFD3E3FD), onPrimaryContainer = Color(0xFF041E49),
            secondary = Color(0xFF00639B), secondaryContainer = Color(0xFFC2E7FF), onSecondaryContainer = Color(0xFF001D35),
        ),
        dark = DarkColors.copy(
            primary = Color(0xFFA8C7FA), onPrimary = Color(0xFF062E6F),
            primaryContainer = Color(0xFF0842A0), onPrimaryContainer = Color(0xFFD3E3FD),
            secondary = Color(0xFF7FCFFF), onSecondary = Color(0xFF003355),
            secondaryContainer = Color(0xFF004A77), onSecondaryContainer = Color(0xFFC2E7FF),
        ),
        sheet = VELA.sheet, ink = VELA.ink, dim = VELA.dim, row = VELA.row,
        button = DayNight(Color.White, Color(0xFF373737)),
        buttonInk = DayNight(Color(0xFF444746), Color(0xFFE3E3E3)),
        buttonRing = DayNight(Color.Transparent, Color.Transparent),
        you = DayNight(Color(0xFF0B57D0), Color(0xFFA8C7FA)),
        buttonShape = MapButtonShape.SQUARE, sheetCorner = 28.dp,
        driveBarNight = VELA.driveBarNight, banner = VELA.banner, then = VELA.then,
        mapPalette = app.vela.ui.MapColors.MODERN,
    )

    val APPLE = Skin(
        key = "apple", label = R.string.skin_apple,
        light = lightColorScheme(
            background = Color(0xFFF2F2F7), surface = Color(0xFFF2F2F7),
            surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White, surfaceContainer = Color.White,
            surfaceContainerHigh = Color(0xFFF7F7FA), surfaceContainerHighest = Color(0xFFE5E5EA),
            onBackground = Color.Black, onSurface = Color.Black,
            surfaceVariant = Color(0xFFE5E5EA), onSurfaceVariant = Color(0xFF515156),
            outline = Color(0xFF8E8E93), outlineVariant = Color(0xFFD1D1D6),
            primary = Color(0xFF0071E3), onPrimary = Color.White,
            primaryContainer = Color(0xFFD6E9FF), onPrimaryContainer = Color(0xFF002F66),
            secondary = Color(0xFF0071E3), onSecondary = Color.White,
            secondaryContainer = Color(0xFFDCEBFB), onSecondaryContainer = Color(0xFF0A2E52),
            tertiary = Color(0xFFFF9500), tertiaryContainer = Color(0xFFFFE5BF), onTertiaryContainer = Color(0xFF3D2300),
            error = Color(0xFFD70015), onError = Color.White,
        ),
        dark = darkColorScheme(
            background = Color(0xFF1C1C1E), surface = Color(0xFF1C1C1E),
            surfaceContainerLowest = Color(0xFF1C1C1E), surfaceContainerLow = Color(0xFF242426), surfaceContainer = Color(0xFF2C2C2E),
            surfaceContainerHigh = Color(0xFF333336), surfaceContainerHighest = Color(0xFF3A3A3C),
            onBackground = Color.White, onSurface = Color.White,
            surfaceVariant = Color(0xFF3A3A3C), onSurfaceVariant = Color(0xFFD1D1D6),
            outline = Color(0xFF8E8E93), outlineVariant = Color(0xFF48484A),
            primary = Color(0xFF409CFF), onPrimary = Color(0xFF00182F),
            primaryContainer = Color(0xFF0A4A8F), onPrimaryContainer = Color(0xFFD9EBFF),
            secondary = Color(0xFF409CFF), onSecondary = Color(0xFF00182F),
            secondaryContainer = Color(0xFF1F3A57), onSecondaryContainer = Color(0xFFD3E6FB),
            tertiary = Color(0xFFFF9F0A), tertiaryContainer = Color(0xFF5C3A08), onTertiaryContainer = Color(0xFFFFE0B3),
            error = Color(0xFFFF6961), onError = Color(0xFF3B0502),
        ),
        sheet = DayNight(Color(0xFFF9F9FB), Color(0xFF1C1C1E)),
        ink = DayNight(Color.Black, Color.White),
        dim = DayNight(Color(0xFF636368), Color(0xFFA1A1A8)),
        row = DayNight(Color(0xFFEBEBF0), Color(0xFF2C2C2E)),
        button = DayNight(Color(0xFFFBFBFD), Color(0xFF2C2C2E)),
        buttonInk = DayNight(Color(0xFF3A3A3C), Color(0xFFEBEBF0)),
        buttonRing = DayNight(Color.Black.copy(alpha = 0.08f), Color.White.copy(alpha = 0.10f)),
        you = DayNight(Color(0xFF0071E3), Color(0xFF409CFF)),
        buttonShape = MapButtonShape.SQUARE, sheetCorner = 34.dp,
        driveBarNight = Color(0xFF1C1C1E),
        banner = DayNight(Color(0xFF3A3A3C), Color(0xFF2C2C2E)),
        then = DayNight(Color(0xFF2C2C2E), Color(0xFF1C1C1E)),
        mapPalette = app.vela.ui.MapColors.APPLE,
    )

    val all = listOf(VELA, GOOGLE, APPLE)

    private val chosen = mutableStateOf(VELA)
    val now: Skin get() = chosen.value

    fun from(key: String?): Skin = all.firstOrNull { it.key == key } ?: VELA

    fun init(context: Context) { chosen.value = from(prefs(context).getString(KEY, null)) }

    fun set(context: Context, skin: Skin) {
        chosen.value = skin
        prefs(context).edit().putString(KEY, skin.key).apply()
        // The theme's map colors are painted on the Vela look only.
        if (skin.mapPalette != null && !MapLook.style.value.painted) MapLook.set(context, MapStyle.LIBERTY)
    }

    private fun prefs(c: Context) = c.getSharedPreferences("vela_settings", Context.MODE_PRIVATE)
    private const val KEY = "app_skin"
}

/** The theme rows at the top of Settings > Appearance. [topRow] is the page's first focus stop. */
@Composable
internal fun SkinPicker(topRow: Modifier) {
    val context = LocalContext.current
    SettingsGroup(title = stringResource(R.string.skin_title)) {
        AppSkin.all.forEachIndexed { i, skin ->
            if (i > 0) GroupDivider()
            SelectableRow(
                label = stringResource(skin.label), selected = AppSkin.now === skin,
                onClick = { AppSkin.set(context, skin) }, modifier = if (i == 0) topRow else Modifier,
            )
        }
    }
    Hint(stringResource(R.string.skin_hint))
}
