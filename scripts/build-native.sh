#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
root="$PWD"
source native/freerdp.lock
abi="${1:-arm64-v8a}"
case "$abi" in arm64-v8a|x86_64) ;; *) echo "Unsupported ABI" >&2; exit 1;; esac
module="${2:-app}"
case "$module" in app) lab=OFF; suffix=;; lab) lab=ON; suffix=-lab;; *) exit 1;; esac
sdk="${ANDROID_HOME:?Set ANDROID_HOME to Android SDK}"
ndk="$sdk/ndk/$NDK_VERSION"
cmake="$sdk/cmake/$CMAKE_VERSION/bin/cmake"
test -x "$cmake"
test -f "$ndk/build/cmake/android.toolchain.cmake"
export PATH="$sdk/cmake/$CMAKE_VERSION/bin:$PATH"
work="$root/build/native/$abi$suffix"
src="$work/source"
out="$root/$module/build/generated/rdpNative/jniLibs/$abi"
licenses="$root/$module/build/generated/rdpNative/assets/licenses"
mkdir -p "$work"
# Start fresh to avoid reusing unreviewed source or stale shared objects.
rm -rf "$src" "$work/superbuild" "$work/bridge" "$out" "$licenses"
mkdir -p "$src" "$out" "$licenses"
git -C "$src" init -q
git -C "$src" remote add origin https://github.com/FreeRDP/FreeRDP.git
git -C "$src" fetch --depth 1 origin "refs/tags/$FREERDP_TAG:refs/tags/$FREERDP_TAG"
test "$(git -C "$src" rev-parse "refs/tags/$FREERDP_TAG")" = "$FREERDP_TAG_OBJECT"
git -C "$src" checkout --detach "$FREERDP_COMMIT"
test "$(git -C "$src" rev-parse HEAD)" = "$FREERDP_COMMIT"
test "$(git -C "$src" rev-parse "refs/tags/$FREERDP_TAG^{commit}")" = "$FREERDP_COMMIT"
if [[ "$lab" == ON ]]; then
  python3 "$root/scripts/patch-freerdp-lab.py" "$src"
  git -C "$src" diff --check
  git -C "$src" diff > "$work/freerdp-lab.patch"
  cp "$work/freerdp-lab.patch" "$licenses/"
fi
# Use upstream Android superbuild: its selected external dependencies use URL_HASH.
super="$src/client/Android/Studio/freeRDPCore/src/main/cpp"
prefix="$src/client/Android/Studio/freeRDPCore/src/main/jniLibs/$abi"
common=(-G Ninja "-DCMAKE_TOOLCHAIN_FILE=$ndk/build/cmake/android.toolchain.cmake"
  "-DANDROID_ABI=$abi" -DANDROID_PLATFORM=android-29 -DANDROID_STL=c++_shared
  -DCMAKE_BUILD_TYPE=Release -DCMAKE_INSTALL_LIBDIR=lib)
"$cmake" -S "$super" -B "$work/superbuild" "${common[@]}" \
  -DWITH_OPENSSL=ON -DWITH_FFMPEG=OFF -DWITH_OPENH264=OFF -DWITH_OPUS=OFF \
  -DWITH_WEBP=OFF -DWITH_JPEG=OFF -DWITH_PNG=OFF -DWITH_CJSON=OFF -DWITH_MEDIACODEC=OFF
"$cmake" --build "$work/superbuild" --target freerdp --parallel 2
"$cmake" -S "$root/native" -B "$work/bridge" "${common[@]}" "-DFREERDP_PREFIX=$prefix" "-DDROIDJUMP_LAB=$lab"
"$cmake" --build "$work/bridge" --parallel 2
# Shared libraries are produced from source, never downloaded as opaque APK/so.
for lib in "$prefix"/lib/*.so; do
  test -f "$lib"
  cp -L "$lib" "$out/"
done
cp "$work/bridge/libdroidjump_rdp.so" "$out/"
case "$abi" in arm64-v8a) triple=aarch64-linux-android;; x86_64) triple=x86_64-linux-android;; esac
cp "$ndk/toolchains/llvm/prebuilt/linux-x86_64/sysroot/usr/lib/$triple/libc++_shared.so" "$out/"
cp "$src/LICENSE" "$licenses/FreeRDP.txt"
cp "$src/winpr/libwinpr/sysinfo/cpufeatures/NOTICE" "$licenses/WinPR-cpufeatures-NOTICE.txt"
cp "$super/external/openssl/LICENSE.txt" "$licenses/OpenSSL.txt"
# Preserve every upstream uriparser license option and contributor list.
cp "$super/external/uriparser/COPYING.BSD-3-Clause" "$licenses/uriparser.txt"
cp "$super/external/uriparser/COPYING.Apache-2.0" "$licenses/uriparser-Apache-2.0.txt"
cp "$super/external/uriparser/COPYING.LGPL-2.1" "$licenses/uriparser-LGPL-2.1.txt"
cp "$super/external/uriparser/AUTHORS" "$licenses/uriparser-AUTHORS.txt"
cp "$root/native/freerdp.lock" "$licenses/native-provenance.txt"
cp "$src/cmake/DepVersions.cmake" "$licenses/upstream-dependency-versions.txt"
(cd "$out" && sha256sum *.so) > "$work/libraries.sha256"
echo "Native binaries staged for $abi; no network session tested."
