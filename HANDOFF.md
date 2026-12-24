# Handoff: Pose Match

Last updated 2026-12-24.

**Start here:** milestone 1 is built but has never run on a phone. Have the owner install it, check framing and try it on a real shoot before starting milestone 2.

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
- **APK size.** The debug APK is 36 MB, against 10 MB for the same starter without the camera library. Turn on code shrinking and split by processor type for release.

### Permissions
`CAMERA` only. The system photo picker and saving to the gallery through `MediaStore` need none on Android 10 and up.

### Suggested layout
```
app/src/main/kotlin/com/bysnstudio/posematch/
  camera/     CameraX setup, capture, saving
  overlay/    Position, scale and rotation math (pure Kotlin, unit tested)
  reference/  Import, downscale, recent list
  ui/         Camera screen, reference picker, compare
```

### Design
Not decided. Constraints: usable outdoors at arm's length and with one hand, so controls stay near the bottom with high contrast over any image. The camera screen is always dark. Avoid the default Material purple look.

## Build and test
Same toolchain as [Giantless](https://github.com/shwwwna/giantless), the owner's screen-time app (its code and README still say "Unscroll"): Android Gradle Plugin 8.13.2, Gradle 8.14.3, Kotlin 2.2.21, Android SDK 36, JDK 17 or newer.

```bash
scripts/setup-android-sdk.sh          # Linux or a cloud session, once
./gradlew :app:assembleDebug          # APK in app/build/outputs/apk/debug/
./gradlew :app:testDebugUnitTest      # unit and screen tests, no phone needed
```

- **Library versions are pinned on purpose.** The newest Compose needs SDK 37 and Android Gradle Plugin 9.1 or later. Upgrade them together or not at all.
- **Cloud sessions:** Maven Central sometimes throttles shared addresses, and Gradle reports "Could not find ..." for libraries that exist. Point Gradle at Google's mirror, `https://maven-central.storage-download.googleapis.com/maven2/`, in `~/.gradle/init.d/`. Don't commit that.
- **No emulator** in Claude's cloud sessions (no hardware virtualization, checked 2026-12-24). Anything that needs a device has to be tried on the owner's phone. List what wasn't tested, every time.

## Releasing
- Copy Giantless's setup: `keystore.properties` (never committed), `.github/workflows/release.yml`, and a version tag that publishes the APK.
- Create the signing key once and back it up. Losing it means users must uninstall to update.
- **Sideloading rules are changing.** Google's developer verification started on 2026-09-30 in Brazil, Indonesia, Singapore and Thailand, and Google says it will expand to all apps on certified Android devices worldwide in 2027. A free limited account covers up to 50 devices without a government ID. Check the current state before sharing a download link. [Details](https://developer.android.com/developer-verification)

## Status
- 2026-12-24: repo set up. The starter app builds with the camera library.
- 2026-12-24: milestone 1 built: pick a reference, drag, pinch, twist, opacity, hold to hide, reset, take a photo to `Pictures/Pose Match`. Back camera only. Build, unit and screen tests and lint pass. Assumed the person holding the phone directs the pose.
- **Not tested (needs a phone):** the live preview, saved framing against the preview in portrait and landscape, saved photo orientation, photo resolution, the photo picker, EXIF orientation of references, gestures by hand, the permission flow, tablets and foldables.
- The reference itself is kept after closing the app; its position and opacity may reset.
- While held sideways, the reference turns to stay upright and re-fits the wide frame. System toasts and the start of the layout stay portrait.

### Framing check for the owner
1. Point at something with hard edges. Note exactly what touches each edge of the preview.
2. Take the photo and open it in the gallery. The same things should touch the same edges, with nothing extra.
3. Repeat held sideways, both ways round. The photo should open the right way up.

## Waiting on the owner
None of these block milestone 1.
1. Who usually holds the phone: a photographer, or you on a tripod? If it's mostly a tripod, the front camera and timer move into milestone 1.
2. Phone brand and Android version.
3. Is Android 10 as the minimum acceptable for the phones you'll use?
