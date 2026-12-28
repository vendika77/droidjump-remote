#!/usr/bin/env bash
# Requires a deliberately selected authorized Android test device and matching APKs.
set -euo pipefail
cd "$(dirname "$0")/.."
serial="${1:?Usage: bash scripts/test-android-runtime.sh SERIAL ABI APP_APK TEST_APK EVIDENCE_DIR}"
abi="${2:?ABI required}"
app="${3:?App APK required}"
testapk="${4:?Test APK required}"
out="${5:?Evidence directory required}"
module="${6:-app}"
case "$module" in
  app) cls=NativeRdpTest; pkg=io.github.vendika77.droidjump.test;;
  lab) cls=LabSessionTest; pkg=io.github.vendika77.droidjump.lab.test;;
  *) exit 2;;
esac
case "$abi" in arm64-v8a|x86_64) ;; *) exit 2;; esac
adb_bin="${ANDROID_HOME:?Set ANDROID_HOME}/platform-tools/adb"
test -x "$adb_bin"
test -f "$app"; test -f "$testapk"
mkdir -p "$out"
adb=("$adb_bin" -s "$serial")
timeout 30 "${adb[@]}" wait-for-device
device_abi="$(timeout 15 "${adb[@]}" shell getprop ro.product.cpu.abi | tr -d '\r')"
api="$(timeout 15 "${adb[@]}" shell getprop ro.build.version.sdk | tr -d '\r')"
[[ "$device_abi" == "$abi" && "$api" =~ ^[0-9]+$ && "$api" -ge 29 ]]
{
  printf 'ABI=%s\nAPI=%s\n' "$device_abi" "$api"
  sha256sum "$app" "$testapk"
} | tee "$out/device-and-apk.txt"
timeout 120 "${adb[@]}" install -r "$app" | tee "$out/install-app.txt"
grep -qx Success "$out/install-app.txt"
timeout 120 "${adb[@]}" install -r -t "$testapk" | tee "$out/install-test.txt"
grep -qx Success "$out/install-test.txt"
timeout 180 "${adb[@]}" shell am instrument -w -r \
  -e class "io.github.vendika77.droidjump.$cls" \
  "$pkg/androidx.test.runner.AndroidJUnitRunner" \
  | tee "$out/instrumentation.txt"
python3 scripts/verify-runtime-result.py "$out/instrumentation.txt" "$module" | tee "$out/result.txt"
