package io.github.vendika77.droidjump;

/** Local engine diagnostic only. No network, credential or connect method. */
public final class NativeRdp {
    public static final String EXPECTED_VERSION = "3.35.0";

    private NativeRdp() {}

    public static String probe() {
        try {
            System.loadLibrary("droidjump_rdp");
            String version = nativeProbe();
            return EXPECTED_VERSION.equals(version) ? version : null;
        } catch (LinkageError | SecurityException failure) {
            return null;
        }
    }

    private static native String nativeProbe();
}
