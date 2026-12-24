# Pose Match

An Android camera that shows a faint reference photo over the live view, so you can copy its pose and framing.

> **Status:** works on an emulator, not yet tried on a real phone. The plan is in [HANDOFF.md](HANDOFF.md).

- Pick a reference, or share one in from another app. Drag, pinch and twist it into place, then lock it.
- Take the photo with the button, a volume key, or a 3 or 10 second timer. It saves exactly what the preview shows, without the reference.
- Compare the two side by side or in the same spot, and save the pair as one image.

Photos and references stay on the phone. The app has no internet access.

## Build

Needs JDK 17 or newer.

```bash
scripts/setup-android-sdk.sh          # Linux, once: installs the Android SDK
./gradlew :app:assembleDebug          # APK in app/build/outputs/apk/debug/
./gradlew :app:testDebugUnitTest      # tests, no phone needed
```

On a Mac or Windows, open the folder in Android Studio instead. It installs the SDK for you.
