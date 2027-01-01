# Puff for Kotlin

An animation system for Jetpack Compose apps. An app's design system gives the look; Puff gives the motion.

It has the same motions, names and numbers as [Puff for Flutter](https://github.com/Rykode/puff), and its tests check them against numbers that package wrote. It needs only Compose's foundation, so it works with Material or a design system of your own, and brings no colours, fonts or icons.

## Add it

In `settings.gradle.kts`:

```kotlin
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven("https://raw.githubusercontent.com/Rykode/puff-kotlin/maven") {
            content { includeGroup("rykode.puff") }
        }
    }
}
```

In the app's `build.gradle.kts`:

```kotlin
implementation("rykode.puff:puff:0.3.0")
```

It needs Android 7 (API 24) or later, and `compileSdk` 37.1, which its version of Compose asks for.

## Set it up

Put `PuffMotion` round the whole app:

```kotlin
setContent { PuffMotion(prefs) { App() } }
```

`PuffMotionPrefs` holds what a user may choose: `intensity`, `speed`, `entrance`, `press`, `ripple`, `scrollReveal`, `threshold` and `animatedNumbers`. If you leave `osReduced` out, the phone's "remove animations" setting turns motion off by itself.

## Use it

| To move | Use |
| --- | --- |
| A button under a press | `Modifier.puffClickable`, or `puffPress` and `puffFocus` with your own click |
| Cards and rows as a page opens or scrolls | `PuffRevealScope` round the page, `Modifier.puffReveal` on each |
| A menu | `PuffPopover` |
| A dialog | `PuffDialog` |
| A tooltip, side panel, toast or backdrop | `PuffPresence` with one of `PuffPresenceSpecs` |
| The lines inside any of these | `PuffCascadeItem` |
| A fold | `PuffDisclosure` |
| An icon | `Modifier.puffIcon` |
| A dragged card | `Modifier.puffDragLift` |
| A number | `PuffAnimatedNumber` |
| Anything else | `Modifier.puffPose` |
| A colour, border or size change | `LocalPuffMotion.current.tween(PuffDurations.COLOR)` as the `animationSpec` |

Always leave something on the screen while it goes: change `visible` or `open`, and let Puff take it away.

Give each row of a lazy list an `id` in `puffReveal`, or it arrives again every time it is scrolled back to.

### Lengths

Lengths are written in seconds at speed 1, and the default speed is 1.5: a length of 0.3 takes 0.2 seconds. Never hand a raw length to Compose. `LocalPuffMotion.current.tween(...)` and `ms(...)` turn it into the right one, and into nothing when motion is off. Rolling numbers keep their own pace.

### What differs from Flutter

- There is no pointer over a button on a phone, so an icon plays when its button is pressed.
- Blur needs Android 12. Before it, things arrive without.
- Not here yet: the window's launch, the mark that slides to what is selected, magnets and ring pulses.

## See it

```sh
./gradlew :demo:installDebug
```

The demo shows every motion, with controls for speed, intensity and entrance.

## Work on it with an app

To try a change in an app before releasing it, put this in the app's `settings.gradle.kts`, and take it out again before you commit:

```kotlin
includeBuild("../PuffKotlin")
```

If a number changes in the Flutter package, write the numbers again from there and run the tests here:

```sh
PUFF_NUMBERS=../PuffKotlin/puff/src/test/resources/puff-numbers.json flutter test tool/export_numbers_test.dart
```

## Release a version

1. Raise `version` in `gradle.properties` and say what changed in `CHANGELOG.md`.
2. Merge to `main` and wait for the checks.
3. Tag that commit: `git tag v0.3.0 && git push origin v0.3.0`. The library goes to the `maven` branch and the release is made from the changelog.
4. Raise the version in each app.

A released version never changes. A mistake gets a new version.

## Licence

[MIT](LICENSE)
