# Private Maps

A personal, work-in-progress restyle of [CoMaps](https://codeberg.org/comaps/comaps) (itself a fork of [Organic Maps](https://github.com/organicmaps/organicmaps)): offline OpenStreetMap navigation for Android and Android Auto, with a pastel map, a neon-pink route and offline business search.

Not affiliated with CoMaps or Organic Maps. All artwork is original. Package `app.privatemaps` installs beside CoMaps.

> **Status:** WIP, tested on one phone (Pixel 7 Pro, GrapheneOS) and two Android Auto head units. Expect rough edges.

## Added

**Look**
- Pastel map palette (mint land, white roads, blue water, navy labels), plus a generated night palette; theme follows sunrise/sunset by default.
- Point-of-interest icons redrawn as category-coloured tiles; same tiles on search results.
- Route, trail and destination dot in a selectable colour (pink by default; teal, purple, orange, blue, yellow).
- Dark app UI with pink accents, Roboto Condensed titles, new launcher icon, themed (monochrome) icon and splash.

**Map and search**
- Category bar on the map: tap to search a category, long-press to hide that kind of place.
- Offline US business and address search from [Overture Maps](https://overturemaps.org/) data, downloaded per state from [privatemaps-places](https://github.com/mizfitxtm/privatemaps-places) when you enter that state; results show call and website buttons.
- Saved places: one flat, reorderable favourites list, 8 extra marker icons and a "visited" checkbox.
- Toggles for street names, house numbers and places while navigating.

**Navigation**
- Single-card turn banner (portrait and landscape), speed card with a US-style limit plate that turns orange/red when speeding.
- Clean driving screen: only fuel, roads and town names; map buttons hidden; two-stage bottom sheet.
- 2D/3D switch, soft-edged route line, new position marker.
- Android Auto: our colours, turn-arrow tiles, speed plate, destination dot.

**Fixes**
- Crashes on style reload, missing TTS voice, transit labels and an Android Auto colour check.
- Units default correctly to miles in the US.

## Removed
- CoMaps branding, links, news, FAQ, donate and social links; bug reports no longer go to the CoMaps team.
- "Route from" on place cards, ruler mode, route saving, the navigation progress bar and the help button on the map (help stays in the menu).
- The splash "Map data from OpenStreetMap" line (the map's own OSM credit stays, as the ODbL requires).

## Network use
Normal use makes no connections. Map downloads and update checks still use the CoMaps servers; state business files come from GitHub; OSM editing talks to openstreetmap.org.

## Build
See `docs/INSTALL.md` for the upstream build guide. Short version (JDK 21, Android SDK + NDK):

```
cd android
./gradlew -Parm64 assembleFdroidDebug
```

After changing styles or icons, run `./configure.sh` from the repo root first. Sideloaded builds only show in real cars' Android Auto when installed with `tools/privatemaps/install.sh`.

## Licence
Apache 2.0, like CoMaps and Organic Maps (see `LICENSE`). Map data © OpenStreetMap contributors (ODbL). Business data: Overture Maps (CDLA-Permissive-2.0).
