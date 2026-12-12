#!/usr/bin/env python3
"""Copy the pastel default-style colours into the driving (vehicle) style so navigation matches."""
import re, sys, pathlib

VAR = re.compile(r'^(\s*)(@[\w-]+)(\s*:\s*)([^;]+);', re.M)
# Driving-only names -> the default-style colour that plays the same role.
ALIAS = {"@background": "@background0", "@river": "@water", "@wetland": "@wetland_marsh", "@forest": "@park",
         "@natpark": "@park", "@sport": "@park", "@parking_l": "@parking", "@unclassified": "@residential",
         "@casing_road": "@primary1_border", **{f"@green{i}": "@park" for i in range(6)}}

def sync(default_text, vehicle_text):
    d = {k: v for _, k, _, v in VAR.findall(default_text)}
    def repl(m):
        src = m.group(2) if m.group(2) in d else ALIAS.get(m.group(2))
        return f"{m.group(1)}{m.group(2)}{m.group(3)}{d[src]};" if src in d else m.group(0)
    return VAR.sub(repl, vehicle_text)

if __name__ == "__main__":
    assert sync("@park: #1;\n@water: #2;", "@forest: #9;\n@water: #8;\n@x: #7;") == "@forest: #1;\n@water: #2;\n@x: #7;"
    root = pathlib.Path(sys.argv[1] if len(sys.argv) > 1 else ".")
    for mode in ("light", "dark"):
        v = root / f"data/styles/vehicle/{mode}/colors.mapcss"
        v.write_text(sync((root / f"data/styles/default/{mode}/colors.mapcss").read_text(), v.read_text()))
        print("synced", v)
