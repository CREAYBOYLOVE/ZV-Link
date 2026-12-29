# ZV Link for Android

[中文](../README.md) · [Download v0.2.1](https://github.com/CREAYBOYLOVE/ZV-Link/releases/tag/v0.2.1) · [Attribution](ATTRIBUTION.md)

ZV Link lets you review existing photos on a Sony ZV-E10 II (ZV-E10M2), select JPEG and ARW originals, or use an Android phone as a wireless monitor and remote shutter. It runs locally without an account or cloud service. The Kotlin implementation adapts parts of [alpha2go](https://github.com/Knallli/alpha2go) to Android.

**Pre-release · Android 10+.** For a fresh install on either device, use [Tablet Release](https://github.com/CREAYBOYLOVE/ZV-Link/releases/download/v0.2.1/ZV-Link-0.2.1-tablet-release.apk) (`link.zv`). [Phone Debug](https://github.com/CREAYBOYLOVE/ZV-Link/releases/download/v0.2.1/ZV-Link-0.2.1-phone-debug.apk) is for testing and upgrading a matching debug installation (`link.zv.debug`). Both packages adapt to screen size. They have separate app data. Keep the same package and signing key when upgrading.

Phone Debug v0.2.1 was tested with an Android 16 phone and ZV-E10M2 firmware 1.02. Tablet testing covered Release through v0.2.0. Release v0.2.1 has not yet been tested separately on hardware. Keep your card originals.

## New in this release

- Swipe left or right on a full-screen photo to change photos. Swipe up or down for the next or previous look. When zoomed in, drag to pan. Double tap to reset. Tap ↻ to rotate and ✓ to select.
- Tap 滤镜 to select one of 16 looks or import an unzipped RGB 3D .cube file (2–65 points, up to 16 MiB). Swipe the bottom strip in live view. Select 原色 to reset.
- Choose JPEG or JPEG + RAW and check 另存滤镜 JPEG to save an extra full-size, re-encoded JPEG under `Pictures/ZV Link/Filters/`. One look applies to the batch. RAW-only shots cannot generate this copy. The camera originals and recordings remain unchanged.
- Tap the gear and select one of three appearance cards. The theme persists across restarts.

## Try one pair first

1. Install the release APK from the link above. Enable Remote Shooting on the camera and open Wi-Fi Direct Info.
2. Join that network in Android Wi-Fi settings. Stay connected even if Android reports no internet. Leave camera authentication enabled.
3. Tap 连接相机 (Connect), then 照片相册 (Album). The tested camera advertised a direct session without SSH. Use a trusted camera hotspot. Do not enter Wi-Fi credentials into an SSH prompt.
4. Tap a circle or hold and drag across rows. Reverse direction to shrink the range. Tap a photo to inspect the preview. Tap 下载 (Download), choose JPEG, RAW or both, review the file count and confirm. Dual-format selection skips incomplete pairs.
5. Check `Pictures/ZV Link/JPEG/` and `Pictures/ZV Link/RAW/`. A phone gallery may not decode ARW. Verify with a RAW reader before relying on the copy.

## Remote control

Leave the album first. Set still image storage to camera only. The app may switch dual storage to camera only before firing and leaves that setting in place. Hold the white button for half-press AF, release to shoot, or slide off to cancel. Tap the red button to toggle camera recording. Check the camera after any timeout. Leaving the screen does not stop recording. Tap live view to hide controls.

The UI is primarily in Chinese. BLE scanning is optional. Proprietary BLE pairing and wake-up are not implemented. Other cameras, long sessions, interrupted transfers and all exposure modes remain unverified.

## Development

Open the root in Android Studio with SDK 36. Run `./gradlew testDebugUnitTest assembleDebug` or `.\gradlew.bat testDebugUnitTest assembleDebug` on Windows. Tested with JBR 25. Please include firmware, Android version, steps and actual results when reporting issues. Remove private data from logs. No Sony SDK is bundled. Independent project under [Apache-2.0](../LICENSE).
