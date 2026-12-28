package io.github.vendika77.droidjump;

import android.net.http.X509TrustManagerExtensions;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;
import java.security.KeyStore;

/** Uses the Android app's platform trust configuration; never loads user-supplied CA files. */
final class AndroidTlsVerifier {
    private AndroidTlsVerifier() {}

    static boolean verify(byte[] pem, String expectedHost) {
        return TlsCertificateVerifier.verify(pem, expectedHost, (chain, authType, host) -> {
            TrustManagerFactory factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            factory.init((KeyStore) null);
            for (TrustManager manager : factory.getTrustManagers()) {
                if (manager instanceof X509TrustManager) {
                    X509TrustManagerExtensions extensions =
                            new X509TrustManagerExtensions((X509TrustManager) manager);
                    if (extensions.checkServerTrusted(chain, authType, host).isEmpty())
                        throw new java.security.cert.CertificateException("Empty trust path");
                    return;
                }
            }
            throw new java.security.cert.CertificateException("No platform X509 trust manager");
        });
    }
}
