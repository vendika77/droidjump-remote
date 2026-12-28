package io.github.vendika77.droidjump;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
public final class NativeRdpTest {
    @Test public void localNativeContextAndClosedCertificatePolicy() {
        // Repeated allocation/free tests the actual JNI boundary, not a mock.
        for (int i = 0; i < 3; i++)
            assertEquals(NativeRdp.EXPECTED_VERSION, NativeRdp.probe());
    }
    @Test public void rejectsMalformedAndUnboundOfflineCallbacks() {
        byte[] invalid = { 0x30, 0x00 };
        assertFalse(NativeRdp.verifyCertificateOffline(invalid, "example.invalid", 3389,
                "example.invalid", 3389, 0));
        assertFalse(NativeRdp.verifyCertificateOffline(invalid, "example.invalid", 3389,
                "wrong.invalid", 3389, 0));
        assertFalse(NativeRdp.verifyCertificateOffline(invalid, "example.invalid", 3389,
                "example.invalid", 443, 0));
        assertFalse(NativeRdp.verifyCertificateOffline(invalid, "example.invalid", 3389,
                "example.invalid", 3389, 0x20));
        assertFalse(AndroidTlsVerifier.verify(invalid, "example.invalid"));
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
        assertFalse(NativeRdp.verifyCertificateOffline(pem, host, 3389, host, 3389, 0));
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
        assertFalse(TlsCertificateVerifier.verify(pem, "wrong.example.invalid",
                (chain, authType, name) -> { trust.checkServerTrusted(chain, authType, name); }));
    }

    private static byte[] read(java.io.InputStream in) throws java.io.IOException {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
        return out.toByteArray();
    }
}
