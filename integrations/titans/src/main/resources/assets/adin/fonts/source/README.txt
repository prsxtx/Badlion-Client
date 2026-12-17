User-supplied bitmap font files from C:/Users/TX/Pictures/font.
Primary atlas: badlion-font-0.png; character slot = Unicode codepoint minus 32, 128x128 pixels.
Titans UI metrics use the supplied advance widths and alpha bounds, normalized to a baseline of 108 pixels.
The imported Latin atlas is retained as a source asset, but no longer replaces normal text.
Titans UI, Minecraft chat, TAB and menus use the native Minecraft default font and Unicode fallbacks.
Additional supplied atlases and legacy metrics are preserved here without being treated as Unicode providers.
The supplied font has no U+26A1 lightning. lightning.svg is a separate, continuous outline for that glyph.
Regenerate its eight antialiased native GUI sizes and the Titans UI distance field with:
python src/assettools/build_symbols.py
Only the default/Titans native font family substitutes this symbol; explicit resource-pack font families and rank icons are preserved.
Normal letters keep Minecraft's nearest sampling; smooth symbols retain linear sampling and scale-specific images.
