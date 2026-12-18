#!/usr/bin/env bash
# Build, sign, tag and publish a GitHub release for FG Cam.
# Usage: scripts/release.sh <release-notes.md> [version]
# The version defaults to the versionName in app/build.gradle.
set -euo pipefail
cd "$(dirname "$0")/.."

if [ $# -lt 1 ]; then
  echo "Usage: $0 <release-notes.md>" >&2
  exit 1
fi
NOTES="$1"
if [ ! -f "$NOTES" ]; then
  echo "Notes file not found: $NOTES" >&2
  exit 1
fi

VERSION_NAME="${2:-$(grep -oE 'versionName[[:space:]]*=[[:space:]]*"[^"]+"' app/build.gradle | head -n1 | sed -E 's/.*"([^"]+)"/\1/')}"
if [ -z "$VERSION_NAME" ]; then
  echo "Could not determine versionName" >&2
  exit 1
fi
TAG="v$VERSION_NAME"
export JAVA_HOME="${JAVA_HOME:-/usr/lib/jvm/java-17-openjdk}"

echo "==> Building FG Cam $VERSION_NAME"
./gradlew :app:assembleRelease :app:lintDebug :app:testDebugUnitTest

APK="app/build/outputs/apk/release/app-release.apk"
OUT_DIR="$(mktemp -d)"
ASSET_NAME="FGCam-$VERSION_NAME.apk"
cp "$APK" "$OUT_DIR/$ASSET_NAME"
(cd "$OUT_DIR" && sha256sum "$ASSET_NAME" > "$ASSET_NAME.sha256")
SHA="$(cut -d' ' -f1 "$OUT_DIR/$ASSET_NAME.sha256")"
echo "==> SHA-256: $SHA"

if ! git diff --quiet || ! git diff --cached --quiet; then
  echo "Working tree is not clean; commit your changes first." >&2
  exit 1
fi
git push origin HEAD

if ! git rev-parse -q --verify "refs/tags/$TAG" >/dev/null; then
  git tag -a "$TAG" -m "FG Cam $VERSION_NAME"
  git push origin "$TAG"
fi

REPO="${REPO:-$(gh repo view --json nameWithOwner -q .nameWithOwner)}"
if gh release view "$TAG" -R "$REPO" >/dev/null 2>&1; then
  gh release upload "$TAG" "$OUT_DIR/$ASSET_NAME" "$OUT_DIR/$ASSET_NAME.sha256" -R "$REPO" --clobber
else
  gh release create "$TAG" "$OUT_DIR/$ASSET_NAME" "$OUT_DIR/$ASSET_NAME.sha256" -R "$REPO" \
    --title "FG Cam $VERSION_NAME" --notes-file "$NOTES" --latest
fi
echo "==> Released $TAG ($REPO)"
