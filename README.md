# Pose Match

An Android camera that shows a faint reference photo or video over the live view, so you can copy its pose and framing.

- Load a whole set of poses and switch with one tap. Each remembers where you placed it.
- A pose can be a video too. It loops without sound, and you can freeze it on the moment you want.
- Drag, pinch and twist a pose to line it up, then lock it.
- Photos save to the gallery without the pose in them, framed exactly like the preview.
- Compare the photo with the pose side by side, and save both as one image.
- Photo, video and manual controls, plus the phone's own Night, HDR and Portrait where it offers them.

Needs Android 10 or newer. Poses stay on the phone: no account, no internet access.

## Install

**[Download PoseMatch.apk](https://github.com/shwwwna/pose-match/releases/latest/download/PoseMatch.apk)** on your phone and open it. If Android asks, allow your browser to install apps.

To update, install the new version over the old one. Your poses stay. [All versions](https://github.com/shwwwna/pose-match/releases)

> **Status:** early version. See [HANDOFF.md](HANDOFF.md).

## Build

Needs JDK 17 or newer.

```bash
scripts/setup-android-sdk.sh          # Linux, once: installs the Android SDK
./gradlew :app:assembleDebug          # APK in app/build/outputs/apk/debug/
./gradlew :app:testDebugUnitTest      # tests, no phone needed
```

On a Mac or Windows, open the folder in Android Studio instead. It installs the SDK for you.
