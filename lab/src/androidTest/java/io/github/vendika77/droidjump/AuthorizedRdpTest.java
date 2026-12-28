package io.github.vendika77.droidjump;

import static org.junit.Assert.*;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import android.os.Bundle;
import java.io.File;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;
import org.junit.Assume;
import org.junit.Test;
import org.junit.runner.RunWith;

/** Explicitly selected manual test only. Never selected by CI. */
@RunWith(AndroidJUnit4.class)
public class AuthorizedRdpTest {
    @Test public void authorizedServer() throws Exception {
        Bundle args = InstrumentationRegistry.getArguments();
        Assume.assumeTrue("Manual authorized lab only", "confirmed".equals(args.getString("authorization")));
        String host = args.getString("host");
        int port = Integer.parseInt(args.getString("port", "3389"));
        LabSession.Result expected = LabSession.Result.valueOf(args.getString("expected", "CONNECTED_AND_DISCONNECTED"));
        File secret = new File(InstrumentationRegistry.getInstrumentation().getTargetContext()
                .getNoBackupFilesDir(), "rdp-lab-credentials");
        assertTrue("Provide one-time private credentials file", secret.isFile() && secret.length() <= 1538);
        byte[] raw = Files.readAllBytes(secret.toPath());
        byte[] u = null, d = null, p = null;
        try {
            assertTrue("Could not remove credentials file", secret.delete());
            int first = index(raw, 0);
            int second = index(raw, first + 1);
            assertTrue("Expected username LF domain LF password (no trailing LF)", first > 0 && second > first && second < raw.length - 1);
            assertEquals("Unexpected line break", -1, index(raw, second + 1));
            u = Arrays.copyOfRange(raw, 0, first);
            d = Arrays.copyOfRange(raw, first + 1, second);
            p = Arrays.copyOfRange(raw, second + 1, raw.length);
            try (LabSession attempt = LabSession.start(true, host, port, 30000, u, d, p)) {
                Arrays.fill(raw, (byte)0);
                Arrays.fill(u, (byte)0); Arrays.fill(d, (byte)0); Arrays.fill(p, (byte)0);
                assertEquals(expected, attempt.completion().get(90, TimeUnit.SECONDS));
            }
        } finally {
            Arrays.fill(raw, (byte)0);
            for (byte[] a : new byte[][]{u,d,p}) if (a != null) Arrays.fill(a, (byte)0);
            if (secret.exists()) assertTrue(secret.delete());
        }
    }
    private static int index(byte[] bytes, int offset) {
        for (int i = offset; i < bytes.length; i++) if (bytes[i] == 10) return i;
        return -1;
    }
}
