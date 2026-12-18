# FG Cam

[English](./README.md) | [简体中文](./README_zh.md) | [繁體中文](./README_tc.md)

**FG Cam** is an Xposed module that replaces the camera preview and photo capture of selected apps with a video and an image you choose, stored in `/sdcard/DCIM/Camera1` (`virtual.mp4` and `1000.bmp`). It is the modernized, renamed continuation of the open-source [android_virtual_cam](https://github.com/w2016561536/android_virtual_cam) project (package `com.fgcam`, formerly `com.example.vcam` / "VCAM").

> ## ⚠️ Disclaimer
>
> **DO NOT USE FOR ANY ILLEGAL PURPOSE. YOU TAKE FULL RESPONSIBILITY AND CONSEQUENCE.**
>
> FG Cam is provided for lawful testing, QA, automation, privacy research and educational use on devices you own or are authorized to test. Using it to deceive people, impersonate others, violate privacy, circumvent identity verification, commit fraud, or break any law or platform policy is strictly prohibited. The authors and contributors accept no liability for misuse or damages.

## Compatibility

| Item | Value |
| --- | --- |
| Android | 7.0+ (API 24), built and tested for Android 16/17 (API 36/37) |
| Rootful frameworks | LSPosed, Vector |
| Rootless framework | LSPatch (integrated mode, embeds the module into one patched app) |
| Target APIs | Camera1 (`android.hardware.Camera`) and Camera2 (`android.hardware.camera2`) |
| Module package | `com.fgcam` (`assets/xposed_init` → `com.fgcam.HookMain`) |

Not every camera app can be hooked. The stock system camera and apps using native/private camera pipelines may not work (see [Limitations](#limitations)).

## Features

- Replaces the live preview (Camera1 surfaces and Camera2 sessions) with a looping `virtual.mp4`
- Replaces JPEG/YUV photo callbacks with `1000.bmp`
- In-app **Select replacement video** / **Select replacement photo** pickers copy your chosen media into `DCIM/Camera1` with correct names, no manual file management needed
- Choose what the camera preview shows: the replacement video (`virtual.mp4`, default) or the replacement photo (`1000.bmp`), via the **Show the replacement photo in the camera preview** switch (`preview_image.jpg`)
- Camera2 still capture works with CameraX and HALs that require real JPEG streams: replacement images are written in place into the app's real ImageReader buffers, with a shadow ImageReader fallback when the real JPEG buffer is too small
- **Intent camera mock**: apps that launch the system camera with `ACTION_IMAGE_CAPTURE` receive `1000.bmp` (written to `EXTRA_OUTPUT` or returned as thumbnail) instead of opening a real camera; disable with `no_intent_mock.jpg`
- **Per-app overrides**: media and marker files placed in the target app's own `Android/data/<package>/files/Camera1/` take precedence; the **Copy media to another app's private folder** button syncs both media and switch states
- Modern card-based configuration screen with setup checklist, media thumbnails, in-app video/photo preview, resolution and aspect hints, **Remove selected video and photo**, **Per-app settings**, **Backup / restore** (zip), Help/LSPatch guide and Diagnostics; switches auto-sync to the last chosen app
- Front-camera mirror option (`mirror_front.jpg`) mirrors injected photos/YUV, image preview and video preview (via the GL renderer) for the front camera
- GL video preview renderer (`MediaPlayer -> SurfaceTexture -> GLES`) with centre-crop fill mode (`preview_crop.jpg`) and in-app preview using the same renderer
- Per-app media profiles: choose a dedicated video and/or photo per app from Per-app settings
- Configuration screen with switches for video audio, per-app private directory and toast messages
- Works on scoped storage / modern Android: automatically falls back to the target app's private directory when the public directory is unreadable
- Read-only, path-safe media content provider (`com.fgcam.files`) for target apps without direct storage permission
- No `INTERNET` permission, no analytics, no telemetry; app backup excluded

## Installation

### Rootful (LSPosed / Vector)

1. Install the FG Cam APK. The Xposed manager (LSPosed/Vector) will list it as a module.
2. Enable the module and set its scope to the **target app**, not System Framework.
3. Install the target app and grant it camera permission; grant it storage permission if you want the public `DCIM/Camera1` directory to be used.
4. Open FG Cam, grant **All files access** (storage) when asked, then pick the replacement video and photo.
5. Force stop and reopen the target app, then open its camera.

### Rootless (LSPatch)

Patch the target app with the FG Cam APK embedded, so no root or Xposed manager is needed:

```bash
java -jar lspatch.jar -m app/build/outputs/apk/release/app-release-unsigned.apk -o patched -f target.apk
```

Install the patched target app, open FG Cam once to grant storage access and choose media, then open the target app's camera.

> Note: in LSPatch the framework runs inside the patched app only, and Android 11+ blocks apps from reading `DCIM/Camera1` without storage permission. The module therefore redirects to the target app's private directory: `/sdcard/Android/data/<target package>/files/Camera1/`. FG Cam can deliver the media there for you:
>
> 1. Open FG Cam, pick your replacement video and photo (they are saved to `DCIM/Camera1`).
> 2. Tap **Copy media to another app's private folder**, scroll and choose the patched app.
> 3. FG Cam grants the selected app read access to `virtual.mp4` and `1000.bmp` through its read-only provider and opens the app; the FG Cam module inside the app copies them into its private `Camera1` folder and shows a confirmation toast.
>
> You can also copy manually with adb: `adb push virtual.mp4 /sdcard/Android/data/<target package>/files/Camera1/`.

## Choosing the replacement media

FG Cam's configuration screen has two buttons:

- **Select replacement video** — pick a video; it is copied to `/sdcard/DCIM/Camera1/virtual.mp4`.
- **Select replacement photo** — pick an image; it is copied to `/sdcard/DCIM/Camera1/1000.bmp` (any image format is fine, the module decodes it with `BitmapFactory`).

Both copy operations are atomic (temporary file then rename), reject empty files, run off the UI thread, and show the current file name and size.

The module logs the resolution the target app requests via toast messages and Xposed logs; see the FAQ for matching resolutions. Toasts follow the system language (English by default, Chinese when the device is set to Chinese) and each informational toast is shown once per app process so it does not spam. You can disable toasts with `no_toast.jpg`.

For apps patched with LSPatch (no root/Xposed manager), use **Copy media to another app's private folder** described above to push the selected media into the target app's private `Camera1` directory.

## Manual configuration

Besides the app switches, all settings are plain marker files in `/sdcard/DCIM/Camera1/` (checked live, no reboot):

| File | Effect |
| --- | --- |
| `virtual.mp4` | The replacement video. Required; resolution should match the resolution reported by the module's toast/log. |
| `1000.bmp` | The replacement photo. Optional; matches the photo resolution reported by the module. |
| `preview_image.jpg` | Show the replacement photo (`1000.bmp`) in the camera preview instead of playing `virtual.mp4`. |
| `no-silent.jpg` | Play the video's audio (by default the replacement is silent). |
| `private_dir.jpg` | Force every app to use its private directory `Android/data/<package>/files/Camera1/` (for per-app videos). |
| `no_toast.jpg` | Disable module toast messages. |
| `no_intent_mock.jpg` | Disable the `ACTION_IMAGE_CAPTURE` intent camera mock (let the system camera open normally). |
| `mirror_front.jpg` | Mirror injected photos/YUV, image preview and (GL) video preview when the front camera is active. |
| `preview_crop.jpg` | Centre-crop preview video to fill the surface instead of letterboxing (uses the GL renderer). |
| `disable.jpg` | Temporarily disable the module. |
| `force_show.jpg` | Always show the directory-redirection message (shown once per app by default). |
| `has_shown` | Internal marker written by the module into the private directory after the redirection toast is shown. |

`Camera1` files in a private directory only apply to that single app. If `private_dir.jpg` is not present, the module uses `/sdcard/DCIM/Camera1/` when the target app can read it and silently redirects to the private directory otherwise.

## Building from source

Requirements: JDK 17, Android SDK with platform 37.2 and build-tools 37.0.0 (point `local.properties`/`ANDROID_HOME` at it).

```bash
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk
./gradlew :app:assembleDebug          # module APK for testing
./gradlew :app:assembleRelease        # R8-minified, unsigned release APK
./gradlew :app:lintDebug              # lint must report no errors
./gradlew :app:testDebugUnitTest      # unit tests
```

Release output: `app/build/outputs/apk/release/app-release-unsigned.apk`. Sign it with your own key before installing; do not trust prebuilt APKs from third parties.

## Security & privacy

FG Cam is an Xposed module: when enabled it runs **inside the process of the apps you scope it to** and hooks their camera APIs. That is powerful and requires trust. Please keep the following in mind:

- **No network access**: the app declares no `INTERNET` permission and performs no telemetry, analytics or auto-updates. It does not collect or transmit any data.
- **No data export**: app data is excluded from cloud backup and device-to-device transfer (`data_extraction_rules.xml`, `backup_rules.xml`).
- **Read-only, path-safe provider**: `com.fgcam.files` serves files only from `DCIM/Camera1`, only for plain file names (no path separators, `.`/`..`, null bytes, or names longer than 128 characters), only in read mode, and only while the FG Cam app itself holds storage permission. It refuses writes.
- **Least privilege**: the only sensitive permission is storage access, needed to read/write media and marker files. `requestLegacyExternalStorage` is limited to older Android versions. On Android 11+ FG Cam uses the system All-Files-Access screen.
- **R8 minified release**: the release build is minified and resource-shrunk, with explicit keep rules for the Xposed entry point (`com.fgcam.HookMain`), the provider and `VideoToFrames`.
- **Only install modules from sources you trust** and verify the APK signature/checksum. Xposed/LSPosed/Vector/LSPatch modify app behavior at runtime; a malicious module could do anything the target app can do. Never grant All-Files access or Xposed scope to apps you do not trust.
- **No security bypass**: FG Cam is not a root exploit, does not bypass Android permissions or DRM, and does not work on apps with hardware-backed camera attestation or anti-hook protections.
- **Report a vulnerability** privately as described in [SECURITY.md](./SECURITY.md).

## Verified testing

- **Unrooted Android 17 phone (LSPatch)**: module embedded with `lspatch.jar`, legacy module loaded; Camera1/Camera2 preview replacement and photo capture verified, including the preview-image switch and pushing media/settings into the app's private folder.
- **Rooted Android 15 phone (Vector)**: module enabled and scoped; Camera1/Camera2 preview and photo capture verified, including still capture on a CameraX-based camera app.
- Build checks: `assembleDebug`, `assembleRelease` (R8), `lintDebug` (0 errors), `testDebugUnitTest` all pass.

## Limitations

- Apps using surface-only camera pipelines, vendor-specific camera HALs, hardware attestation or anti-hook checks may not be hookable.
- Camera2 support is best-effort and app-dependent; Camera1 preview and photo hooks are the most thoroughly verified paths.
- Video/photo resolution must match what the target app requests (the module reports it in a toast and in Xposed logs). Use video editing software to scale/crop accordingly.
- Front camera replacement usually needs the video flipped horizontally and rotated 90°; judge per app.
- A black screen usually means the target app could not be hooked or `virtual.mp4` is not in the directory the module is using (check for a duplicated path like `DCIM/Camera1/Camera1/virtual.mp4`).

## Credits

- Original project: [android_virtual_cam](https://github.com/w2016561536/android_virtual_cam) by w2016561536 (MIT)
- Hook method reference: [wangwei1237/CameraHook](https://github.com/wangwei1237/CameraHook)
- H.264 hardware decode: [zhantong/Android-VideoToImages](https://github.com/zhantong/Android-VideoToImages)
- JPEG-YUV conversion: [blog reference](https://blog.csdn.net/jacke121/article/details/73888732)

## License

MIT — see [LICENSE](./LICENSE). The original copyright notice is retained.
