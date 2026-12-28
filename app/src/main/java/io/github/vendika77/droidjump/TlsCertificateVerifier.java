package io.github.vendika77.droidjump;

import java.io.ByteArrayInputStream;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Offline, leaf-first PEM verifier. No trust override, network lookup or CN fallback. */
final class TlsCertificateVerifier {
    static final int MAX_PEM_BYTES = 256 * 1024;
    private static final Pattern PEM = Pattern.compile(
            "-----BEGIN CERTIFICATE-----[\\r\\n]+([A-Za-z0-9+/=\\r\\n]+)-----END CERTIFICATE-----");
    private static final String SERVER_AUTH = "1.3.6.1.5.5.7.3.1";
    private TlsCertificateVerifier() {}

    @FunctionalInterface interface ChainTrust {
        void check(X509Certificate[] chain, String authType, String host) throws Exception;
    }

    // The production caller supplies Android's platform verifier. Test-only CA is never packaged.
    static boolean verify(byte[] pem, String expectedHost, ChainTrust trust) {
        try {
            if (trust == null) return false;
            String host = canonicalHost(expectedHost);
            X509Certificate[] chain = parse(pem);
            X509Certificate leaf = chain[0];
            for (X509Certificate certificate : chain) certificate.checkValidity();
            if (leaf.getBasicConstraints() != -1) return false;
            List<String> eku = leaf.getExtendedKeyUsage();
            // Conservative policy: explicit serverAuth required.
            if (eku == null || !eku.contains(SERVER_AUTH)) return false;
            boolean[] usage = leaf.getKeyUsage();
            if (usage == null || usage.length == 0 || !usage[0]) return false;
            if (!matches(leaf, host)) return false;
            String key = leaf.getPublicKey().getAlgorithm();
            if (!"RSA".equals(key) && !"EC".equals(key)) return false;
            trust.check(chain, key, host);
            return true;
        } catch (Exception | LinkageError failure) {
            return false;
        }
    }

    static X509Certificate[] parse(byte[] pem) throws Exception {
        if (pem == null || pem.length == 0 || pem.length > MAX_PEM_BYTES)
            throw new IllegalArgumentException("PEM size");
        String input = new String(pem, StandardCharsets.US_ASCII);
        // FreeRDP may include a final NUL in its C buffer. Nothing after it is accepted.
        if (input.endsWith("\0")) input = input.substring(0, input.length() - 1);
        Matcher matcher = PEM.matcher(input);
        CertificateFactory factory = CertificateFactory.getInstance("X.509");
        List<X509Certificate> certs = new ArrayList<>();
        int end = 0;
        int blocks = 0;
        while (matcher.find()) {
            if (++blocks > 16 || !whitespace(input.substring(end, matcher.start())))
                throw new IllegalArgumentException("PEM structure");
            byte[] der = Base64.getDecoder().decode(matcher.group(1).replace("\r", "").replace("\n", ""));
            ByteArrayInputStream stream = new ByteArrayInputStream(der);
            X509Certificate cert = (X509Certificate) factory.generateCertificate(stream);
            if (stream.available() != 0 || !Arrays.equals(der, cert.getEncoded()))
                throw new IllegalArgumentException("DER structure");
            // FreeRDP writes leaf plus peer chain, which can repeat the leaf.
            if (!certs.contains(cert)) certs.add(cert);
            end = matcher.end();
        }
        if (certs.isEmpty() || !whitespace(input.substring(end)))
            throw new IllegalArgumentException("Missing or trailing PEM");
        return certs.toArray(new X509Certificate[0]);
    }

    private static boolean whitespace(String s) {
        return s.chars().allMatch(c -> c == ' ' || c == '\t' || c == '\r' || c == '\n');
    }

    // Only ASCII DNS A-labels or numeric IP literals. No DNS resolution for names.
    static String canonicalHost(String host) throws Exception {
        if (host == null || host.isEmpty() || host.length() > 253) throw new IllegalArgumentException("Host");
        if (host.indexOf(':') >= 0) {
            if (!host.matches("[0-9A-Fa-f:]+") || !(InetAddress.getByName(host).getAddress().length == 16))
                throw new IllegalArgumentException("IPv6");
            return InetAddress.getByName(host).getHostAddress();
        }
        if (host.matches("[0-9.]+")) {
            String[] octets = host.split("\\.", -1);
            if (octets.length != 4) throw new IllegalArgumentException("IPv4");
            for (String s : octets) {
                if (!s.matches("0|[1-9][0-9]{0,2}") || Integer.parseInt(s) > 255)
                    throw new IllegalArgumentException("IPv4");
            }
            return host;
        }
        String lower = host.toLowerCase(Locale.ROOT);
        for (String label : lower.split("\\.", -1))
            if (!label.matches("[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?"))
                throw new IllegalArgumentException("DNS");
        return lower;
    }

    private static boolean matches(X509Certificate leaf, String host) throws Exception {
        boolean ip = host.indexOf(':') >= 0 || host.matches("[0-9.]+");
        Collection<List<?>> sans = leaf.getSubjectAlternativeNames();
        if (sans == null) return false;
        for (List<?> san : sans) {
            if (san.size() != 2 || !(san.get(1) instanceof String)) continue;
            if (!Integer.valueOf(ip ? 7 : 2).equals(san.get(0))) continue;
            String name = (String) san.get(1);
            // Wildcards and CN are deliberately unsupported in this stage.
            try {
                if (host.equals(canonicalHost(name))) return true;
            } catch (Exception invalidSan) { /* other SANs may be valid */ }
        }
        return false;
    }
}
