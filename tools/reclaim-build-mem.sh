#!/usr/bin/env bash
# Reclaims host RAM held by resident Gradle and Kotlin compiler daemons after Android builds.
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
CURRENT_USER="$(id -un)"

read_mem_line() {
  LC_ALL=C free -h | awk '/^Mem:/ {printf "used=%s free=%s avail=%s", $3, $4, $7}'
}

BEFORE="$(read_mem_line)"

# 1. Gracefully stop all Gradle daemons via the project wrapper if present.
if [[ -x "$ROOT_DIR/gradlew" ]]; then
  "$ROOT_DIR/gradlew" --stop >/dev/null 2>&1 || true
fi

# 2. Stop any lingering KotlinCompileDaemon / GradleDaemon JVMs owned by the current user.
find_daemon_pids() {
  ps -u "$CURRENT_USER" -o pid=,args= | awk '
    /org\.jetbrains\.kotlin\.daemon\.KotlinCompileDaemon/ ||
    /org\.gradle\.launcher\.daemon\.bootstrap\.GradleDaemon/ {
      print $1
    }
  '
}

PIDS="$(find_daemon_pids)"
if [[ -n "$PIDS" ]]; then
  # shellcheck disable=SC2086
  kill -TERM $PIDS 2>/dev/null || true
  for _ in 1 2 3 4 5 6; do
    sleep 0.5
    REMAINING="$(find_daemon_pids)"
    [[ -z "$REMAINING" ]] && break
  done
  REMAINING="$(find_daemon_pids)"
  if [[ -n "$REMAINING" ]]; then
    # shellcheck disable=SC2086
    kill -KILL $REMAINING 2>/dev/null || true
    sleep 0.3
  fi
fi

AFTER="$(read_mem_line)"
echo "[reclaim-build-mem] Before: $BEFORE"
echo "[reclaim-build-mem] After : $AFTER"
