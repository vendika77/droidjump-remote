#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
sdk="${ANDROID_HOME:?}"
sdkmanager="$sdk/cmdline-tools/latest/bin/sdkmanager"
avdmanager="$sdk/cmdline-tools/latest/bin/avdmanager"
emu="$sdk/emulator/emulator"
adb="$sdk/platform-tools/adb"
module="${RDP_MODULE:-app}"
case "$module" in app|lab) ;; *) exit 2;; esac
out=build/runtime-evidence
mkdir -p "$out"
test -c /dev/kvm
# Ubuntu 24.04 runner may not include the emulator host runtime libraries.
sudo apt-get update
sudo apt-get install -y --no-install-recommends libpulse0 libasound2t64 libgl1 libegl1 libnss3 libxkbcommon0 libxcb-cursor0
# Dedicated ephemeral GitHub-hosted runner; grant only the current CI user.
sudo chown "$(id -u):$(id -g)" /dev/kvm
sudo chmod u+rw /dev/kvm
image="system-images;android-35;google_apis;x86_64"
"$sdkmanager" --sdk_root="$sdk" "emulator" "platform-tools" "$image"
# The launcher supplies bundled library search paths; standalone ldd is diagnostic only.
ldd "$sdk/emulator/qemu/linux-x86_64/qemu-system-x86_64" > "$out/emulator-host-libraries.txt" 2>&1 || true
"$emu" -version 2>&1 | tee "$out/emulator-version.txt"
"$emu" -accel-check | tee "$out/acceleration.txt"
# Both tools must share an explicit Android user and AVD home.
export ANDROID_USER_HOME="${RUNNER_TEMP:?}/droidjump-android-user"
export ANDROID_AVD_HOME="$ANDROID_USER_HOME/avd"
mkdir -p "$ANDROID_AVD_HOME"
printf 'no\n' | "$avdmanager" create avd --force --name droidjump-ci --package "$image" \
  --path "$ANDROID_AVD_HOME/droidjump-ci.avd" --device pixel_2
test -f "$ANDROID_AVD_HOME/droidjump-ci.avd/config.ini"
# Some cmdline-tools versions create the index under a different Android home.
# Use the validated absolute AVD directory for the launcher's index.
printf 'avd.ini.encoding=UTF-8\npath=%s\ntarget=android-35\n' \
  "$ANDROID_AVD_HOME/droidjump-ci.avd" > "$ANDROID_AVD_HOME/droidjump-ci.ini"
"$emu" -list-avds | tee "$out/avds.txt"
grep -qx droidjump-ci "$out/avds.txt"
"$adb" start-server
"$emu" -avd droidjump-ci -port 5554 -no-window -no-audio -no-boot-anim \
  -no-snapshot -gpu swiftshader_indirect -accel on -camera-back none -camera-front none \
  > "$out/emulator.log" 2>&1 &
pid=$!
cleanup() {
  status=$?
  timeout 15 "$adb" -s emulator-5554 logcat -d -s DroidJumpNative AndroidRuntime linker \
    > "$out/native-logcat.txt" 2>&1 || true
  if [[ "$status" != 0 ]]; then
    tail -100 "$out/emulator.log" >&2 || true
    cat "$out/native-logcat.txt" >&2 || true
  fi
  timeout 10 "$adb" -s emulator-5554 emu kill >/dev/null 2>&1 || true
  kill "$pid" 2>/dev/null || true
}
trap cleanup EXIT
booted=false
for i in $(seq 1 60); do
  kill -0 "$pid"
  if [[ "$(timeout 10 "$adb" -s emulator-5554 shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)" == 1 ]]; then
    booted=true; break
  fi
  sleep 5
done
[[ "$booted" == true ]]
"$adb" -s emulator-5554 shell input keyevent 82
bash scripts/test-android-runtime.sh emulator-5554 x86_64 \
  "$module/build/outputs/apk/debug/$module-debug.apk" \
  "$module/build/outputs/apk/androidTest/debug/$module-debug-androidTest.apk" "$out" "$module"
