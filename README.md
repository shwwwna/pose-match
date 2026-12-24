# Pose Match

An Android camera that shows a faint reference photo over the live view, so you can copy its pose and framing.

> **Status:** milestone 1 is built and not yet tried on a phone. See [HANDOFF.md](HANDOFF.md).

## Build

Needs JDK 17 or newer.

```bash
scripts/setup-android-sdk.sh          # Linux, once: installs the Android SDK
./gradlew :app:assembleDebug          # APK in app/build/outputs/apk/debug/
./gradlew :app:testDebugUnitTest      # tests, no phone needed
```

On a Mac or Windows, open the folder in Android Studio instead. It installs the SDK for you.
