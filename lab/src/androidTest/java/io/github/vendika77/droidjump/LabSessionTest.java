package io.github.vendika77.droidjump;

import static org.junit.Assert.*;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.*;
import java.net.*;
import java.security.KeyStore;
import java.util.Base64;
import java.util.concurrent.*;
import javax.net.ssl.*;

@RunWith(AndroidJUnit4.class)
public class LabSessionTest {
    private interface Peer { void handle(Socket socket) throws Exception; }
    private static final class Fixture implements AutoCloseable {
        final ServerSocket server;
        final ExecutorService executor = Executors.newSingleThreadExecutor();
        final Future<?> peer;
        Fixture(Peer action) throws IOException {
            server = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"));
            server.setSoTimeout(15000);
            peer = executor.submit(() -> {
                try (Socket socket = server.accept()) {
                    socket.setSoTimeout(12000);
                    action.handle(socket);
                }
                return null;
            });
        }
        LabSession start(int ms) {
            return LabSession.start(true, "127.0.0.1", server.getLocalPort(), ms,
                    "synthetic-user".getBytes(java.nio.charset.StandardCharsets.US_ASCII), new byte[0],
                    "synthetic-password".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        }
        @Override public void close() throws IOException {
            server.close();
            executor.shutdownNow();
        }
    }
    private static void negotiation(Socket s, int selected) throws IOException {
        DataInputStream in = new DataInputStream(s.getInputStream());
        byte[] header = new byte[4];
        in.readFully(header);
        assertEquals(3, header[0]);
        int length = ((header[2] & 255) << 8) | (header[3] & 255);
        assertTrue(length >= 11 && length <= 4096);
        byte[] body = new byte[length - 4];
        in.readFully(body);
        assertFalse(new String(body, java.nio.charset.StandardCharsets.US_ASCII).contains("synthetic-user"));
        // X.224 Connection Confirm with RDP_NEG_RSP selectedProtocol.
        s.getOutputStream().write(new byte[] {3,0,0,19,14,(byte)0xd0,0,0,0x12,0x34,0,2,0,8,0,(byte)selected,0,0,0});
        s.getOutputStream().flush();
    }
    private static SSLContext serverContext() throws Exception {
        byte[] encoded;
        try (InputStream in = InstrumentationRegistry.getInstrumentation().getContext()
                .getAssets().open("loopback-fixture.p12.b64")) {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            byte[] chunk = new byte[4096];
            for (int n; (n = in.read(chunk)) != -1;) buffer.write(chunk, 0, n);
            encoded = buffer.toByteArray();
        }
        KeyStore ks = KeyStore.getInstance("PKCS12");
        char[] pass = "fixture-only".toCharArray();
        ks.load(new ByteArrayInputStream(Base64.getMimeDecoder().decode(encoded)), pass);
        KeyManagerFactory km = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        km.init(ks, pass);
        SSLContext context = SSLContext.getInstance("TLSv1.2");
        context.init(km.getKeyManagers(), null, null);
        return context;
    }
    @Test public void rejectsUntrustedCertificateBeforeCredSsp() throws Exception {
        SSLContext tls = serverContext();
        // Repeat with the identical leaf on a fresh context; no acceptance may persist.
        for (int repeat = 0; repeat < 2; repeat++) {
        try (Fixture f = new Fixture(s -> {
            negotiation(s, 2);
            try (SSLSocket secure = (SSLSocket) tls.getSocketFactory().createSocket(s, "127.0.0.1", s.getPort(), false)) {
                secure.setUseClientMode(false);
                secure.setEnabledProtocols(new String[]{"TLSv1.2"});
                secure.startHandshake();
                // No CredSSP application bytes permitted after untrusted TLS.
                try { assertEquals(-1, secure.getInputStream().read()); }
                catch (SSLException | SocketException expected) { /* peer aborted */ }
            }
        }); LabSession attempt = f.start(10000)) {
            assertEquals(LabSession.Result.TLS_REJECTED, attempt.completion().get(20, TimeUnit.SECONDS));
            f.peer.get(15, TimeUnit.SECONDS);
        }
        }
    }
    @Test public void rejectsTlsOnlyDowngrade() throws Exception {
        try (Fixture f = new Fixture(s -> {
            negotiation(s, 1);
            try { assertEquals(-1, s.getInputStream().read()); }
            catch (SocketException expected) { /* peer aborted */ }
        }); LabSession attempt = f.start(10000)) {
            assertEquals(LabSession.Result.CONNECT_FAILED, attempt.completion().get(20, TimeUnit.SECONDS));
            f.peer.get(15, TimeUnit.SECONDS);
        }
    }
    @Test public void cancelsAndReleasesSingleAttempt() throws Exception {
        CountDownLatch accepted = new CountDownLatch(1);
        try (Fixture f = new Fixture(s -> {
            accepted.countDown();
            try { while (s.getInputStream().read() != -1) {} }
            catch (SocketException expected) { /* peer aborted */ }
        }); LabSession attempt = f.start(10000)) {
            assertTrue(accepted.await(10, TimeUnit.SECONDS));
            try { f.start(1000); fail("concurrent attempt accepted"); }
            catch (IllegalStateException expected) {}
            attempt.close();
            attempt.close();
            assertEquals(LabSession.Result.CANCELLED, attempt.completion().get(20, TimeUnit.SECONDS));
            f.peer.get(15, TimeUnit.SECONDS);
        }
        // A fresh generation must work; stale close cannot cancel it.
        try (Fixture f = new Fixture(s -> { negotiation(s, 1); });
             LabSession next = f.start(10000)) {
            assertEquals(LabSession.Result.CONNECT_FAILED, next.completion().get(20, TimeUnit.SECONDS));
        }
    }
    @Test public void timeoutWhileNegotiationStalls() throws Exception {
        try (Fixture f = new Fixture(s -> {
            try { while (s.getInputStream().read() != -1) {} }
            catch (SocketException expected) {}
        }); LabSession attempt = f.start(2500)) {
            assertEquals(LabSession.Result.TIMED_OUT, attempt.completion().get(20, TimeUnit.SECONDS));
            f.peer.get(15, TimeUnit.SECONDS);
        }
    }
    @Test public void authorizationRequired() {
        try {
            LabSession.start(false, "127.0.0.1", 3389, 1000, new byte[]{65}, new byte[0], new byte[]{66});
            fail("Missing authorization accepted");
        } catch (SecurityException expected) {}
    }
}
