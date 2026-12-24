# Battery Peek

![Battery Peek: a tiny pet lives on your battery icon](play-store/images/feature-graphic-1024x500.png)

Battery Peek is an Android app that puts a tiny animated pet on your status bar. It peeks out from the battery icon, waves, dances and swings, then hides again. When the battery runs low, it asks you for a charger.

## Preview

| Your pet | Low battery | Pick a pet | Gestures |
|---|---|---|---|
| <img src="play-store/images/phone-1.png" width="200" alt="Billu the cat waving from the battery"> | <img src="play-store/images/phone-2.png" width="200" alt="Panda saying: 15% battery left, please charge me"> | <img src="play-store/images/phone-3.png" width="200" alt="Mirchi the chilli dancing on a swing"> | <img src="play-store/images/phone-4.png" width="200" alt="Mendu the frog hanging from the battery"> |

## What it does

- **Eight characters:** Billu the cat, Panda, Mendu the frog, Mirchi the chilli, Bhootu the ghost, Chai, Samosa and Robo.
- **Your own character:** make one from a photo. The face is found and the background removed on the phone.
- **Gestures:** choose one or more, such as wave, dance, sleep, swing and hug.
- **Charge reminder:** a short message at 15%, 10% and 5%.
- **Festival looks:** hats and colours around Christmas and New Year, switched on by date.
- **Fits the phone:** Auto adjust finds the battery icon, and the character adapts to the space around it. You can also set the position by hand.

The app does not replace the battery icon. The pet appears around it for a few seconds at a time.

## Build it yourself

You need JDK 17 or newer and the Android SDK, or a recent Android Studio. The app runs on Android 8.0 (API 26) and newer.

```sh
git clone https://github.com/shankar51689/Battery-Peek.git
cd Battery-Peek
./gradlew :app:assembleDebug
```

On Windows, use `.\gradlew.bat` in place of `./gradlew`. The app file is written to `app/build/outputs/apk/debug/`.

Run the tests:

```sh
./gradlew :app:testDebugUnitTest
```

On Windows, `.\release.bat` makes a signed release file. It asks for your own signing details the first time. The key and passwords stay on your computer and are ignored by git.

## Permissions

| Permission | Why |
|---|---|
| Display over other apps | Shows the pet on top of the status bar |
| Notifications | Shows that the app is running, with a button to turn it off |
| Run at startup | Brings the pet back after a restart, if it was on |
| Screen viewing | Asked only when you tap Auto adjust, to find the battery icon. Nothing is saved or sent |
| Internet | Used by Google ML Kit for its background removal model and for technical diagnostics. Photos are not uploaded |

## How the code is organised

The app is written in Kotlin with Jetpack Compose. The code is in `app/src/main/java/com/ms/jhaanko` (Jhaanko was the first name of the app).

| Folder | What is in it |
|---|---|
| `peek` | Characters, gestures, festival art and the animation |
| `overlay` | The service that draws on the status bar, and the speech bubble |
| `autoadjust` | Finding the battery icon on the screen |
| `photo` | Making a character from a photo |
| `ui` | The home screen, settings and preview |
| `data` | Saved settings |

## Contributing

Ideas, bug reports and pull requests are welcome. Every change is reviewed by the owner before it is merged. See [CONTRIBUTING.md](CONTRIBUTING.md).

## Credits

The typeface is [Baloo 2](https://fonts.google.com/specimen/Baloo+2) by Ek Type, under the SIL Open Font License 1.1. Face detection and background removal use [Google ML Kit](https://developers.google.com/ml-kit).
