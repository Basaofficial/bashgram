package com.basa.bashgram;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** Pita GitHub za zadnje izdanje i instalira ga kroz sistemski instaler. */
final class Updater {
    static final String LATEST = "https://api.github.com/repos/Basaofficial/bashgram/releases/latest";
    /** Prihvata se samo fajl iz ovog repoa. Android uz to odbija APK potpisan drugim kljucem. */
    static final String TRUSTED = "https://github.com/Basaofficial/bashgram/releases/download/";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    static final class Release {
        int build;
        String name;
        String url;
        long size;
        volatile boolean cancelled;
    }

    interface Found {
        /** release je null kad nema novije verzije; error je null kad je provjera uspjela. */
        void done(Release release, String error);
    }

    interface Progress {
        void at(int percent);

        void done(String error);
    }

    private Updater() {}

    static void check(int current, Found found) {
        new Thread(() -> {
            Release release = null;
            String error = null;
            try {
                release = parse(read(LATEST), current);
            } catch (Exception e) {
                error = e.getMessage() == null ? e.toString() : e.getMessage();
            }
            Release r = release;
            String problem = error;
            MAIN.post(() -> found.done(r, problem));
        }, "update-check").start();
    }

    static Release parse(String json, int current) throws Exception {
        JSONObject root = new JSONObject(json);
        int build = Sections.build(root.optString("tag_name"));
        if (build <= current) return null;
        JSONArray assets = root.getJSONArray("assets");
        for (int i = 0; i < assets.length(); i++) {
            JSONObject asset = assets.getJSONObject(i);
            if (!asset.getString("name").endsWith(".apk")) continue;
            Release r = new Release();
            r.build = build;
            r.name = "1.0." + build;
            r.url = asset.getString("browser_download_url");
            r.size = asset.getLong("size");
            if (!r.url.startsWith(TRUSTED) || r.size <= 0) continue;
            return r;
        }
        return null;
    }

    private static HttpURLConnection open(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15_000);
        c.setReadTimeout(30_000);
        c.setRequestProperty("User-Agent", "BashGram");
        int code = c.getResponseCode();
        if (code != 200) {
            c.disconnect();
            throw new IOException("GitHub je vratio " + code);
        }
        return c;
    }

    private static String read(String url) throws IOException {
        HttpURLConnection c = open(url);
        try (InputStream in = c.getInputStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } finally {
            c.disconnect();
        }
    }

    /** Pise pravo u instalacijsku sesiju, pa APK ne zauzima prostor na satu dva puta. */
    static void install(Context context, Release release, Progress progress) {
        Context app = context.getApplicationContext();
        new Thread(() -> {
            PackageInstaller installer = app.getPackageManager().getPackageInstaller();
            int id = -1;
            String error = null;
            try {
                for (PackageInstaller.SessionInfo old : installer.getMySessions()) {
                    installer.abandonSession(old.getSessionId());
                }
                PackageInstaller.SessionParams params =
                        new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
                params.setAppPackageName(app.getPackageName());
                params.setSize(release.size);
                id = installer.createSession(params);
                try (PackageInstaller.Session session = installer.openSession(id)) {
                    download(session, release, progress);
                    Intent intent = new Intent(app, InstallReceiver.class);
                    PendingIntent status = PendingIntent.getBroadcast(app, id, intent,
                            PendingIntent.FLAG_UPDATE_CURRENT
                                    | (android.os.Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0));
                    session.commit(status.getIntentSender());
                }
            } catch (Exception e) {
                error = e.getMessage() == null ? e.toString() : e.getMessage();
                if (id >= 0) {
                    try {
                        installer.abandonSession(id);
                    } catch (RuntimeException ignored) {
                        // sesija je vec zatvorena
                    }
                }
            }
            String problem = error;
            MAIN.post(() -> progress.done(problem));
        }, "update-install").start();
    }

    private static void download(PackageInstaller.Session session, Release release, Progress progress)
            throws IOException {
        HttpURLConnection c = open(release.url);
        try (InputStream in = c.getInputStream();
                OutputStream out = session.openWrite("base.apk", 0, release.size)) {
            byte[] buf = new byte[64 * 1024];
            long total = 0;
            int last = -1;
            for (int n; (n = in.read(buf)) > 0; ) {
                if (release.cancelled) throw new IOException("Preuzimanje je prekinuto");
                out.write(buf, 0, n);
                total += n;
                if (total > release.size) throw new IOException("Fajl je veći od najavljenog");
                int percent = (int) (total * 100 / release.size);
                if (percent != last) {
                    last = percent;
                    MAIN.post(() -> progress.at(percent));
                }
            }
            if (total != release.size) throw new IOException("Preuzimanje je prekinuto");
            session.fsync(out);
        } finally {
            c.disconnect();
        }
    }
}
