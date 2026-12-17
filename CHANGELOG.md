# Changelog

## 1.3
- Intent camera mock (FHE Layer 1): intercept `ACTION_IMAGE_CAPTURE` and deliver `1000.bmp` (EXTRA_OUTPUT or thumbnail); spoof `Intent.resolveActivity`; opt out with `no_intent_mock.jpg`
- Shadow ImageReader/ImageWriter fallback (FHE Layer 2) when the real JPEG buffer is too small for any JPEG quality
- Per-app media/marker overrides inside `Android/data/<pkg>/files/Camera1/` (pushed together with the Copy media button)
- UI: media resolution next to size, Remove selected video and photo button, switches auto-sync to the last chosen app
- Reduced logcat noise (injection logs once per size/format)
- GitHub Actions CI: build + lint + unit tests; renderer unit tests
- README/Chinese READMEs updated

## 1.2
- Preview source switch: show replacement photo (`preview_image.jpg`) or video in the camera preview (EGL renderer for SurfaceView/TextureView/Camera1 callbacks)
- FHE-style in-place ImageReader buffer injection for Camera2/CameraX still capture (adaptive JPEG quality, 8-byte trailer); keep real HAL reader streams in session/requests
- Marker switches synced to target app private folder through the push flow

## 1.1
- Localized, de-spammed toasts (English/Chinese, once per process)
- Fixed media path resolution for private/provider modes; lazy context init
- Copy media to another app's private folder (URI grants + intent/broadcast push)

## 1.0
- Renamed from VCAM to FG Cam (`com.fgcam`), modernized to SDK 37 / minSdk 24, signed release, R8, lint clean
- Media pickers, security hardening, LSPatch/Vector verification
