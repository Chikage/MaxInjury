#!/usr/bin/env python3
"""Rebuild Crashcut SC from the bundled OFL font; see tools/TYPEFACE.md."""
from pathlib import Path

import pathops
from fontTools.fontBuilder import FontBuilder
from fontTools.pens.cu2quPen import Cu2QuPen
from fontTools.pens.ttGlyphPen import TTGlyphPen
from fontTools.ttLib import TTFont

ROOT = Path(__file__).resolve().parents[1]
FONTS = ROOT / "assets/fonts"
SRC = ROOT / "core/src/main/java/icu/ringona/maxinjury"


def polygon(points):
    path = pathops.Path()
    path.moveTo(*points[0])
    for p in points[1:]:
        path.lineTo(*p)
    path.close()
    return path


def numeral(n):
    # Three rails and four pillars, with open diagonal joints like a mechanical scoreboard.
    def rail(y):
        return polygon([(78, y), (119, y+50), (433, y+50), (474, y), (433, y-50), (119, y-50)])

    def pillar(x, y):
        return polygon([(x, y+145), (x+49, y+96), (x+49, y-96), (x, y-145),
                        (x-49, y-96), (x-49, y+96)])

    parts = [rail(696), pillar(486, 532), pillar(486, 202), rail(38),
             pillar(67, 202), pillar(67, 532), rail(367)]
    lit = ["012345", "12", "01643", "01623", "5612", "05623", "056432", "012", "0123456", "501623"]
    path = pathops.Path()
    if n == 1:
        # A diagonal flag and centered stem keep a lone level number from looking like punctuation.
        path.addPath(polygon([(118, 571), (279, 743), (347, 743), (347, 415), (296, 366),
                              (244, 415), (244, 576), (179, 511)]))
        path.addPath(pillar(296, 202))
    else:
        for i in lit[n]:
            path.addPath(parts[int(i)])
    return path.transform(skewX=0.10, translateX=7), 610


def cut_letter(path, advance, is_han):
    if not len(path):  # space
        return path, advance
    # Thicken the contours while retaining the counters of dense ideographs.
    rim = pathops.Path(path)
    rim.stroke(44 if is_han else 32, pathops.LineCap.BUTT_CAP, pathops.LineJoin.BEVEL_JOIN, 2)
    ink = pathops.op(path, rim, pathops.PathOp.UNION)
    if is_han:
        l, b, r, t = ink.bounds
        w, h = r-l, t-b
        cut = min(102, w/5, h/5)
        shield = polygon([(l, b), (r-cut, b), (r, b+cut), (r, t), (l+cut, t), (l, t-cut)])
        ink = pathops.op(ink, shield, pathops.PathOp.INTERSECTION)
        # One short tapered impact nick; never slice across the whole character.
        y = b + h * .36
        nick = polygon([(l-2, y-28), (l+w*.23, y+30), (l-2, y+11)])
        ink = pathops.op(ink, nick, pathops.PathOp.DIFFERENCE)
    # Lean forward about six degrees; leave enough sidebearing for adjacent slanted glyphs.
    return ink.transform(scaleX=.93, skewX=.105, translateX=-7), advance


def build():
    source = TTFont(FONTS / "NotoSansSC-Regular.otf")
    cmap, outlines = source.getBestCmap(), source.getGlyphSet()
    chars = set(range(32, 127)) | set(map(ord, "撞刻黑　"))
    sources = [SRC / "GameText.java", SRC / "GameUi.java", *(ROOT / "assets/i18n").glob("*.properties")]
    for file in sources:
        chars.update(ord(c) for c in file.read_text(encoding="utf-8") if ord(c) > 127)
    mapping = {code: f"uni{code:04X}" for code in sorted(chars)}
    glyphs, metrics = {}, {}
    for code, name in [(None, ".notdef"), *mapping.items()]:
        if code is not None and 48 <= code <= 57:
            path, width = numeral(code - 48)
        else:
            original = outlines[cmap[code] if code is not None else ".notdef"]
            path = pathops.Path()
            original.draw(path.getPen())
            path, width = cut_letter(path, original.width, code is not None and 0x3400 <= code <= 0x9fff)
        pen = TTGlyphPen(None)
        path.draw(Cu2QuPen(pen, max_err=1, reverse_direction=True))
        glyph = pen.glyph()
        glyph.recalcBounds(None)
        glyphs[name], metrics[name] = glyph, (width, glyph.xMin)

    fb = FontBuilder(1000, isTTF=True)
    fb.setupGlyphOrder(list(glyphs))
    fb.setupCharacterMap(mapping)
    fb.setupGlyf(glyphs)
    fb.setupHorizontalMetrics(metrics)
    fb.setupHorizontalHeader(ascent=1000, descent=-200)
    fb.setupNameTable({
        "familyName": {"en": "Crashcut SC", "zh": "撞刻黑"}, "styleName": "Display",
        "fullName": "Crashcut SC Display", "psName": "CrashcutSC-Display",
        "uniqueFontIdentifier": "1.000;CrashcutSC-Display", "version": "Version 1.000",
        "copyright": source['name'].getDebugName(0),
        "description": "Display subset adapted from Noto Sans SC, with cut strokes and original segmented numerals.",
        "licenseDescription": source['name'].getDebugName(13), "licenseInfoURL": source['name'].getDebugName(14),
    }, mac=False)
    fb.setupOS2(sTypoAscender=1000, sTypoDescender=-200, usWinAscent=1160, usWinDescent=288,
                usWeightClass=700, sCapHeight=740, sxHeight=555)
    fb.setupPost(italicAngle=-6)
    fb.font.recalcTimestamp = False
    fb.font['head'].created = fb.font['head'].modified = source['head'].created
    fb.save(FONTS / "CrashcutSC-Display.ttf")
    print(f"Wrote {len(mapping)} characters")


if __name__ == '__main__':
    build()
