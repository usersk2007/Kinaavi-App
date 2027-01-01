## Kinaavi 0.10.23 — Home Cards, Glass & Bug Fixes

### Home cards
- **Featured Artists** now use the artist's real, high-resolution portrait, full-bleed edge to edge, in Apple Music's style — no more framed tile, "ARTIST" badge or heavy scrim.
- **New Releases** now show a full-bleed, high-resolution square cover with the title and artist underneath; the repeated eyebrow and white play badge are gone.
- **Shelf cards** no longer clip their title and subtitle corners — only the cover is rounded.
- Square artwork is now requested at the exact card resolution from Apple and YouTube, and Apple artist portraits are cached, so cards fill in correctly and faster.

### Swiping, Back and menus
- Swiping a Home row all the way to its end no longer triggers Android's edge Back gesture and leaves the app — horizontal card rows now opt out of the system edge gesture.
- Fixed the "featured artist box" that appeared when pressing Back or lightly pulling the Now Playing sheet down: menus and their exiting lifted cards are now cleared whenever the player opens or Back navigates away, and can never sit underneath the player waiting to be uncovered.

### Liquid Glass
- Real lens refraction, depth and chromatic aberration are now on by default, with richer colour, a brighter directional rim, a crisp hairline border and a softer contact shadow — glass looks clear and alive instead of flat and dull.
- "Better Performance for Glass" remains available in Settings for a lighter frosted look.
- The bottom progressive blur has been removed.

### Stability
- More stable list keys in the Top Picks, Featured Artists and hero rows, and duplicate entries are collapsed, so a repeated shelf entry can no longer crash a row.
