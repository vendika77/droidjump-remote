package io.github.vendika77.droidjump;

import java.util.Arrays;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/** Debug-only, headless one-attempt engine. No activity, service, exported component or credential store. */
public final class LabSession implements AutoCloseable {
    public enum Result { CONNECT_FAILED, CONNECTED_AND_DISCONNECTED, TLS_REJECTED, CANCELLED, TIMED_OUT, INTERNAL_ERROR }
    private static final AtomicLong NEXT = new AtomicLong();
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor();
    private static final ScheduledExecutorService TIMER = Executors.newSingleThreadScheduledExecutor();
    private static boolean loaded;
    private final long token;
    private final CompletableFuture<Result> completion = new CompletableFuture<>();

    private LabSession(long token) { this.token = token; }

    /**
     * Authorization must be separately obtained by the caller. The host must be an exact
     * ASCII DNS name or IPv4 literal; credentials are printable ASCII byte arrays.
     * Input arrays remain caller-owned: erase them after start. The engine erases its own copies.
     * Deadline and close request cooperative abort; completion happens only after native teardown.
     */
    public static synchronized LabSession start(boolean authorized, String host, int port, int timeoutMs,
                                   byte[] username, byte[] domain, byte[] password) {
        if (!authorized) throw new SecurityException("Explicit server authorization required");
        if (host == null || host.contains(":") || port < 1 || port > 65535 || timeoutMs < 500 || timeoutMs > 60000)
            throw new IllegalArgumentException("Invalid endpoint or timeout");
        try { host = TlsCertificateVerifier.canonicalHost(host); }
        catch (Exception invalid) { throw new IllegalArgumentException("Invalid endpoint", invalid); }
        final String endpoint = host;
        validate(username, false);
        validate(domain, true);
        validate(password, false);
        if (!loaded) {
            if (!NativeRdp.EXPECTED_VERSION.equals(NativeRdp.probeStrict()))
                throw new IllegalStateException("Native runtime unavailable");
            loaded = true;
        }
        long id = NEXT.incrementAndGet();
        byte[] u = username.clone(), d = domain.clone(), p = password.clone();
        if (!reserve(id)) {
            erase(u, d, p);
            throw new IllegalStateException("Another lab attempt is active");
        }
        LabSession session = new LabSession(id);
        ScheduledFuture<?> deadline;
        try {
            deadline = TIMER.schedule(() -> stop(id, 4), timeoutMs, TimeUnit.MILLISECONDS);
        } catch (RuntimeException | Error schedulingFailure) {
            stop(id, 3);
            try { run(id, endpoint, port, timeoutMs, u, d, p); }
            finally { erase(u, d, p); }
            throw schedulingFailure;
        }
        try { WORKER.execute(() -> {
            Result result = Result.INTERNAL_ERROR;
            try {
                int code = run(id, endpoint, port, timeoutMs, u, d, p);
                if (code >= 0 && code < Result.values().length) result = Result.values()[code];
            } finally {
                deadline.cancel(false);
                erase(u, d, p);
                session.completion.complete(result);
            }
        }); } catch (RuntimeException | Error submissionFailure) {
            deadline.cancel(false);
            stop(id, 3);
            try { run(id, endpoint, port, timeoutMs, u, d, p); }
            finally { erase(u, d, p); }
            throw submissionFailure;
        }
        return session;
    }

    private static void validate(byte[] bytes, boolean empty) {
        if (bytes == null || bytes.length > 512 || (!empty && bytes.length == 0))
            throw new IllegalArgumentException("Invalid credential length");
        for (byte b : bytes)
            if (b < 32 || b > 126) throw new IllegalArgumentException("Only printable ASCII credentials supported");
    }
    private static void erase(byte[]... arrays) {
        for (byte[] a : arrays) Arrays.fill(a, (byte)0);
    }
    /** Returns a detached future: caller cancellation cannot hide native cleanup. */
    public CompletableFuture<Result> completion() { return completion.thenApply(r -> r); }
    /** Idempotent, non-blocking, safe during connect and after completion. */
    @Override public void close() { stop(token, 3); }

    private static native boolean reserve(long token);
    private static native void stop(long token, int reason);
    private static native int run(long token, String host, int port, int timeoutMs,
                                  byte[] username, byte[] domain, byte[] password);
}
