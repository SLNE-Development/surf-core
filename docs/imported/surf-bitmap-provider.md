# surf-bitmap-provider

Renders text and player heads with the bitmap glyphs of the surf resource pack. Merged into
`surf-core-api-common` (`dev.slne.surf.core.api.bitmap`); used by clan tags, `/surfcore bitmap`
and the MiniPlaceholder `<bitmap_translate:…>`.

## Glyphs

- Letters `a`–`z`, digits and the symbols of `UtilityProvider` map to private-use characters
  U+A411 to U+A463 of the pack's default font. `BitmapProvider.translateToComponent` lower-cases its
  input and draws a background row (`BITMAP_BACKGROUND`, U+A441, one column per pixel of each
  glyph's width) behind the text.
- Spaces are a positive space of four pixels with four background columns. Characters without a
  glyph (umlauts, `@`, …) are left out: their width is unknown and the text would drift away from
  its background.
- Horizontal shifts use the space characters U+E101 to U+E110 (negative) and U+E112 to U+E121
  (positive) of `Spacing`; the pack has to define them with those advances.

## Pack sources

The font definition `bitmaps.yml` and its textures are kept in
`api/common/src/test/resources/bitmap/`, outside the published jar. They are not loaded at runtime;
`GlyphTableTest` checks the glyph tables of the providers against `bitmaps.yml`, so a character
change has to be made in both places (and in the resource pack, which is built elsewhere).

Known gaps of these sources: `bitmap_euro` refers to a `bitmap_template` defined nowhere (its
texture is 14 pixels high), `hyphen.png` has no entry (the hyphen comes from the grid `bitmap.png`),
the textures are named `surf:bitmaps/…` while the folder is `bitmap/`, and three cells of
`bitmap.png` (U+A43E to U+A440) are unused.


## Heads

`getHeadRowsByUuid` renders a player's head from their skin on Mojang's session server; accounts
without a skin get the default skin. Heads are cached (up to 1000, for 30 minutes); requests to
Mojang time out after five seconds. A failure (rate limit, unreachable or unreadable answer) is
thrown as an `IOException` and not cached; `/surfcore bitmap head` reports it as
`bitmap.head.failed`. The implementation still lives in the API module; moving the network code
out of it belongs to the API rework.
