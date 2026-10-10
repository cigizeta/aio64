#!/usr/bin/env bash
# Starts the Android emulator without Android Studio (which costs too much
# RAM next to the emulator) and returns only once Android has booted, so it
# can be chained: bin/emulate.sh && ./gradlew :androidApp:installDebug
#
# Usage: bin/emulate.sh [AVD] [emulator options...]
# Stop the emulator by closing its window, or: adb -s emulator-5554 emu kill
set -euo pipefail

repo_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
sdk="$(cygpath -u "${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/AppData/Local/Android/Sdk}}")"
emulator="$sdk/emulator/emulator"
adb="$sdk/platform-tools/adb"
port=5554
serial="emulator-$port"
log="$repo_root/build/emulator.log"
timeout=180

if [[ ! -e "$emulator.exe" || ! -e "$adb.exe" ]]; then
  echo "Android SDK not found in $sdk (set ANDROID_HOME)." >&2
  exit 1
fi

# -list-avds may also print "INFO | ..." lines; AVD names never contain "|".
mapfile -t avds < <("$emulator" -list-avds | tr -d '\r' | grep -v '|' || true)

print_avds() {
  echo "Available AVDs:" >&2
  printf '  %s\n' "${avds[@]}" >&2
}

if [[ $# -gt 0 && "$1" != -* ]]; then
  avd="$1"
  shift
  if ! printf '%s\n' "${avds[@]}" | grep -qxF "$avd"; then
    echo "No AVD named $avd." >&2
    print_avds
    exit 1
  fi
elif [[ ${#avds[@]} -eq 1 ]]; then
  avd="${avds[0]}"
else
  echo "Name the AVD to start." >&2
  print_avds
  exit 1
fi

# Windows tools end their lines with CR.
if "$adb" devices | tr -d '\r' | grep -q '^emulator-[0-9]*[[:space:]]*device$'; then
  echo "An emulator is already running."
  exit 0
fi

mkdir -p "$(dirname "$log")"
"$emulator" -avd "$avd" -port "$port" "$@" >"$log" 2>&1 &
pid=$!
echo "Starting $avd as $serial (log: build/emulator.log)..."

fail() {
  echo "$1" >&2
  tail -n 20 "$log" >&2
  exit 1
}

deadline=$((SECONDS + timeout))
until [[ "$("$adb" -s "$serial" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" == 1 ]]; do
  kill -0 "$pid" 2>/dev/null || fail "The emulator exited before booting."
  ((SECONDS < deadline)) || fail "The emulator did not boot within ${timeout}s."
  sleep 2
done

echo "$serial ready."
