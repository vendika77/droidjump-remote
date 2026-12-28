package io.github.vendika77.droidjump;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.assertEquals;

@RunWith(AndroidJUnit4.class)
public final class NativeRdpTest {
    @Test public void localNativeContextAndClosedCertificatePolicy() {
        // Repeated allocation/free tests the actual JNI boundary, not a mock.
        for (int i = 0; i < 3; i++)
            assertEquals(NativeRdp.EXPECTED_VERSION, NativeRdp.probe());
    }
}
