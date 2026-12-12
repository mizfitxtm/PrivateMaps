#!/usr/bin/env python3
"""Private Maps: build the night map palette (default/dark) from the day palette (default/light).

Surfaces get darker and bluer while keeping their order (roads stay lighter than land);
labels and halos flip so text stays readable. Run from the repo root, then sync_vehicle_colors.py.
"""
import colorsys
import pathlib
import re
import sys

NAVY_HUE = 228 / 360
# Text colours flip lightness; everything else is a surface.
TEXT = re.compile(r"(label|halo|housenumber|shield_text)")
VALUE = re.compile(r"^(@[A-Za-z0-9_]+:\s*)#([0-9A-Fa-f]{6})(;.*)$", re.M)


def night(name, hexval):
    r, g, b = (int(hexval[i:i + 2], 16) / 255 for i in (0, 2, 4))
    h, l, s = colorsys.rgb_to_hls(r, g, b)
    if TEXT.search(name):
        l = 0.12 + 0.80 * (1 - l)  # dark text -> light, white halo -> near black
        s *= 0.8
    elif l < 0.5 and not name.rstrip(": ").endswith(("_border", "shield_outline")):
        l = 0.2 + 0.6 * (1 - l)  # dark lines (paths, borders, rails) would vanish on the dark land
        s *= 0.6
    else:
        chroma = s * (1 - abs(2 * l - 1))  # real colourfulness; near-white has almost none
        l = 0.06 + 0.38 * l ** 4  # keeps order, compresses towards dark
        s = min(1.0, 0.5 * chroma / max(1e-6, 1 - abs(2 * l - 1)))
        # Tint towards navy by mixing colours, not by turning the hue (which went through magenta).
        r, g, b = colorsys.hls_to_rgb(h, l, s)
        nr, ng, nb = colorsys.hls_to_rgb(NAVY_HUE, l, 0.35)
        return "#%02X%02X%02X" % tuple(round((0.65 * c + 0.35 * n) * 255) for c, n in ((r, nr), (g, ng), (b, nb)))
    r, g, b = colorsys.hls_to_rgb(h, l, s)
    return "#%02X%02X%02X" % tuple(round(c * 255) for c in (r, g, b))


def convert(text):
    return VALUE.sub(lambda m: m.group(1) + night(m.group(1), m.group(2)) + m.group(3), text)


def lum(hexval):
    return colorsys.rgb_to_hls(*(int(hexval[i:i + 2], 16) / 255 for i in (1, 3, 5)))[1]


def self_test():
    out = convert("@background0: #9FD3BC;\n@residential: #FFFFFF;\n@label_dark: #222222;\n@label_halo_light: #FFFFFF;\n")
    vals = dict(re.findall(r"(@\w+): (#\w{6})", out))
    assert lum(vals["@background0"]) < 0.3, vals
    assert lum(vals["@residential"]) > lum(vals["@background0"]), vals  # roads stay above land
    warm_white = dict(re.findall(r"(@\w+): #(\w{6})", convert("@footway: #FFFCFA;\n")))["@footway"]
    r, g, b = (int(warm_white[i:i + 2], 16) for i in (0, 2, 4))
    assert b >= r and max(r, g, b) - min(r, g, b) < 40, warm_white  # greyish navy, never magenta
    path = dict(re.findall(r"(@\w+): (#\w{6})", convert("@path: #8E4E1D;\n")))["@path"]
    assert lum(path) > 0.45, path
    assert lum(vals["@label_dark"]) > 0.7 and lum(vals["@label_halo_light"]) < 0.2, vals


if __name__ == "__main__":
    self_test()
    root = pathlib.Path(sys.argv[1] if len(sys.argv) > 1 else ".") / "data/styles/default"
    (root / "dark/colors.mapcss").write_text(convert((root / "light/colors.mapcss").read_text()))
    print("wrote", root / "dark/colors.mapcss")
