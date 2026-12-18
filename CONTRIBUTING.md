# Contributing

Thanks for considering a contribution to FG Cam.

## Reporting issues

Use the issue templates. Please include:

- FG Cam version (Settings > Diagnostics in the app, or the APK file name)
- Android version and framework (LSPosed, Vector, LSPatch)
- The exact steps to reproduce and expected/actual behaviour
- Relevant log lines: `adb logcat -s VectorLegacyBridge` (filter for `【FG CAM】`)

Do **not** name specific third-party apps, companies or people in issues, pull requests, commits, docs or release notes. Describe the target generically (for example "a Camera2-based document scanner" or "a CameraX-based camera app"). This keeps the project neutral and avoids trademark or policy issues.

Never include personal data, real captured photos/videos, or device identifiers in reports.

## Development

Requirements: JDK 17, Android SDK with `platforms;android-37.2` and `build-tools;37.0.0`.

```bash
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk
./gradlew :app:assembleDebug :app:lintDebug :app:testDebugUnitTest
```

- Keep `lintDebug` at zero errors.
- Add unit tests for pure helpers.
- Release builds are signed locally through `~/.fgcam/keystore.properties`; never commit keys or passwords.
- Publishing: `scripts/release.sh <notes.md>` builds, runs lint/tests, pushes the commit/tag and creates the GitHub release with the signed APK and SHA-256.
- Write commit messages that describe the change without naming third-party apps.

## Pull requests

- Keep changes focused; one feature/fix per PR.
- Update `README.md`, `README_zh.md`, `README_tc.md` and `CHANGELOG.md` when behaviour or markers change.
- By contributing you agree your changes are licensed under the project's MIT license.
