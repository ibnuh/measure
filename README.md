# Measure

An Android app that measures real things with the camera, plus a level. Built with Kotlin, Jetpack Compose and ARCore.

## Use

- **Measure**: aim the ring at a surface, tap **+** to start, aim at the other end, tap **+** again. Starting on an existing point snaps to it, and closing a shape shows its area. Tap a value to see it in both unit systems or copy it.
- **Level**: stand the phone on an edge or lay it flat. Tap to use the current angle as zero.

Measuring needs a [phone that supports ARCore](https://developers.google.com/ar/devices). The level works on any phone with Android 10 or later. AR measurements are estimates, so use a real tape measure before cutting anything.

## Build

Needs JDK 21 and the Android SDK (platform 37.2). Set `sdk.dir` in `local.properties`, or open the folder in Android Studio.

```sh
./gradlew installDebug        # onto a connected phone
./gradlew testDebugUnitTest   # unit tests
./gradlew assembleRelease     # release APK
```

The release APK is signed when `keystore.properties` exists in the project root (it is git-ignored) with `storeFile`, `storePassword`, `keyAlias` and `keyPassword`. Without it the APK is unsigned.

## Code

| Package | What is in it |
| --- | --- |
| `core` | Plain Kotlin without Android: points and segments, area, units, projection, tilt. Unit tested. |
| `ar` | The ARCore session and the OpenGL drawing of the camera image, lines and ring. |
| `measure` | The measuring screen, value labels and saving photos. |
| `level` | The level screen. |
| `ui` | Colors and shared controls. |

Lines are drawn in OpenGL in the same frame as the camera image so they do not drift from it. Labels are drawn by Compose on top.
