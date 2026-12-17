"""Convert the supplied Noto CFF outlines for Minecraft's TrueType font provider."""
from pathlib import Path
import sys

from fontTools.fontBuilder import FontBuilder
from fontTools.pens.cu2quPen import Cu2QuPen
from fontTools.pens.ttGlyphPen import TTGlyphPen
from fontTools.ttLib import TTFont


def convert(source, destination):
    with TTFont(source) as font:
        outlines = font.getGlyphSet()
        glyphs = {}
        for name in font.getGlyphOrder():
            pen = TTGlyphPen(outlines)
            outlines[name].draw(Cu2QuPen(pen, max_err=1, reverse_direction=True))
            glyphs[name] = pen.glyph()
        builder = FontBuilder(font["head"].unitsPerEm, isTTF=True)
        builder.setupGlyphOrder(font.getGlyphOrder())
        builder.setupCharacterMap(font.getBestCmap())
        builder.setupGlyf(glyphs)
        builder.setupHorizontalMetrics(font["hmtx"].metrics)
        header = font["hhea"]
        builder.setupHorizontalHeader(ascent=header.ascent, descent=header.descent, lineGap=header.lineGap)
        builder.font["name"] = font["name"]
        builder.font["OS/2"] = font["OS/2"]
        builder.setupPost()
        builder.font.recalcTimestamp = False
        builder.save(destination)


if __name__ == "__main__":
    directory = Path(sys.argv[1])
    native = directory / "native"
    native.mkdir(exist_ok=True)
    for region in ("jp", "kr", "tc"):
        convert(directory / "otf" / f"notosans{region}-medium.otf", native / f"noto_{region}.ttf")
