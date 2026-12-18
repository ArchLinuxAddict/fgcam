# Changelog

## 1.5.0
- GL video preview renderer (MediaPlayer -> SurfaceTexture -> OpenGL ES): centre-crop "fill" mode for camera previews (`preview_crop.jpg`) and front-camera video mirror when `mirror_front.jpg` is active; falls back to the regular MediaPlayer path otherwise
- In-app preview screen now uses the same GL renderer and reflects the crop-to-fill setting
- Per-app media profiles: per-app settings can pick a dedicated video and/or photo for a single app (stored as `profile/<package>/<video|photo>` in the read-only provider and pushed with the chosen app's URI grants); clearing private overrides also removes the local per-app profiles
- Release automation: `scripts/release.sh` builds, signs, tags and publishes a GitHub release with the APK + SHA-256
- Help dialog copy command now uses the installed version automatically
- New unit tests for GL quad geometry and profile package validation

## 1.4
- Modern Material 3-style UI rework: card layout, setup status checklist, media cards with thumbnails, segmented Video/Photo preview control, settings rows with subtitles, icon buttons, version label, dark/dynamic-friendly palette
- In-app full-screen media preview (video loop / image viewer) when tapping a media thumbnail
- Per-app settings dialog: choose an app, see its private path, sync media & settings, or clear its private overrides (broadcast + module support)
- Backup / restore configuration as a `.zip` via the system file picker (media + markers, whitelist-only import)
- Help & LSPatch guide dialog with copyable patch command; Diagnostics dialog with paths, markers, mode, last target and copyable logcat command
- Aspect-ratio hint when the selected video aspect is unusual
- Front-camera mirror option (`mirror_front.jpg`): mirrors injected photos/YUV and image preview via detected camera facing (video preview is not mirrored)
- Repo polish: CONTRIBUTING, issue/PR templates, Dependabot config

## 1.3
- Intent camera mock: intercept `ACTION_IMAGE_CAPTURE` and deliver `1000.bmp` (EXTRA_OUTPUT or thumbnail); spoof `Intent.resolveActivity`; opt out with `no_intent_mock.jpg`
- Shadow ImageReader/ImageWriter fallback when the real JPEG buffer is too small for any JPEG quality
- Per-app media/marker overrides inside `Android/data/<pkg>/files/Camera1/` (pushed together with the Copy media button)
- UI: media resolution next to size, Remove selected video and photo button, switches auto-sync to the last chosen app
- Reduced logcat noise (injection logs once per size/format)
- GitHub Actions CI: build + lint + unit tests; renderer unit tests
- README/Chinese READMEs updated

## 1.2
- Preview source switch: show replacement photo (`preview_image.jpg`) or video in the camera preview (EGL renderer for SurfaceView/TextureView/Camera1 callbacks)
- In-place ImageReader buffer injection for Camera2/CameraX still capture (adaptive JPEG quality, 8-byte trailer); keep real HAL reader streams in session/requests
- Marker switches synced to target app private folder through the push flow

## 1.1
- Localized, de-spammed toasts (English/Chinese, once per process)
- Fixed media path resolution for private/provider modes; lazy context init
- Copy media to another app's private folder (URI grants + intent/broadcast push)

## 1.0
- Renamed from VCAM to FG Cam (`com.fgcam`), modernized to SDK 37 / minSdk 24, signed release, R8, lint clean
- Media pickers, security hardening, LSPatch/Vector verification
