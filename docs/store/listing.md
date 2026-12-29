# Google Play listing

## Title (30 characters at most)

AR Ruler and Level

## Short description (80 at most)

Measure lengths and areas with your camera, plus a level. Open source, no ads.

## Full description

Point your phone at something, tap both ends and read its length.

MEASURE
- Lengths between any two points, on tables, floors and walls
- Close a shape to see its area
- A magnifier for hitting corners exactly
- Move a point that landed in the wrong place
- Centimeters and meters, or inches and feet
- Save measurements under a name, or a photo with them on it

LEVEL
- Stand the phone on any edge or lay it flat
- Set any angle as zero

No account, no ads. Open source: https://github.com/ibnuh/measure

Measuring needs a phone that supports Google Play Services for AR (ARCore). The level works on every phone with a motion sensor. Measurements are estimates, so use a tape measure when the exact size matters.

This application runs on Google Play Services for AR (ARCore), which is provided by Google and governed by the Google Privacy Policy.

## Graphics

- `icon-512.png`: app icon
- `feature-1024x500.png`: feature graphic
- `phone/1-length.png` to `phone/7-open.png`: phone screenshots, 1080x1920, in this order
- Promo video: Google Play takes a YouTube link, so upload the wide video there first (public or unlisted, ads off, no age limit)

The app draws every line, label and button in the screenshots and the video. The room behind them is a rendered 3D scene with furniture of known size, because ARCore can't track in the emulator. The furniture comes from Poly Haven (CC0).

## Alt text for the screenshots

1. A sideboard with its width marked 2.44 m and its height 68.0 cm
2. A coffee table outlined at 60.0 cm by 1.20 m with its area in the middle
3. The ring on the corner of a picture frame, with a magnified view of that corner
4. A cardboard box with its two top edges and its height measured
5. The level at 0 degrees on green
6. The level lying flat, with two circles that almost meet
7. The settings page

## Data safety form

ARCore's collection counts as the app's own. Check the answers against <https://developers.google.com/ar/develop/play-safety-label> when filling in the form.

| Question | Answer |
| --- | --- |
| Collects data | Yes: user IDs, device IDs, diagnostics, app activity (all by ARCore) |
| Required or optional | Required |
| Purpose | Analytics |
| Shared with others | No |
| Encrypted in transit | Yes |
| Camera images, photos, location | Not collected |
