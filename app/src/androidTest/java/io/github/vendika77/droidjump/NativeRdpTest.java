package io.github.vendika77.droidjump;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
public final class NativeRdpTest {
    @Test public void localNativeContextAndClosedCertificatePolicy() throws Exception {
        var ctx = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertEquals(new java.io.File(ctx.getNoBackupFilesDir(), "rdp-engine").getCanonicalPath(),
                android.system.Os.getenv("HOME"));
        // Repeated allocation/free tests the actual JNI boundary, not a mock.
        for (int i = 0; i < 3; i++)
            assertEquals(NativeRdp.EXPECTED_VERSION, NativeRdp.probeStrict());
    }
    @Test public void rejectsMalformedAndUnboundOfflineCallbacks() throws Exception {
        byte[] invalid = { 0x30, 0x00 };
        assertEquals(1, NativeRdp.certificateDiagnosticStrict(invalid, "example.invalid", 3389,
                "example.invalid", 3389, 0));
        assertEquals(0, NativeRdp.certificateDiagnosticStrict(invalid, "example.invalid", 3389,
                "wrong.invalid", 3389, 0));
        assertEquals(0, NativeRdp.certificateDiagnosticStrict(invalid, "example.invalid", 3389,
                "example.invalid", 443, 0));
        assertEquals(0, NativeRdp.certificateDiagnosticStrict(invalid, "example.invalid", 3389,
                "example.invalid", 3389, 0x20));
        assertFalse(AndroidTlsVerifier.verify(invalid, "example.invalid"));
        var assets = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().getContext().getAssets();
        byte[] pem;
        try (var in = assets.open("tls/valid.pem")) { pem = read(in); }
        assertEquals(1, NativeRdp.certificateDiagnosticStrict(pem, "rdp.example.invalid", 3389,
                "rdp.example.invalid", 3389, 0));
        assertFalse(NativeRdp.verifyCertificateOffline(pem, "rdp.example.invalid", 3389,
                "rdp.example.invalid", 3389, 0));
    }
    @Test public void platformTrustRejectsSyntheticCaAndTestTrustAccepts() throws Exception {
        var assets = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
                .getContext().getAssets();
        byte[] pem;
        byte[] root;
        try (var in = assets.open("tls/valid.pem")) { pem = read(in); }
        try (var in = assets.open("tls/root.pem")) { root = read(in); }
        String host = "rdp.example.invalid";
        assertFalse(AndroidTlsVerifier.verify(pem, host));

        // Isolated test trust store, not the app's system trust configuration.
        java.security.KeyStore store = java.security.KeyStore.getInstance(java.security.KeyStore.getDefaultType());
        store.load(null, null);
        store.setCertificateEntry("fixture-only", TlsCertificateVerifier.parse(root)[0]);
        var factory = javax.net.ssl.TrustManagerFactory.getInstance(javax.net.ssl.TrustManagerFactory.getDefaultAlgorithm());
        factory.init(store);
        var trust = new android.net.http.X509TrustManagerExtensions(
                (javax.net.ssl.X509TrustManager) factory.getTrustManagers()[0]);
        assertTrue(TlsCertificateVerifier.verify(pem, host,
                (chain, authType, name) -> { trust.checkServerTrusted(chain, authType, name); }));
        assertTrue(TlsCertificateVerifier.verify(pem, "192.0.2.33",
                (chain, authType, name) -> { trust.checkServerTrusted(chain, authType, name); }));
        assertTrue(TlsCertificateVerifier.verify(pem, "2001:db8::33",
                (chain, authType, name) -> { trust.checkServerTrusted(chain, authType, name); }));
        assertFalse(TlsCertificateVerifier.verify(pem, "wrong.example.invalid",
                (chain, authType, name) -> { trust.checkServerTrusted(chain, authType, name); }));
    }

    @Test public void appHasNoInternetPermission() throws Exception {
        var ctx = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().getTargetContext();
        var info = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(),
                android.content.pm.PackageManager.GET_PERMISSIONS);
        String[] permissions = info.requestedPermissions;
        assertFalse(permissions != null && java.util.Arrays.asList(permissions)
                .contains(android.Manifest.permission.INTERNET));
    }

    private static byte[] read(java.io.InputStream in) throws java.io.IOException {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
        return out.toByteArray();
    }
}
