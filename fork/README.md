# Fork notes

Vela with a signed-in Google account. Builds as its own app (`dev.wayfinder.vela`, "Vela+") beside the official one.

- Build: `fork/build.sh` (release APK), or `fork/build.sh <gradle tasks>`.
- Update from upstream: `git fetch upstream && git merge upstream/main`. Lines changed in upstream files are marked `fork`.

## Google account (`app.vela.google`, `app.vela.core.google`)

- Sign-in happens on Google's own page in a WebView profile of its own (`GoogleWeb`), apart from Vela's hidden pages. Search, routes and navigation stay signed out.
- `GoogleSync` drives Google's Maps page and reads its answers: labels, lists (500 places each), the latest 20 history entries. `GoogleLabels` writes label edits through Google's own label box and reads them back.
- `GoogleAccount` is the copy on the device plus the queue of label edits. Its labels and lists are merged into Vela's lists under `google:` ids by `PlaceListStore.guard`, so an edit to a copied list does not hold.
- Home and Work from Google fill empty shortcuts once; changes to them are not sent back.

## Road reports (`app.vela.reports`)

- `MapsBridge` wakes Google Maps by binding a service it exports, then asks the Maps Adblock module inside it to send the report through Maps' own sender and account. Needs Android 14, Maps 26.50 or newer and the module's "Reports from Vela+" switch.
- The module answers only an app signed with this fork's key (`ReportBridge.VELA_CERT`); change the key and it must change too.
- Practice mode (on until switched off) does everything but the send. The module also sends nothing unless a request says `real`.
- A request is never repeated, since a repeat could make a second report. The place is the phone's own, never a simulated one.
- The sheet slides up from the bottom edge and back down, and the strip after it does the same over a shorter way. A tap on a sheet that is leaving does nothing.

## Search at the bottom (`app.vela.ui.BottomSearch`)

- On by default, Settings > Map > "Search bar at the bottom". The bar, chips and search page are Vela's own; the column holding them is anchored to the bottom and laid out in reverse, so the field is never remounted.
- The bar rests on an open place or results sheet and hides once that sheet covers most of the screen. Directions keep their card at the top, and anything else that owns the bottom edge sends the bar back up (`BottomSearch.at`).
- The bar lifts itself over the keyboard, so the window is held in `adjustResize` while any copy of the search chrome is on screen. Otherwise Android pans the window too, and the bar rises twice. The manifest must declare a mode (`adjustPan`): without one Android picks pan again whenever the app comes back.
- The map's bottom buttons and credits rise by `BottomSearch.lift`; the compass moves up into the free corner (`TopButtons`).
- The map's buttons are one column in the bottom corner (`MapStack`): locate, parking, report, layers. Each has a switch in Settings > Map > Map buttons, and the rest close up over one that is off.

## App themes (`app.vela.ui.theme.AppSkin`)

- Settings > Appearance > Theme: Vela (as before), Google Maps style, Apple Maps style. A theme is one `Skin`: Material colors, sheets, map buttons, the drive's bar and turn card, corner shapes and the map's colors. It changes at once, and light, dark and black stay a separate choice.
- `SheetPalette`, `mapButtonColor` and its siblings, `NavBarColor`, the banner colors, `Floating.shape` and `MapButtonShape` read the skin. A new theme is a new `Skin` in `AppSkin.all`; new chrome takes its colors from one of those.
- A theme with a `mapPalette` decides `MapColors.current()`, so the map colors choice and wallpaper colors show only under Vela. The Apple style's map is `SkinMap`; its colors were picked by eye.

## Chips and search bar over the map (`app.vela.ui.map.MapChip`)

- Home and Work lead the category chips once they are set, and open the saved place. Each hides while the phone is within 200 m of it (`ShortcutChips`). With the chips reduced to one button they head its menu; with the chips hidden they do not show.
- The chips and the search bar take the round map buttons' fill, ring, shadow and ink (`mapButtonColor`, `mapButtonRing`, `mapButtonInk`).

## Power in a drive (`NavRefreshRate`, `app.vela.ui.nav.NavSaver`)

- Settings > Navigation > "Navigation refresh rate": the window asks for the chosen rate, also one an adaptive screen lists only among its refresh rates and not its modes (30 or 24 Hz), and MapLibre's frame cap (`HeatCap`) goes to it. Rates the screen does not have are grayed out. Android has the last word on the screen's own rate.
- "Power saving screen" is laid out as Google Maps' own: a black map with gray roads and a white route (`NavSaverMap`), the turn and trip in white on it (`NavSaverScreen`). Its style is loaded anew on opening and closing, layers it does not want are hidden by minimum zoom, and the map lies over the drive's buttons meanwhile. It has its own "Power saving screen refresh rate", apart from navigation's, and draws at it; with Automatic it asks for 30 Hz and draws at 20.
- It opens from the moon button, when the screen goes off in a drive, or after a chosen time without a touch. "Show the map near turns" uses the same distance as Vela's turn wake.
- The drive's notification is not updated while Vela's window has the focus, and is brought up to date when it loses it (`NavCardHold`). An update makes a status bar chip or an island redraw, which lifts the whole screen to 60 Hz for most of a second.

## The turn in status bar chips and islands (`NavTurnIcons`)

- The drive's notification has the next turn's arrow as its small icon, which is the one a status bar chip, Samsung's Now Bar or an island shows. While rerouting it is Vela's navigation arrow.
- The arrows are the turn card's own icons, thickened and filling the space, in the small and the large icon. A roundabout shows its real exit. A sharp turn points back down (`SharpTurn`), on the turn card too. Android Auto shows the same icons (`ManeuverMapper`).

## Faster reroutes (`FastReroute`, :core)

- A reroute in a drive no longer sits out a service that is late. Street names come from the map tiles once the map matcher has taken 350 ms (it was waited for up to 1.2 s), the check of the open router's names runs beside that wait, and Google's route is used once the open router has taken 1.5 s (up to 6 s or more before). The re-checks later in the drive fill in what was missing. A trip with stops still waits for the open router.
- The arrow goes to the car's position once two fixes in a row are 8 m or more ahead of it (`AlongCatchUp`, :core). With a weak GPS signal it trailed by up to 17 m for several seconds.

## Mini map (`app.vela.ui.map.PipView`)

- A drive's picture-in-picture window follows Google Maps': flat, zoomed out, a small arrow, no street bubbles, and one bar along the bottom with the turn, its road and the arrival time. The bar takes the turn card's colors from the theme. "Turn card in the mini map" (off here) brings back Vela's two cards.
- A parked car's camera is aimed again when the window changes size, or the arrow stays outside it.
- The window closes when the drive ends (`MainActivity`).

## Small options (`app.vela.ui.ForkOptions`)

- Search: results start nearest first, and the arrows on suggestions are off. Permanently closed places go last under every sort. An opened list keeps its own order.
- Navigation: "Button on the navigation bar" (`NavBarPick`) puts any of the drive's buttons, or none, in the bar's right slot; it then does not float over the map. It replaces Vela's pause switch, and pause and sound are separate round buttons. A paused drive always shows its resume button.
- Navigation: a switch for each round button and the compass (in a drive only; the home map keeps its own), and a "Driving" entry in the app icon's menu (`DrivingShortcut`).
- Navigation: the floating buttons, the compass and the Re-center pill take the bottom bar's colors (`navFabLook`), without Material's surface tint. The speed box and its limit sign are sized after Google Maps' box.
- Navigation: "Show speed and speed limit" is two switches, the home map (moving without a route, driving mode) and navigation (`SpeedDisplay.shown`). The car screen follows both.
- Appearance: "Floating theme" (`Floating`: every bottom sheet and the drive's bar take their margins and shape from it) and "Highest refresh rate" (off, `NavRefreshRate.FASTEST`).
- Satellite: "Google satellite imagery" (off; Settings > Map, and in the layers panel while satellite is on) takes Google's photos at every zoom instead of Esri's (`SatelliteSource`). "Use Vela without Google" keeps it on Esri. The address is `satelliteTileUrl` from the remote settings.
- "Map credits" (on, Settings > Map) hides the OpenStreetMap and imagery credits, also in a drive and driving mode, and the scale bar moves down into their place. Settings > About still names the sources. Keep the credits on in anything shared: the ODbL asks for them.
- Layers panel: a Labels tile, the same switch as the Google labels list's "Show on map".
- Apple Maps links: `AppleMapsLink` in :core. Android hands them over only after they are added under the app's "Open by default" page.

## Other changes

- Every drawer has an X in its corner (`SheetCloseButton` where Vela had none).
- The route picker glides between its summary and its one-line bar, and follows the finger (`MinimizeFold`). It opens as the bar.
- The self-updater offers nothing: upstream's releases are a different app.
- Recent searches and places keep 30 entries instead of 8.
- The "Then" tab under the turn card takes the card's whole width when it would end inside the card's rounded corner (`thenTabWidth`).
