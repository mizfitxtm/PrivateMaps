#!/usr/bin/env python3
"""Turn round POI icons into rounded-square tiles, coloured by category. Rerun after upstream syncs."""
import re, sys, pathlib

# First matching keyword wins; unmatched icons keep their own colour.
CATEGORIES = [
    ("#FF7A2E", "restaurant cafe fastfood fast_food food bar pub biergarten ice_cream bakery confectionery deli butcher beverages wine alcohol bbq"),
    ("#2ECC71", "bank atm money banknote bureau_de_change"),
    ("#2EE6E6", "shop- shop mall marketplace supermarket convenience clothes boutique gift"),
    ("#B44CFF", "hotel motel hostel guest_house apartment camp caravan_site chalet alpine_hut"),
    ("#4C8DFF", "bus tram train railway subway station airport aerodrome aircraft ferry taxi parking fuel charging car bicycle"),
    ("#FF3B5C", "hospital clinic doctor dentist pharmacy chemist veterinary first_aid police fire audiologist"),
    ("#FFD23F", "museum attraction viewpoint artwork monument memorial castle theatre cinema gallery zoo theme_park archaeological"),
    ("#FF2E88", "sport pitch stadium fitness gym golf swimming playground casino nightclub arcade football baseball basketball badminton archery tennis"),
]
CIRCLE = re.compile(r'<circle\b[^>]*/>')
ATTR = lambda tag, a: (re.search(r'\b%s="([^"]+)"' % a, tag) or [None, None])[1]

def colour_for(name, default):
    for colour, words in CATEGORIES:
        if any(w in name for w in words.split()):
            return colour
    return default

def restyle(path):
    s = path.read_text()
    circles = CIRCLE.findall(s)[:2]
    if len(circles) != 2:
        return False
    (halo, disc) = sorted(circles, key=lambda c: -float(ATTR(c, "r") or 0))
    cx, cy, R, r, fill = ATTR(halo, "cx"), ATTR(halo, "cy"), ATTR(halo, "r"), ATTR(disc, "r"), ATTR(disc, "fill")
    if None in (cx, cy, R, r, fill) or (cx, cy) != (ATTR(disc, "cx"), ATTR(disc, "cy")) or not fill.startswith("#"):
        return False
    cx, cy, R, r = map(float, (cx, cy, R, r))
    s = s.replace(halo, f'<rect x="{cx-R:g}" y="{cy-R:g}" width="{2*R:g}" height="{2*R:g}" rx="{R/2:g}" fill="#1B2238" opacity=".85"/>', 1)
    s = s.replace(disc, f'<rect x="{cx-r:g}" y="{cy-r:g}" width="{2*r:g}" height="{2*r:g}" rx="{r*0.45:g}" fill="{colour_for(path.stem, fill)}"/>', 1)
    path.write_text(s)
    return True

def restyle_search_result(path):
    """Search markers: blurred shadow circle + outlined main circle -> matching rounded tiles."""
    s = path.read_text()
    circles = CIRCLE.findall(s)
    main_c = next((c for c in circles if ATTR(c, "stroke")), None)
    if not main_c:
        return False
    for c in circles:
        cx, cy, r = (float(ATTR(c, a)) for a in ("cx", "cy", "r"))
        attrs = " ".join(f'{k}="{v}"' for k, v in re.findall(r'\b(filter|opacity|stroke|stroke-width)="([^"]+)"', c))
        fill = colour_for(path.stem, "#FF2E88") if c is main_c else ATTR(c, "fill")
        fill_attr = f' fill="{fill}"' if fill else ""
        s = s.replace(c, f'<rect x="{cx-r:g}" y="{cy-r:g}" width="{2*r:g}" height="{2*r:g}" rx="{r*0.4:g}"{fill_attr} {attrs}/>', 1)
    path.write_text(s)
    return True

# Marine marks keep their real-world colours; arrows/route marks are not POIs.
SKIP_GLYPH = ("buoy-", "beacon-", "arrow", "route-", "coloredmark", "search-result", "bookmark-")
DEFAULT_TILE = "#5B6B8C"
SVG_OPEN = re.compile(r'<svg\b[^>]*>')
COLOUR_ATTR = re.compile(r'\b(fill|stroke)="(#[0-9A-Fa-f]{3,8}|black|white)"')
COLOUR_STYLE = re.compile(r'\b(fill|stroke):\s*(#[0-9A-Fa-f]{3,8})')

def restyle_glyph(path):
    """Bare glyph icons: put the glyph, white and shrunk, on a category-coloured tile."""
    if path.name.startswith(SKIP_GLYPH):
        return False
    s = path.read_text()
    if re.search(r'<rect[^>]*\brx=', s) or "pm-tile" in s:
        return False
    m = SVG_OPEN.search(s)
    if not m:
        return False
    vb = re.search(r'viewBox="([-\d. ]+)"', m.group(0))
    wh = [re.search(r'\b%s="([\d.]+)' % a, m.group(0)) for a in ("width", "height")]
    if vb:
        x, y, w, h = map(float, vb.group(1).split())
    elif all(wh):
        x, y, (w, h) = 0, 0, (float(g.group(1)) for g in wh)
    else:
        return False
    body = s[m.end():s.rindex("</svg>")]
    body = COLOUR_ATTR.sub(lambda c: f'{c.group(1)}="#fff"', body)
    body = COLOUR_STYLE.sub(lambda c: f'{c.group(1)}:#fff', body)
    cx, cy, k = x + w / 2, y + h / 2, 0.66
    tile = (f'<rect id="pm-tile" x="{x:g}" y="{y:g}" width="{w:g}" height="{h:g}" rx="{w*0.22:g}" '
            f'fill="{colour_for(path.stem, DEFAULT_TILE)}" stroke="#1B2238" stroke-opacity=".85" stroke-width="{w*0.04:g}"/>')
    body = f'{tile}<g transform="translate({cx:g} {cy:g}) scale({k}) translate({-cx:g} {-cy:g})">{body}</g>'
    path.write_text(s[:m.end()] + body + "</svg>\n")
    return True

def main(root):
    files = list(pathlib.Path(root).glob("data/styles/default/*/symbols/*.svg"))
    n = sum(restyle_search_result(p) if p.name.startswith("search-result") else restyle(p)
            for p in files if not p.name.startswith("bookmark-"))
    # Second pass: whatever is still a bare glyph gets a tile.
    n += sum(restyle_glyph(p) for p in files if re.search(r"-[ms]\.svg$", p.name))
    print(f"restyled {n} icons")
    return n

if __name__ == "__main__":
    # Self-check: both attribute orders and the category lookup.
    assert colour_for("cafe-m", "#000") == "#FF7A2E" and colour_for("unknown-m", "#123") == "#123"
    t = pathlib.Path(sys.argv[0]).with_name("_selftest-cafe-m.svg")
    t.write_text('<svg><circle cx="9" cy="9" fill="#fff" opacity=".6" r="9"/><circle cx="9" cy="9" fill="#51ab8c" r="8.25"/></svg>')
    assert restyle(t) and "rect" in t.read_text() and "#FF7A2E" in t.read_text(); t.unlink()
    sys.exit(0 if main(sys.argv[1] if len(sys.argv) > 1 else ".") >= 0 else 1)
