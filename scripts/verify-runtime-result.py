"""Strictly require the named instrumented tests to complete successfully."""
from collections import Counter
from pathlib import Path
import re
import sys

expected = {
    "localNativeContextAndClosedCertificatePolicy",
    "rejectsMalformedAndUnboundOfflineCallbacks",
    "platformTrustRejectsSyntheticCaAndTestTrustAccepts",
    "appHasNoInternetPermission",
}
module = sys.argv[2] if len(sys.argv) == 3 else "app"
assert module in ("app", "lab")
class_name = "NativeRdpTest"
if module == "lab":
    class_name = "LabSessionTest"
    expected = {"rejectsUntrustedCertificateBeforeCredSsp", "rejectsTlsOnlyDowngrade",
                "cancelsAndReleasesSingleAttempt", "timeoutWhileNegotiationStalls", "authorizationRequired"}
text = Path(sys.argv[1]).read_text()
starts, passed = Counter(), Counter()
bundle = {}
for line in text.splitlines():
    if line.startswith("INSTRUMENTATION_STATUS: "):
        key, sep, value = line.removeprefix("INSTRUMENTATION_STATUS: ").partition("=")
        if sep:
            bundle[key] = value
    if line.startswith("INSTRUMENTATION_STATUS_CODE: "):
        code = int(line.split(": ", 1)[1])
        assert code in (0, 1), (code, bundle)
        assert bundle.get("class") == "io.github.vendika77.droidjump." + class_name, bundle
        name = bundle.get("test")
        assert name in expected, bundle
        if code == 1:
            starts[name] += 1
        else:
            passed[name] += 1
        bundle = {}
assert starts == passed == Counter({name: 1 for name in expected}), (starts, passed)
assert re.findall(r"^INSTRUMENTATION_CODE: (-?\d+)$", text, re.M) == ["-1"]
assert "FAILURES!!!" not in text and "INSTRUMENTATION_FAILED:" not in text and "shortMsg=" not in text
print(f"Verified Android runtime: {len(passed)} named instrumentation tests passed, no skips/failures.")
