"""Synthetic parser tests only; never interpreted as Android execution evidence."""
import subprocess
import sys
import tempfile
from pathlib import Path
import unittest

PARSER = Path(__file__).with_name("verify-runtime-result.py")
TESTS = ["localNativeContextAndClosedCertificatePolicy",
         "rejectsMalformedAndUnboundOfflineCallbacks",
         "platformTrustRejectsSyntheticCaAndTestTrustAccepts",
         "appHasNoInternetPermission"]
def transcript(code=0):
    lines = []
    for name in TESTS:
        for status in [1, code]:
            lines += ["INSTRUMENTATION_STATUS: class=io.github.vendika77.droidjump.NativeRdpTest",
                      f"INSTRUMENTATION_STATUS: test={name}",
                      f"INSTRUMENTATION_STATUS_CODE: {status}"]
    return "\n".join(lines + ["INSTRUMENTATION_CODE: -1", ""])

class ResultParserTest(unittest.TestCase):
    def check(self, text, success):
        with tempfile.TemporaryDirectory() as tmp:
            f = Path(tmp) / "test.txt"
            f.write_text(text)
            result = subprocess.run([sys.executable, str(PARSER), str(f)], capture_output=True)
            self.assertEqual(result.returncode == 0, success, result.stderr)
    def test_accept_exact_tests(self):
        self.check(transcript(), True)
    def test_reject_failure_skip_or_truncation(self):
        for data in (transcript(-2), transcript(-3), transcript(-4), "",
                     transcript().replace("INSTRUMENTATION_CODE: -1", ""),
                     transcript().replace("appHasNoInternetPermission", "unexpected"),
                     transcript() + "INSTRUMENTATION_FAILED: crash\n"):
            self.check(data, False)
if __name__ == "__main__":
    unittest.main()
