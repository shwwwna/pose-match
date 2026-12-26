# Handoff: Pose Match

Last updated 2026-12-26.

**Start here:** all four milestones are built, and the app is [public on GitHub](https://github.com/shwwwna/pose-match/releases). The owner has it on Android, but the results of the [phone checklist](#phone-checklist) and the 5-pose test aren't recorded here yet. Get those before adding features.

## What it is
An Android camera that shows a faint reference photo or video over the live view, so you can copy its pose and framing. For cosplay and client shoots.

## Decisions
| Topic | Decision | By |
|---|---|---|
| Idea, own repo | Camera with a see-through reference | Owner, 2026-12-24 |
| Tech | Native Kotlin and Jetpack Compose, Android only | Claude, not yet reviewed |
| Data | On the phone. No account, no internet permission | Claude, not yet reviewed |
| Android version | 10 and up, so photos save to the gallery without a storage permission | Owner, 2026-12-26 |
| Main user | A photographer, and the owner alone on a tripod, about equally. Timer and camera switch stay on the main screen | Owner, 2026-12-26 |
| Poses | Several at once, easy to switch between | Owner, 2026-12-26 |
| Video poses | A pose can be a video | Owner, 2026-12-26 |
| How video poses behave | They loop without sound. A playing one starts over with each recording, and a frozen one stays put | Claude, not yet reviewed |
| Camera | Full function: flash, zoom, brightness, grid, photo shapes, video, manual controls, and the phone's own Night, HDR and Portrait. No RAW | Owner, 2026-12-26 |
| Look | Bold and playful | Owner, 2026-12-26 |
| Order of work | Build milestones 1 to 3 together, then test once | Owner, 2026-12-26 |
| Test phone | Samsung, model not given yet | Owner, 2026-12-26 |
| Application ID | `com.bysnstudio.posematch`. It can't change after the first release without users reinstalling | Claude, not yet reviewed |

## How it should work
1. Pick one or more references from your photos and videos, or share them into the app from another app. They line up in a strip above the shutter. One tap switches, and each pose remembers its own position. A tick marks poses that have a photo.
2. It appears over the camera at 40% opacity. A slider changes that.
3. Drag, pinch and twist to line it up. **Lock** freezes it, and pinching then zooms the camera.
4. Hold a button to hide the reference for a clear look.
5. Take the photo. It saves to the gallery at full resolution, **without** the reference in it.
6. Compare the two side by side.

A video pose loops without its sound. Pause it, or slide along the bar under the strip, to freeze it on one moment. Each video remembers where it was frozen. The comparison uses the moment that was on screen when the photo was taken.

The bin next to the mirror button removes the pose in use, with an undo. The photos taken with it stay in the gallery.

Also: flip the reference, front and back camera, a 3 or 10 second timer, volume button or Bluetooth remote as shutter, and a grid of all poses for picking and removing.

Modes: Video, Photo, Pro (ISO, shutter speed, white balance, focus), and HDR, Night and Portrait where the phone offers them to other apps.

Rules:
- **What you see is what you save.** The saved photo must have the same framing as the preview, or lining things up is pointless.
- **Front camera saves mirrored,** as shown in the preview, so the comparison still lines up.
- References stay on the phone. Many will be other people's photos.
- With camera access denied, explain why it's needed and offer a button to open Settings.

### Not in version 1
Pose detection, match scores, AI, filters, retouching, RAW, sharing to social apps, iPhone.

## Milestones
Each ends with an APK the owner can install.

1. **The core.** Built. Pick a reference, adjust it, take a photo.
   Done when a saved photo's framing matches the preview in portrait and landscape. Then the owner shoots 5 poses with the overlay and the same 5 by glancing at the reference on another screen. **If the overlay shots aren't clearly closer or faster, stop here.**
2. **Real shoots.** Built. Timer, front camera, flip, lock, volume shutter, share into the app, recent references.
3. **Compare.** Built. Side by side, hold to switch between the two, save the pair as one image.
4. **Release.** Built. Icon, error messages, TalkBack labels, and a small signed APK on GitHub.

## Technical notes

### Camera
CameraX 1.7.0. `camera/CameraSession.kt` is the only file that talks to it.

- **Matching framing.** Preview and capture ask for the same shape and share one `ViewPort`, and the screen sizes the viewfinder from what CameraX reports. `CameraSessionTest` checks this on real CameraX with a made-up phone.
- **Overlay position.** `overlay/Placement.kt` stores it relative to the frame *as the photographer sees it upright*, so it means the same sideways, on the compare screen and in the exported picture.
- **Rotation.** Phones stay in portrait and only the icons and the pose turn. Large screens ignore that lock and get a side by side layout.
- **Night, HDR and Portrait** are looked up in the background, because asking the phone can block for seconds. They can appear a moment after the camera opens.
- **ISO and shutter speed go manual together.** Android has no half-manual exposure before version 16. The other value starts from what the phone was using.
- **White balance** offers presets, not degrees Kelvin, which needs per-phone color data before Android 16.
- **Video stabilization is off** because it crops the video but not the preview.

### Video poses
- **Playback** is Android's own `MediaPlayer` on a `TextureView`, in `reference/PosePlayer.kt` and `ui/VideoPose.kt`. The usual `SurfaceView` can't be see-through or turned.
- **A still covers for it** until the video draws its first frame, and for good if the video won't play.
- **The app keeps a full copy** of each video, at its original size. Shrinking them would take about as long as watching them.
- **In the background** the screen stops updating, so the player is told to stop directly.

### Traps
- **Photo picker access is temporary.** Copy the reference into app storage right away, scaled to about 2048px on the long side.
- **Sideways references.** Apply the EXIF orientation when copying.
- **Gesture clashes.** Pinch means "resize reference" when unlocked and "zoom camera" when locked. The tag on the picture and the lock's color show which one is active.
- **Lifting the last finger** gives a touch event with no position. Ignore it, or the pose's position becomes "not a number".
- **Camera differences.** Behavior varies by phone. Test on the owner's phone first, then at least one other brand.
- **APK size.** The debug APK is 39 MB. Release is 3.7 MB, so splitting by processor type isn't worth it.

### Permissions
`CAMERA`, and `RECORD_AUDIO` the first time video mode opens. Without the microphone, video records silently and says so. The system photo picker and saving to the gallery through `MediaStore` need none on Android 10 and up.

### Layout
```
app/src/main/kotlin/com/bysnstudio/posematch/
  camera/     CameraX setup, capture, saving
  overlay/    Position, scale and rotation math (pure Kotlin, unit tested)
  reference/  Import, downscale, pose list, video poses, side by side picture
  ui/         Camera screen, Pro controls, all poses, compare
  PoseMatchModel.kt   App state and what the buttons do
```

### Design
Bold and playful, with a comic book burst as the shutter. **Color has one job:** yellow is anything that changes the pose, pink is anything that changes the camera, red is recording. Keep to that when adding controls.

The rest is black so it doesn't compete with the photo. Main controls stay near the bottom for one hand. Titles use Dela Gothic One, cut down to basic Latin letters (license in `licenses/`), so other scripts fall back to the system font.

## Build and test
Same toolchain as [Giantless](https://github.com/shwwwna/giantless), the owner's screen-time app (its code and README still say "Unscroll"): Android Gradle Plugin 8.13.2, Gradle 8.14.3, Kotlin 2.2.21, Android SDK 36, JDK 17 or newer.

```bash
scripts/setup-android-sdk.sh          # Linux or a cloud session, once
./gradlew :app:assembleDebug          # APK in app/build/outputs/apk/debug/
./gradlew :app:testDebugUnitTest      # unit and screen tests, no phone needed
```

- **Library versions are pinned on purpose.** The newest Compose needs SDK 37 and Android Gradle Plugin 9.1 or later. Upgrade them together or not at all.
- **Cloud sessions:** Maven Central sometimes throttles shared addresses, and Gradle reports "Could not find ..." for libraries that exist. Point Gradle at Google's mirror, `https://maven-central.storage-download.googleapis.com/maven2/`, in `~/.gradle/init.d/`. Don't commit that.
- **Seeing the app without a phone:** the screen tests save pictures to `app/build/screenshots/`.
- **Google's server:** the build needs `dl.google.com`. In a cloud session, that host must be allowed in the environment's network settings.
- **Emulator in a cloud session:** it works without hardware virtualization, but slowly (about 5 minutes to boot).
  - Use `system-images;android-30;default;x86_64` with `hw.camera.back=emulated`, and start it with `ANDROID_I_WANT_MY_TCG=yes emulator -avd NAME -accel off -cores 4 -no-window -gpu swiftshader_indirect`. With 2 cores it kept freezing.
  - To share a pose in with `adb shell am start -a android.intent.action.SEND`, pass the picture with `-d` as well as `--eu android.intent.extra.STREAM`. Otherwise the app isn't allowed to read it.
- **It doesn't replace a phone.** List what wasn't tested on one, every time.

## Releasing
1. Raise `versionCode` and `versionName` in `app/build.gradle.kts`.
2. Push a matching tag, such as `v0.1.1`. `.github/workflows/release.yml` runs the tests, builds the signed APK and publishes it as `PoseMatch.apk`. It stops if a test fails or the tag doesn't match the version.

- **Signing key.** CI reads it from the repository secrets `ANDROID_KEYSTORE_BASE64` and `ANDROID_KEYSTORE_PASSWORD`. A local release build reads `keystore.properties` (never committed): `storeFile`, `storePassword`, `keyAlias` (`posematch`) and `keyPassword`. The owner has the only copies of the key. Losing it means users must uninstall to update, which deletes their poses.
- **Is an APK the real one?** Its certificate's SHA-256 is `55147df6606859e21c949b02205f2d9ca39387e60970e4ee5d07e5baa3b3d0e0`. Check with `apksigner verify --print-certs`.
- **Release builds are shrunk** (3.7 MB, against 39 MB for debug), so try the release APK itself, not only the debug one.
- **A published APK is never replaced.** Fix mistakes with a new version.
- **Cloud sessions** can't create GitHub releases or add secrets (checked 2026-12-26). The owner publishes on GitHub's **Releases > Draft a new release** page: type the new tag there and publish. With the secrets in place, the APK appears a few minutes later.
- **Sideloading rules are changing.** Google's developer verification started on 2026-09-30 in Brazil, Indonesia, Singapore and Thailand, and Google says it will expand to all apps on certified Android devices worldwide in 2027. A free limited account covers up to 50 devices without a government ID. Check the current state before sharing a download link. [Details](https://developer.android.com/developer-verification)

## Phone checklist
Tests can't cover these. Try them on the Samsung first.

1. A photo's edges match the preview, held upright and sideways, in 4:3, 16:9 and square.
2. A front camera photo and video are mirrored like the preview, in the gallery as well as in the app.
3. Which of Night, HDR and Portrait appear, and whether each one saves a photo.
4. 0.6x switches to the wide lens. Not every phone lets other apps do that.
5. Pro: the picture changes with each slider, and the saved photo matches it.
6. Video plays back with sound and the right way up. Try pausing, and switching poses mid-video.
7. Volume buttons take a photo.
8. A video pose plays smoothly over the camera, the right way up, also while recording. Its colors look normal if it was filmed in HDR.
9. Freezing a video pose, taking a photo and comparing shows the same moment you froze.
10. A long video (several minutes, 4K) can be added without a long wait.
11. The controls are readable in sunlight and reachable with one hand.

## Status
- 2026-12-26: release setup, and a signed 0.1.0 APK for the first GitHub release. 87 tests pass. That APK was run on an emulator (Android 11): it installs, shows the live camera, takes in a shared pose, shows it over the view, and saves a photo with the volume button, framed like the preview and without the pose. Not tried there: video, Pro, compare, the front camera, the photo picker, and moving a pose.
- 2026-12-26: video poses, and a remove button on the camera screen. Not run on a phone; tests (87 pass) only cover what the app asks of the video player, not real playback.
- 2026-12-26: milestones 1 to 3 built, plus the full camera. 62 tests pass. Not run on a phone.
- 2026-12-24: repo set up with a starter app.

## Waiting on the owner
1. The phone checklist, then the 5-pose test in milestone 1.
2. Phone model and Android version.
3. Back up the signing key, and add the two signing secrets to GitHub (see [Releasing](#releasing)). Until they're there, pushing a tag fails with a message saying so.
4. Phones with a test APK from before 0.1.0 must uninstall it first, because those were signed with throwaway keys. That deletes the poses in the app, but not the photos in the gallery.
