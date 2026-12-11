#!/usr/bin/env python3
"""Generate Private Maps' extra saved-place icons (map pins + Android drawables) from simple original glyphs."""
import pathlib, re, sys

# Glyphs drawn in a 19x19 box, white fill.
GLYPHS = {
    "fishing": "M3,9.5 C5,5.5 11,5.5 13,9.5 C11,13.5 5,13.5 3,9.5 Z M13,9.5 L17,6.5 L17,12.5 Z M6.2,8.3 a1,1 0 1,0 0.01,0 Z",
    "hunting": "M9.5,2 a7.5,7.5 0 1,0 0.01,0 Z M9.5,4 a5.5,5.5 0 1,1 -0.01,0 Z M8.7,0.5 h1.6 v6 h-1.6 Z M8.7,12.5 h1.6 v6 h-1.6 Z M0.5,8.7 h6 v1.6 h-6 Z M12.5,8.7 h6 v1.6 h-6 Z",
    "golf": "M6,2 h1.6 v13 h-1.6 Z M7.6,2 L15,5 L7.6,8 Z M12.5,15.5 a2,2 0 1,0 0.01,0 Z",
    "gym": "M1,7 h3 v5 h-3 Z M4,5 h2.5 v9 h-2.5 Z M6.5,8.7 h6 v1.6 h-6 Z M12.5,5 h2.5 v9 h-2.5 Z M15,7 h3 v5 h-3 Z",
    "camera": "M2,6 h4 l1.5,-2 h4 l1.5,2 h4 v10 h-15 Z M9.5,7.5 a3.5,3.5 0 1,0 0.01,0 Z M9.5,9.3 a1.7,1.7 0 1,1 -0.01,0 Z",
    "treasure": "M2,9 h15 v7 h-15 Z M2,8 C2,3 17,3 17,8 Z M8.5,8 h2 v3 h-2 Z",
    "garage": "M1.5,8 L9.5,2.5 L17.5,8 v9 h-2.5 v-7 h-11 v7 h-2.5 Z M5.5,11.5 h8 v1.3 h-8 Z M5.5,14 h8 v1.3 h-8 Z",
    "safehouse": "M9.5,2 L18,9 h-2.5 v8 h-4.5 v-5 h-3 v5 h-4.5 v-8 h-2.5 Z",
}

def pin_svg(template, glyph):
    # Keep the pin outline paths, replace the last (glyph) path with ours.
    paths = re.findall(r"<path\b[^>]*/>", template)
    body = template.replace(paths[-1], f'<path transform="translate(5 4.6) scale(0.58)" fill="#fff" fill-rule="evenodd" d="{glyph}"/>')
    return body

def drawable(glyph):
    return ('<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
            '    android:width="24dp" android:height="24dp"\n'
            '    android:viewportWidth="19" android:viewportHeight="19">\n'
            f'  <path android:fillColor="#fff" android:fillType="evenOdd" android:pathData="{glyph}" />\n'
            '</vector>\n')

def main(root):
    root = pathlib.Path(root)
    for style in ("light", "dark"):
        sym = root / f"data/styles/default/{style}/symbols"
        template = (sym / "bookmark-fast_food-m.svg").read_text()
        for name, glyph in GLYPHS.items():
            (sym / f"bookmark-{name}-m.svg").write_text(pin_svg(template, glyph))
    res = root / "android/sdk/src/main/res/drawable"
    for name, glyph in GLYPHS.items():
        (res / f"ic_bookmark_{name}.xml").write_text(drawable(glyph))
    print(f"wrote {len(GLYPHS)} icons")

if __name__ == "__main__":
    assert all(re.fullmatch(r"[MmLlHhVvCcAaZz0-9.,\- ]+", g) for g in GLYPHS.values())
    main(sys.argv[1] if len(sys.argv) > 1 else ".")
