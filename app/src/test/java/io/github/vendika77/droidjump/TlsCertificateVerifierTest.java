package io.github.vendika77.droidjump;

import org.junit.Test;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.security.cert.X509Certificate;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;
import static org.junit.Assert.*;

public final class TlsCertificateVerifierTest {
    static final String HOST = "rdp.example.invalid";
    private static byte[] pem(String name) throws Exception {
        try (InputStream stream = TlsCertificateVerifierTest.class.getResourceAsStream("/tls/" + name + ".pem")) {
            assertNotNull(stream);
            return stream.readAllBytes();
        }
    }

    private static TlsCertificateVerifier.ChainTrust trust(boolean fixtureRoot) throws Exception {
        KeyStore store = KeyStore.getInstance(KeyStore.getDefaultType());
        store.load(null, null);
        if (fixtureRoot) {
            X509Certificate root = TlsCertificateVerifier.parse(pem("root"))[0];
            store.setCertificateEntry("fixture-only", root);
        }
        TrustManagerFactory factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        factory.init(store);
        X509TrustManager manager = (X509TrustManager) factory.getTrustManagers()[0];
        return (chain, key, host) -> manager.checkServerTrusted(chain, key);
    }

    private static boolean verify(String fixture, String host) throws Exception {
        return TlsCertificateVerifier.verify(pem(fixture), host, trust(true));
    }

    @Test public void trustedDnsAndCaseInsensitive() throws Exception {
        assertTrue(verify("valid", HOST));
        assertTrue(verify("valid", "RDP.EXAMPLE.INVALID"));
    }
    @Test public void trustedIpv4AndIpv6() throws Exception {
        assertTrue(verify("valid", "192.0.2.33"));
        assertTrue(verify("valid", "2001:0db8:0:0:0:0:0:33"));
    }
    @Test public void duplicatedLeafFromFreeRdp() throws Exception {
        assertTrue(verify("duplicated-leaf", HOST));
    }
    @Test public void wrongHostAndIp() throws Exception {
        assertFalse(verify("valid", "other.example.invalid"));
        assertFalse(verify("valid", "192.0.2.34"));
        assertFalse(verify("valid", "2001:db8::34"));
    }
    @Test public void untrustedAndSelfSigned() throws Exception {
        assertFalse(TlsCertificateVerifier.verify(pem("untrusted"), HOST, trust(false)));
        assertFalse(verify("self-signed", HOST));
    }
    @Test public void missingIntermediate() throws Exception {
        assertFalse(verify("missing-intermediate", HOST));
    }
    @Test public void expiredAndNotYetValid() throws Exception {
        assertFalse(verify("expired", HOST));
        assertFalse(verify("future", HOST));
    }
    @Test public void wrongEkuAndCnFallbackAndWildcard() throws Exception {
        assertFalse(verify("client-only", HOST));
        assertFalse(verify("cn-only", HOST));
        assertFalse(verify("wildcard", HOST));
    }
    @Test public void malformedInputsAndTrustFailure() throws Exception {
        var trust = trust(true);
        assertFalse(TlsCertificateVerifier.verify(null, HOST, trust));
        assertFalse(TlsCertificateVerifier.verify(new byte[0], HOST, trust));
        assertFalse(TlsCertificateVerifier.verify(new byte[262145], HOST, trust));
        byte[] valid = pem("valid");
        byte[] trailing = (new String(valid, StandardCharsets.US_ASCII) + "junk").getBytes(StandardCharsets.US_ASCII);
        assertFalse(TlsCertificateVerifier.verify(trailing, HOST, trust));
        assertFalse(TlsCertificateVerifier.verify(valid, HOST, null));
        assertFalse(TlsCertificateVerifier.verify(valid, HOST, (a,b,c) -> { throw new SecurityException(); }));
        assertFalse(TlsCertificateVerifier.verify(valid, "192.000.2.33", trust));
        assertFalse(TlsCertificateVerifier.verify(valid, "rdp.example.invalid:3389", trust));
        assertFalse(TlsCertificateVerifier.verify(valid, "[2001:db8::33]", trust));
        assertFalse(TlsCertificateVerifier.verify(valid, "rdp.example.invalid.", trust));
    }
}
