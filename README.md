# Measure

An Android app that measures real things with the camera, plus a level. No ads, no account. Built with Kotlin, Jetpack Compose and ARCore.

<img src="docs/store/phone/1-length.png" width="240" alt="A sideboard with its width and height measured"> <img src="docs/store/phone/2-area.png" width="240" alt="A coffee table with its area"> <img src="docs/store/phone/5-level.png" width="240" alt="The level at 0 degrees">

## Install

Download the newest APK from the [releases](https://github.com/ibnuh/measure/releases) and open it on your phone (Android 10 or later). Android asks you to allow installing from your browser the first time. Newer versions install over older ones and keep your settings.

## Use

- **Measure**: aim the ring at a surface, tap **+** to start, aim at the other end, tap **+** again. Starting on an existing point snaps to it, and closing a shape shows its area. Tap a value to see it in both unit systems, copy it or save it under a name. The magnifier shows a close-up of the aim. To correct a point, aim at it, tap **Move this point**, aim at the right spot and tap **+**.
- **Level**: stand the phone on an edge or lay it flat. Tap to use the current angle as zero.
- **Settings** (next to the tabs): units, the magnifier, autofocus, which tabs rotate with the phone, tenths of a degree on the level, and vibration.

Measuring needs a [phone that supports ARCore](https://developers.google.com/ar/devices). The level works on any phone with Android 10 or later. For the best result move the phone from side to side first, and aim from about 0.5 to 2 m away in good light. AR measurements are estimates, so use a real tape measure before cutting anything.

## Build

Needs JDK 21 and the Android SDK (platform 37.2). Set `sdk.dir` in `local.properties`, or open the folder in Android Studio.

```sh
./gradlew installDebug        # onto a connected phone
./gradlew testDebugUnitTest   # unit tests
./gradlew assembleRelease     # release APK
```

The release APK is signed when `keystore.properties` exists in the project root (it is git-ignored) with `storeFile`, `storePassword`, `keyAlias` and `keyPassword`. Without it the APK is unsigned.

[docs/release.md](docs/release.md) has the release checklist, and `docs/store` the Google Play texts and graphics.

## Code

| Package | What is in it |
| --- | --- |
| `core` | Plain Kotlin without Android: points and segments, area, units, projection, tilt. Unit tested. |
| `ar` | The ARCore session and the OpenGL drawing of the camera image, lines and ring. |
| `measure` | The measuring screen, value labels and saving photos. |
| `level` | The level screen. |
| `saved` | The saved measurements and the page that lists them. |
| `settings` | The settings page and where the choices are stored. |
| `ui` | Colors, shared controls and the page layout. |

`core/Aim.kt` decides what the ring points at: which surface wins, how the aim is steadied, and when AR has settled enough to place a point.

Lines are drawn in OpenGL in the same frame as the camera image so they do not drift from it. Labels are drawn by Compose on top.

## License

[MIT](LICENSE). ARCore is not covered by it: Google provides that under its [own terms](https://developers.google.com/ar/develop/terms).
