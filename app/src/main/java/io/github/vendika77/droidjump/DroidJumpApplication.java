package io.github.vendika77.droidjump;

import android.app.Application;
import android.system.Os;
import android.util.Log;
import java.io.File;
import java.io.IOException;

/** Establish app-private FreeRDP/WinPR paths before loading any native engine. */
public final class DroidJumpApplication extends Application {
    @Override public void onCreate() {
        super.onCreate();
        try {
            File parent = getNoBackupFilesDir().getCanonicalFile();
            File home = privateDirectory(parent, "rdp-engine");
            File config = privateDirectory(home, "config");
            File data = privateDirectory(home, "data");
            File cache = privateDirectory(home, "cache");
            File runtime = privateDirectory(home, "runtime");
            // FreeRDP's own Android client establishes HOME before context creation.
            Os.setenv("HOME", home.getPath(), true);
            Os.setenv("XDG_CONFIG_HOME", config.getPath(), true);
            Os.setenv("XDG_DATA_HOME", data.getPath(), true);
            Os.setenv("XDG_CACHE_HOME", cache.getPath(), true);
            Os.setenv("XDG_RUNTIME_DIR", runtime.getPath(), true);
            NativeRdp.markRuntimeReady();
        } catch (Exception failure) {
            Log.e("DroidJumpNative", "Private runtime path initialization failed", failure);
            // Engine remains disabled; no fallback to shared storage or permissive trust.
        }
    }

    private static File privateDirectory(File parent, String name) throws Exception {
        File path = new File(parent, name);
        File canonical = path.getCanonicalFile();
        if (!canonical.equals(path) || (!canonical.isDirectory() && !canonical.mkdir()))
            throw new IOException("Private runtime directory unavailable");
        Os.chmod(canonical.getPath(), 0700);
        return canonical;
    }
}
