package com.basa.bashgram;

import android.content.Context;

import org.mozilla.geckoview.GeckoRuntime;
import org.mozilla.geckoview.GeckoRuntimeSettings;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** Jedan Gecko za cijelu aplikaciju, podesen za sat sa 2 GB RAM-a. */
final class Engine {
    /** Koliko CSS piksela je siroka stranica: vise = sitnije, vise stane. */
    static final int[] WIDTHS = {400, 350, 300};
    static final String[] WIDTH_NAMES = {"Sitno", "Srednje", "Krupno"};

    private static final String PREFS = "prefs:\n"
            // jedan proces za stranicu umjesto vise njih
            + "  dom.ipc.processCount: 1\n"
            + "  dom.ipc.processPrelaunch.enabled: false\n"
            + "  fission.autostart: false\n"
            // bez cuvanja starih stranica u memoriji i mali medijski bafer
            + "  browser.sessionhistory.max_total_viewers: 0\n"
            + "  browser.cache.memory.capacity: 16384\n"
            + "  media.memory_cache_max_size: 4096\n"
            + "  media.memory_caches_combined_limit_kb: 16384\n"
            // Reels se pustaju sami
            + "  media.autoplay.default: 0\n"
            + "  media.autoplay.blocking_policy: 0\n";

    private static GeckoRuntime runtime;

    private Engine() {}

    static int size(Context context) {
        return context.getSharedPreferences("bashgram", Context.MODE_PRIVATE).getInt("size", 1);
    }

    static GeckoRuntime get(Context context) {
        if (runtime != null) return runtime;
        Context app = context.getApplicationContext();
        float density = app.getResources().getDisplayMetrics().widthPixels / (float) WIDTHS[size(app)];
        GeckoRuntimeSettings.Builder settings = new GeckoRuntimeSettings.Builder()
                .displayDensityOverride(density)
                .displayDpiOverride(Math.round(density * 160))
                .preferredColorScheme(GeckoRuntimeSettings.COLOR_SCHEME_DARK)
                .doubleTapZoomingEnabled(false) // dupli dodir je lajk
                .lowMemoryDetection(true).consoleOutput(true);
        File config = new File(app.getFilesDir(), "gecko.yaml");
        try (FileOutputStream out = new FileOutputStream(config)) {
            out.write(PREFS.getBytes(StandardCharsets.UTF_8));
            settings.configFilePath(config.getPath());
        } catch (IOException e) {
            android.util.Log.w("BashGram", "Gecko radi sa zadanim postavkama", e);
        }
        runtime = GeckoRuntime.create(app, settings.build());
        return runtime;
    }
}
