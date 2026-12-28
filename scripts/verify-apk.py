"""Verify actual ELF architecture, native linkage and absence of INTERNET permission."""
import pathlib
import re
import subprocess
import sys
import tempfile
import zipfile

apk, abi, readelf, aapt = sys.argv[1:5]
module = sys.argv[5] if len(sys.argv) == 6 else "app"
assert module in ("app", "lab")
machine = {"arm64-v8a": "AArch64", "x86_64": "Advanced Micro Devices X86-64"}[abi]
system = {"libc.so", "libm.so", "libdl.so", "liblog.so", "libandroid.so",
          "libz.so", "libjnigraphics.so", "libOpenSLES.so", "libaaudio.so",
          "libmediandk.so", "libatomic.so", "libstdc++.so", "libcamera2ndk.so",
          "libEGL.so", "libGLESv2.so", "libvulkan.so", "libnativewindow.so"}
def command(*args):
    return subprocess.check_output(args, text=True)
with zipfile.ZipFile(apk) as z, tempfile.TemporaryDirectory() as temp:
    entries = [n for n in z.namelist() if n.startswith("lib/") and n.endswith(".so")]
    assert entries and all(n.startswith(f"lib/{abi}/") for n in entries), entries
    names = {pathlib.PurePosixPath(n).name for n in entries}
    assert {"libdroidjump_rdp.so", "libfreerdp3.so", "libwinpr3.so", "libssl.so", "libcrypto.so"} <= names, names
    for name in entries:
        p = pathlib.Path(temp) / pathlib.PurePosixPath(name).name
        p.write_bytes(z.read(name))
        header = command(readelf, "-h", str(p))
        assert re.search(r"Machine:\s+" + re.escape(machine), header), name
        dynamic = command(readelf, "-d", str(p))
        needed = set(re.findall(r"Shared library: \[([^]]+)\]", dynamic))
        assert needed <= names | system, (name, needed - names - system)
        if p.name == "libdroidjump_rdp.so":
            assert "libfreerdp3.so" in needed, needed
            symbols = command(readelf, "--dyn-syms", "--wide", str(p))
            for symbol in ("nativeProbe", "nativeVerifyCertificateOffline"):
                assert "Java_io_github_vendika77_droidjump_NativeRdp_" + symbol in symbols, symbol
            for symbol in ("reserve", "stop", "run"):
                assert ("Java_io_github_vendika77_droidjump_LabSession_" + symbol in symbols) == (module == "lab"), symbol
    for license in ("FreeRDP.txt", "OpenSSL.txt", "uriparser.txt", "native-provenance.txt"):
        assert f"assets/licenses/{license}" in z.namelist(), license
    assert not any(n.startswith("assets/tls/") or n.endswith("root.pem") or n.endswith("fixture.p12.b64") for n in z.namelist()), "Test trust fixture packaged"
    assert ("assets/licenses/freerdp-lab.patch" in z.namelist()) == (module == "lab")
permissions = command(aapt, "dump", "permissions", apk)
assert ("android.permission.INTERNET" in permissions) == (module == "lab"), permissions
print(f"Verified {len(names)} {abi} ELF libraries, JNI symbols, dependencies and {module} manifest policy.")
