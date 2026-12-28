package io.github.vendika77.droidjump;

/** Local engine diagnostic only. No network, credential or connect method. */
public final class NativeRdp {
    public static final String EXPECTED_VERSION = "3.35.0";

    private NativeRdp() {}

    public static String probe() {
        try {
            String version = probeStrict();
            return EXPECTED_VERSION.equals(version) ? version : null;
        } catch (LinkageError | SecurityException failure) {
            return null;
        }
    }

    // Instrumentation uses this to expose actual load/linkage errors rather than null.
    static String probeStrict() {
        System.loadLibrary("droidjump_rdp");
        return nativeProbe();
    }

    /** Offline callback harness, not a connection API. The peer identity is simulated by tests. */
    static boolean verifyCertificateOffline(byte[] pem, String expectedHost, int expectedPort,
                                            String peerHost, int peerPort, int flags) {
        return certificateDiagnostic(pem, expectedHost, expectedPort, peerHost, peerPort, flags) == 2;
    }

    // Package-private offline evidence. A harness failure is distinct from a certificate rejection.
    static int certificateDiagnostic(byte[] pem, String expectedHost, int expectedPort,
                                     String peerHost, int peerPort, int flags) {
        try {
            return certificateDiagnosticStrict(pem, expectedHost, expectedPort, peerHost, peerPort, flags);
        } catch (LinkageError | SecurityException failure) {
            return -1;
        }
    }

    static int certificateDiagnosticStrict(byte[] pem, String expectedHost, int expectedPort,
                                           String peerHost, int peerPort, int flags) {
        System.loadLibrary("droidjump_rdp");
        return nativeVerifyCertificateOffline(pem, expectedHost, expectedPort, peerHost, peerPort, flags);
    }

    private static native int nativeVerifyCertificateOffline(byte[] pem, String expectedHost,
            int expectedPort, String peerHost, int peerPort, int flags);
    private static native String nativeProbe();
}
