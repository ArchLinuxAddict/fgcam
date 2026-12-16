# Security Policy

## Reporting a vulnerability

Please do **not** open a public issue for security problems. Report them privately via GitHub's
[private vulnerability reporting](https://docs.github.com/en/code-security/security-advisories/guidance-on-reporting-and-writing-information-about-vulnerabilities/privately-reporting-a-vulnerability)
on this repository (Security → Report a vulnerability), or contact the maintainer listed on the repository profile.

Include:

- a description of the issue and its impact,
- steps to reproduce (Android version, framework: LSPosed/Vector/LSPatch, target app),
- the affected FG Cam version or commit.

You should receive an acknowledgement within a few days.

## Scope

FG Cam is an Xposed module. When enabled for an app it runs inside that app's process and hooks
camera APIs. Relevant in-scope security properties are:

- **No network access**: the app declares no `INTERNET` permission and performs no telemetry.
- **No backup/transfer of app data**: excluded via `data_extraction_rules.xml` and `backup_rules.xml`.
- **Read-only content provider** (`com.fgcam.files`): serves only plain file names inside
  `/sdcard/DCIM/Camera1`, read-only, only while the FG Cam app itself holds storage permission,
  and rejects path separators, `.`/`..`, null bytes and overlong names. URI access to the
  selected files is granted explicitly (`grantUriPermission`) to the app the user chooses in
  "Copy media to another app's private folder".
- **Media push receiver**: the module registers an exported broadcast receiver for
  `com.fgcam.action.PUSH_MEDIA` inside the hooked app; it only copies content URIs that the
  receiving app has already been granted read access to into that app's own private
  `Android/data/<pkg>/files/Camera1/` directory.
- **Release hardening**: R8 minification + resource shrinking with explicit keep rules for the
  Xposed entry point, the provider and `VideoToFrames`.

Out of scope: apps that cannot be hooked, anti-hook protections, DRM/attestation bypass,
issues that require installing a maliciously modified build, and "ability to replace camera
input" itself (that is the intended feature).

## Using FG Cam safely

- Only install APKs built from this repository (or signed builds whose signature/checksum you verified).
- Only enable the module for apps and devices you own or are authorized to test.
- Never grant All-Files access or Xposed scope to modules from untrusted sources.
- Use only for lawful purposes — see the disclaimer in the README.
