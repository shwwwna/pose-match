# Handoff: Pose Match

Last updated 2026-12-24.

**Start here:** the features of milestones 1 to 3 are built, but the app has never run on a real phone. Next is the owner's test shoot in milestone 1. Don't add features before it: it decides whether the app is worth finishing.

## What it is
An Android camera that shows a faint reference photo over the live view, so you can copy its pose and framing. For cosplay and client shoots.

## Decisions
| Topic | Decision | By |
|---|---|---|
| Idea, own repo | Camera with a see-through reference | Owner, 2026-12-24 |
| Tech | Native Kotlin and Jetpack Compose, Android only | Claude, not yet reviewed |
| Data | On the phone. No account, no internet permission | Claude, not yet reviewed |
| Android version | 10 and up, so photos save to the gallery without a storage permission | Claude, not yet reviewed |
| Main user | The person holding the phone, who directs the pose. Solo use with the front camera and timer comes second | Claude, not yet reviewed |
| Built past milestone 1 before the test shoot | "Go as far as you can" | Owner, 2026-12-24 |
| Look | Always dark. Orange means the reference, white means the camera | Claude, not yet reviewed |
| Application ID | `com.bysnstudio.posematch`. It can't change after the first release without users reinstalling | Claude, not yet reviewed |

## How it should work
1. Pick a reference from your photos, or share one into the app from another app.
2. It appears over the camera at 40% opacity. A slider changes that.
3. Drag, pinch and twist to line it up. **Lock** freezes it, and pinching then zooms the camera.
4. Hold a button to hide the reference for a clear look.
5. Take the photo. It saves to the gallery at full resolution, **without** the reference in it.
6. Compare the two side by side.

Also: flip the reference, front and back camera, a 3 or 10 second timer, volume button as shutter, recent references.

Rules:
- **What you see is what you save.** The saved photo must have the same framing as the preview, or lining things up is pointless.
- **Front camera saves mirrored,** as shown in the preview, so the comparison still lines up.
- References stay on the phone. Many will be other people's photos.
- With camera access denied, explain why it's needed and offer a button to open Settings.

### Not in version 1
Pose detection, match scores, AI, filters, retouching, video, manual exposure, sharing to social apps, iPhone.

## Milestones
Each ends with an APK the owner can install.

1. **The core.** Pick a reference, adjust it, take a photo.
   Done when a saved photo's framing matches the preview in portrait and landscape. Then the owner shoots 5 poses with the overlay and the same 5 by glancing at the reference on another screen. **If the overlay shots aren't clearly closer or faster, stop here.**
2. **Real shoots.** Timer, front camera, flip, lock, volume shutter, share into the app, recent references.
3. **Compare.** Side by side, hold to switch between the two, save the pair as one image.
4. **Release.** Icon, error states, TalkBack labels, smaller APK, signed build.

## Technical notes

### Camera
Use CameraX 1.7.0. `camera-camera2`, `camera-lifecycle` and `camera-compose` are already in the project and compile with this toolchain.

- **Matching framing.** Ask for 4:3 on both preview and capture, bind them in one `UseCaseGroup` with a shared `ViewPort`, and size the viewfinder to exactly that shape so nothing is cropped. Letterbox instead of filling the screen.
- **Overlay position.** Store it relative to the frame (offset as a fraction of its width, plus scale and rotation), not in pixels. It then survives rotation and works on the compare screen. Keep that math free of Android code and unit test it.
- **Rotation.** Keep the layout steady and rotate only the icons. Update the capture rotation from the device's orientation sensor. Large screens ignore a locked orientation, so tablets and foldables must still work.
- **Mirroring.** Set `ImageCapture.Metadata.isReversedHorizontal` for the front camera. Check the result on a real phone.

### Traps
- **Photo picker access is temporary.** Copy the reference into app storage right away, scaled to about 2048px on the long side.
- **Sideways references.** Apply the EXIF orientation when copying.
- **Gesture clashes.** Pinch means "resize reference" when unlocked and "zoom camera" when locked. Show which one is active.
- **Camera differences.** Behavior varies by phone. Test on the owner's phone first, then at least one other brand.
- **APK size.** 3.4 MB for release, 37 MB for debug. Shrinking is on, so test the release build too. Splitting by processor type isn't worth it.

### Permissions
`CAMERA` only. The system photo picker and saving to the gallery through `MediaStore` need none on Android 10 and up.

### Layout
```
app/src/main/kotlin/com/bysnstudio/posematch/
  MainActivity.kt     Shared pictures, volume buttons
  PoseViewModel.kt    All state and actions
  camera/     CameraX setup, capture, device rotation, saving
  overlay/    Position, scale and rotation math (pure Kotlin, unit tested), drawing the reference
  reference/  Import, downscale, recent list, remembered positions
  ui/         Camera screen, controls, reference sheet, compare, permission
```

### How it works
- **One frame.** Everything over the live view is laid out as the photo will be saved, then turned as a whole when the phone is held sideways. Gestures arrive already turned.
- **One drawing function.** `drawReference` draws the live view, the compare screen and the saved pair, so they can't disagree.
- **Recent references:** the last 24, each with its last position.
- **Mirrored photos** from the front camera are marked with an EXIF flag, not stored flipped. An app that ignores the flag shows them unmirrored or sideways. If that comes up, flip the pixels instead.
- **30-second limit on a photo,** because a camera that never answers would leave the shutter dead.
- **No copies to a new phone.** `allowBackup="false"` alone doesn't stop that on Android 12 and up, so `data_extraction_rules.xml` does.

### Design constraints
Usable outdoors at arm's length and with one hand, so controls stay near the bottom with high contrast over any image.

## Build and test
Same toolchain as [Giantless](https://github.com/shwwwna/giantless), the owner's screen-time app (its code and README still say "Unscroll"): Android Gradle Plugin 8.13.2, Gradle 8.14.3, Kotlin 2.2.21, Android SDK 36, JDK 17 or newer.

```bash
scripts/setup-android-sdk.sh          # Linux or a cloud session, once
./gradlew :app:assembleDebug          # APK in app/build/outputs/apk/debug/
./gradlew :app:testDebugUnitTest      # unit and screen tests, no phone needed
```

- **Library versions are pinned on purpose.** The newest Compose needs SDK 37 and Android Gradle Plugin 9.1 or later. Upgrade them together or not at all.
- **Cloud sessions:** Maven Central sometimes throttles shared addresses, and Gradle reports "Could not find ..." for libraries that exist. Point Gradle at Google's mirror, `https://maven-central.storage-download.googleapis.com/maven2/`, in `~/.gradle/init.d/`. Don't commit that.
- **Screen tests** save a picture of every screen in `app/build/screens`.
- **Emulator in a cloud session:** it works without hardware virtualization, but slowly (7 minutes to boot, seconds per tap). It has a 3D scene for a camera, which is good enough to check framing.
  - Use `system-images;android-30;default;x86_64` with `hw.camera.back=virtualscene`, and start it with `ANDROID_I_WANT_MY_TCG=yes emulator -avd NAME -accel off -no-window -gpu swiftshader_indirect`.
  - Photos only arrive once the camera has been running for about two minutes.
  - Tap with `adb emu event mouse X Y 0 1`, then `0 0`. The system photo picker ignores `adb shell input tap`.
  - Turn the phone with `adb emu sensor set acceleration 9.81:0:0`. Run `adb emu avd pause` while building.
- **It doesn't replace a phone.** List what wasn't tested on one, every time.

## Releasing
- `app/build.gradle.kts` signs releases when `keystore.properties` exists (never committed): `storeFile`, `storePassword`, `keyAlias`, `keyPassword`. Still to do: copy Giantless's `.github/workflows/release.yml` and a version tag that publishes the APK.
- Create the signing key once and back it up. Losing it means users must uninstall to update.
- **Sideloading rules are changing.** Google's developer verification started on 2026-09-30 in Brazil, Indonesia, Singapore and Thailand, and Google says it will expand to all apps on certified Android devices worldwide in 2027. A free limited account covers up to 50 devices without a government ID. Check the current state before sharing a download link. [Details](https://developer.android.com/developer-verification)

## Status
- 2026-12-24: milestones 1 to 3 built, plus the icon, error states, TalkBack labels and shrinking from milestone 4. All tests pass.
- **Checked on an emulator** (Android 11): saved photos match the preview within 0.3% of the frame's width, in portrait, held sideways one way, and with the front camera, mirrored. Also picking and sharing in a reference, dragging, lock, timer, volume shutter, compare, saving the pair, reopening after a kill, and missing camera permission.
- **Not checked on any device:** pinch and twist (tests only), camera zoom and its framing, tap to focus, holding the phone the other way or upside down, TalkBack, tablets and foldables (one test picture only), Android 10 and Android 12 or newer, and photo quality.

## Waiting on the owner
0. **The test shoot** in milestone 1: 5 poses with the overlay, the same 5 without.
1. Who usually holds the phone: a photographer, or you on a tripod? If it's mostly a tripod, the front camera and timer move into milestone 1.
2. Phone brand and Android version.
3. Is Android 10 as the minimum acceptable for the phones you'll use?
