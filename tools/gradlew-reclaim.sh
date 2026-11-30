#!/usr/bin/env bash
# Runs Gradle with safe host JVM bounds and automatically reclaims Gradle + Kotlin daemon RAM on exit.
# Usage: ./tools/gradlew-reclaim.sh :kettu-kit:test :app:assembleDebug
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
RECLAIM_SCRIPT="$ROOT_DIR/tools/reclaim-build-mem.sh"

export ANDROID_HOME="${ANDROID_HOME:-/opt/android-sdk}"

cleanup() {
  local status=$?
  "$RECLAIM_SCRIPT" || true
  exit "$status"
}
trap cleanup EXIT INT TERM

cd "$ROOT_DIR"
./gradlew \
  --max-workers=2 \
  -Dorg.gradle.jvmargs="-Xmx2048m -Dfile.encoding=UTF-8" \
  -Pkotlin.daemon.jvmargs="-Xmx3072m" \
  "$@"
