"""Cut the static font files PamCal ships, from the Google Fonts variable fonts.

Android 8.1 (API 27) is the only target. Variable-font axes there are not
proven on the frame, so every face the app draws is a fixed file with every
axis pinned. The list below follows the design mock's CSS: it gives opsz = font size in px (font-optical-sizing: auto),
SOFT only where the CSS sets it, WONK at the font's default of 1 except where
the CSS sets 0.

Sources: google/fonts at commit 99c71a05dd6b9e1224bd42d3ecef52ad91f72f65,
ofl/fraunces and ofl/figtree, kept as they came in app/src/main/assets/phone/fonts/.
Cut with fontTools 4.69.1.

Needs fontTools (pip install fonttools). Run from the repo root:

    python tools/fonts/cut_instances.py app/src/main/assets/phone/fonts .

It writes app/src/main/res/font/*.ttf. Add a row to FACES and run it again to
get a new face.
"""
import os
import sys

from fontTools.ttLib import TTFont
from fontTools.varLib import instancer

FRAUNCES = "Fraunces[SOFT,WONK,opsz,wght].ttf"
FRAUNCES_ITALIC = "Fraunces-Italic[SOFT,WONK,opsz,wght].ttf"
FIGTREE = "Figtree[wght].ttf"

# (resource name, source, axes)
FACES = [
    # Fraunces upright. Name: weight, opsz, and "w0" where WONK is 0.
    ("fraunces_700_o96_w0", FRAUNCES, dict(wght=700, opsz=96, SOFT=100, WONK=0)),  # month name (tall 92 px)
    ("fraunces_400_o56", FRAUNCES, dict(wght=400, opsz=56, SOFT=100, WONK=1)),     # year
    ("fraunces_600_o56", FRAUNCES, dict(wght=600, opsz=56, SOFT=100, WONK=1)),     # panel weekday
    ("fraunces_700_o54", FRAUNCES, dict(wght=700, opsz=54, SOFT=100, WONK=1)),     # sheet title
    ("fraunces_600_o48", FRAUNCES, dict(wght=600, opsz=48, SOFT=100, WONK=1)),     # coming up date
    ("fraunces_600_o36", FRAUNCES, dict(wght=600, opsz=36, SOFT=100, WONK=1)),     # date in a box, option label
    ("fraunces_500_o36", FRAUNCES, dict(wght=500, opsz=36, SOFT=100, WONK=1)),     # past date
    ("fraunces_400_o36", FRAUNCES, dict(wght=400, opsz=36, SOFT=100, WONK=1)),     # other-month date
    ("fraunces_700_o30", FRAUNCES, dict(wght=700, opsz=30, SOFT=100, WONK=1)),     # today's date in its sun
    ("fraunces_700_o144", FRAUNCES, dict(wght=700, opsz=144, SOFT=100, WONK=1)),   # panel big date (168 px, opsz tops out at 144)
    ("fraunces_700_o76", FRAUNCES, dict(wght=700, opsz=76, SOFT=100, WONK=1)),     # phone screen title
    ("fraunces_700_o42", FRAUNCES, dict(wght=700, opsz=42, SOFT=100, WONK=1)),     # phone screen step title
    ("fraunces_700_o44_s0", FRAUNCES, dict(wght=700, opsz=44, SOFT=0, WONK=1)),    # phone screen step number (the mock sets no SOFT on it)
    # Fraunces italic. The mock sets no SOFT on italics, so SOFT is 0.
    ("fraunces_italic_500_o22", FRAUNCES_ITALIC, dict(wght=500, opsz=22, SOFT=0, WONK=1)),  # holiday in a box (tall 20 px)
    ("fraunces_italic_500_o34", FRAUNCES_ITALIC, dict(wght=500, opsz=34, SOFT=0, WONK=1)),  # holiday on the panel
    ("fraunces_italic_400_o36", FRAUNCES_ITALIC, dict(wght=400, opsz=36, SOFT=0, WONK=1)),  # empty line
    # Figtree. Only the weight axis.
    ("figtree_500", FIGTREE, dict(wght=500)),
    ("figtree_600", FIGTREE, dict(wght=600)),
    ("figtree_700", FIGTREE, dict(wght=700)),
    ("figtree_800", FIGTREE, dict(wght=800)),  # the gold dot between Coming up plans
]


def bake_rvrn(font):
    """Pinning the axes leaves glyph swaps in an 'rvrn' feature. Write them into
    the cmap and drop the feature, so the right glyphs show even if the shaper
    on the frame skips rvrn."""
    if "GSUB" not in font:
        return 0
    gsub = font["GSUB"].table
    recs = [r for r in gsub.FeatureList.FeatureRecord if r.FeatureTag == "rvrn"]
    if not recs:
        return 0
    swap = {}
    for rec in recs:
        for li in rec.Feature.LookupListIndex:
            lookup = gsub.LookupList.Lookup[li]
            for st in lookup.SubTable:
                if lookup.LookupType == 7:
                    st = st.ExtSubTable
                assert st.LookupType == 1, "rvrn lookup is not a single substitution"
                swap.update(st.mapping)
    count = 0
    for table in font["cmap"].tables:
        for code, glyph in list(table.cmap.items()):
            if glyph in swap:
                table.cmap[code] = swap[glyph]
                count += 1
    for rec in recs:
        rec.Feature.LookupListIndex = []
        rec.Feature.LookupCount = 0
    return count


def main(src_dir, repo):
    out_dir = os.path.join(repo, "app", "src", "main", "res", "font")
    os.makedirs(out_dir, exist_ok=True)
    for name, src, axes in FACES:
        font = TTFont(os.path.join(src_dir, src))
        static = instancer.instantiateVariableFont(font, axes)
        assert "fvar" not in static, name
        baked = bake_rvrn(static)
        style = " ".join("%s %g" % kv for kv in sorted(axes.items()))
        family = "PamCal " + name
        names = static["name"]
        for rec in list(names.names):
            if rec.nameID in (1, 3, 4, 6, 16, 17, 21, 22, 25):
                names.removeNames(nameID=rec.nameID)
        names.setName(family, 1, 3, 1, 0x409)
        names.setName("Regular", 2, 3, 1, 0x409)
        names.setName(family + "; " + style, 3, 3, 1, 0x409)
        names.setName(family, 4, 3, 1, 0x409)
        names.setName(family.replace(" ", "-"), 6, 3, 1, 0x409)
        path = os.path.join(out_dir, name + ".ttf")
        static.save(path)
        print("%-26s %6d bytes  %s  (%d cmap swaps)" % (name, os.path.getsize(path), style, baked))


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
