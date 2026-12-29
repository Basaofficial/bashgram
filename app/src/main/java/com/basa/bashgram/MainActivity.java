package com.basa.bashgram;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Bundle;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.mozilla.geckoview.AllowOrDeny;
import org.mozilla.geckoview.GeckoResult;
import org.mozilla.geckoview.GeckoRuntime;
import org.mozilla.geckoview.GeckoSession;
import org.mozilla.geckoview.GeckoSessionSettings;
import org.mozilla.geckoview.GeckoView;
import org.mozilla.geckoview.StorageController;
import org.mozilla.geckoview.WebExtension;
import org.mozilla.geckoview.WebRequestError;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class MainActivity extends Activity {
    private static final String TAG = "BashGram";

    private SharedPreferences prefs;
    private FrameLayout root;
    private GeckoView web;
    private Hud hud;
    private LinearLayout tools;
    private TextView quick;
    private View panel;
    /** PIN je ukljucen i jos nije unesen. */
    private boolean locked;
    private Keypad lock;
    private int heading = Sections.NONE;
    private long leftAt;
    /** Baterija je pri kraju: video ide samo na dodir. */
    private boolean saving;
    private GeckoRuntime runtime;
    private GeckoSession session;
    private WebExtension bridge;
    private WebExtension.Port port;

    /** Aplikacija se uvijek otvara na porukama. */
    private String url = Sections.HOME + Sections.PATHS[Sections.CHAT];
    private boolean canGoBack;
    private boolean fullScreen;
    private boolean started;
    private int crashes;
    private long crashedAt;
    /** Sistem je ugasio stranicu dok je aplikacija bila u pozadini. */
    private boolean dead;
    private Updater.Release postponed;
    /** Adresa koja se nije otvorila zbog mreze, i poruka o tome ako je na ekranu. */
    private String failed;
    private Panel offline;
    private int retries;
    private final Runnable retry = this::retry;
    private final Runnable dim = () ->
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

    private float downX, downY;
    private long downAt;
    private boolean tracking, roomLeft, roomRight;
    private float wheel;
    private long pagedAt;

    private Updater.Release waitingForPermission;
    private boolean updating;
    private ConnectivityManager.NetworkCallback wifi;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("bashgram", MODE_PRIVATE);
        root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        web = new GeckoView(this);
        web.coverUntilFirstPaint(Color.BLACK);
        root.addView(web, new FrameLayout.LayoutParams(-1, -1));
        tools = new LinearLayout(this);
        tools.setGravity(Gravity.CENTER);
        tools.setVisibility(View.GONE);
        tool(R.drawable.ic_bell, "Obavijesti", () -> open("/notifications/"));
        tool(R.drawable.ic_user, "Moj profil", this::profile);
        tool(R.drawable.ic_menu, "Meni", this::menu);
        root.addView(tools, new FrameLayout.LayoutParams(-1, share(0.17f), Gravity.TOP));
        quick = quickButton();
        FrameLayout.LayoutParams at = new FrameLayout.LayoutParams(share(0.46f), share(0.17f));
        at.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        root.addView(quick, at);
        hud = new Hud(this);
        root.addView(hud, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);
        root.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (b - t != ob - ot) root.post(this::layoutPage); // tastatura se otvorila ili zatvorila
        });
        locked = hasPin();
        privacy();
        guard();
        hud.progress(3);

        runtime = Engine.get(this);
        runtime.getWebExtensionController()
                .ensureBuiltIn("resource://android/assets/bridge/", "bridge@bashgram")
                .accept(ext -> runOnUiThread(() -> {
                    bridge = ext;
                    openSession(url);
                }), error -> runOnUiThread(() -> {
                    // Stranica radi i bez mosta, samo sporije mijenja sekcije.
                    Log.e(TAG, "Most nije instaliran", error);
                    openSession(url);
                }));
        checkUpdate(false);
    }

    // ---- stranica ----

    private void openSession(String target) {
        if (isDestroyed()) return;
        port = null;
        if (session != null) {
            web.releaseSession();
            if (session.isOpen()) session.close();
        }
        session = new GeckoSession(new GeckoSessionSettings.Builder()
                .suspendMediaWhenInactive(true)
                .build());
        session.setProgressDelegate(new GeckoSession.ProgressDelegate() {
            @Override
            public void onProgressChange(GeckoSession s, int progress) {
                hud.progress(progress);
            }

            @Override
            public void onPageStop(GeckoSession s, boolean success) {
                hud.progress(100);
                if (success) retries = 0;
                Log.i(TAG, "Učitano: " + success + ", most: " + (port != null) + ", sekcija: " + Sections.of(url));
            }
        });
        session.setNavigationDelegate(navigation);
        session.setContentDelegate(content);
        session.setPermissionDelegate(new GeckoSession.PermissionDelegate() {
            @Override
            public GeckoResult<Integer> onContentPermissionRequest(GeckoSession s, ContentPermission perm) {
                boolean play = perm.permission == PERMISSION_AUTOPLAY_AUDIBLE
                        || perm.permission == PERMISSION_AUTOPLAY_INAUDIBLE;
                return GeckoResult.fromValue(play ? ContentPermission.VALUE_ALLOW : ContentPermission.VALUE_DENY);
            }
        });
        session.setPromptDelegate(new GeckoSession.PromptDelegate() {
            @Override
            public GeckoResult<PromptResponse> onBeforeUnloadPrompt(GeckoSession s, BeforeUnloadPrompt prompt) {
                return GeckoResult.fromValue(prompt.confirm(AllowOrDeny.ALLOW));
            }
        });
        if (bridge != null) session.getWebExtensionController().setMessageDelegate(bridge, messages, "page");
        session.open(runtime);
        web.setSession(session);
        session.setActive(started);
        session.loadUri(target);
    }

    private final GeckoSession.NavigationDelegate navigation = new GeckoSession.NavigationDelegate() {
        @Override
        public void onLocationChange(GeckoSession s, String next,
                List<GeckoSession.PermissionDelegate.ContentPermission> perms, Boolean gesture) {
            if (next == null || !next.startsWith("https://")) return;
            int before = Sections.of(url);
            url = next;
            heading = Sections.NONE;
            guard();
            int now = Sections.of(url);
            if (now != before && now >= 0) hud.flash(now, Sections.NAMES[now]);
            layoutPage();
            stayAwake();
        }

        @Override
        public void onCanGoBack(GeckoSession s, boolean can) {
            canGoBack = can;
        }

        @Override
        public GeckoResult<AllowOrDeny> onLoadRequest(GeckoSession s, LoadRequest request) {
            if (Sections.allowed(request.uri)) return GeckoResult.allow();
            external(request.uri);
            return GeckoResult.deny();
        }

        @Override
        public GeckoResult<GeckoSession> onNewSession(GeckoSession s, String uri) {
            if (Sections.allowed(uri)) s.loadUri(uri);
            else external(uri);
            return null;
        }

        @Override
        public GeckoResult<String> onLoadError(GeckoSession s, String uri, WebRequestError error) {
            hud.progress(100);
            Log.w(TAG, "Greška mreže " + error.code + ", pokušaj " + retries);
            if (updating) return null;
            failed = uri == null ? Sections.HOME + Sections.PATHS[Sections.CHAT] : uri;
            boolean network = error.category == WebRequestError.ERROR_CATEGORY_NETWORK
                    || error.code == WebRequestError.ERROR_UNKNOWN_HOST;
            if (network && retries < 4) {
                // Wi-Fi na satu se budi nekoliko sekundi, pa prva greska nije razlog za poruku.
                retries++;
                hud.flash(-1, "Čekam mrežu");
                root.postDelayed(retry, 1500L * retries);
                return null;
            }
            offline = new Panel(MainActivity.this, "Nema veze");
            offline.note("Provjeri Wi-Fi ili telefon.\nGreška " + error.code);
            offline.button("Pokušaj ponovo", true, retry);
            show(offline);
            return null;
        }
    };

    private final GeckoSession.ContentDelegate content = new GeckoSession.ContentDelegate() {
        @Override
        public void onFullScreen(GeckoSession s, boolean on) {
            fullScreen = on;
            layoutPage();
        }

        @Override
        public void onCrash(GeckoSession s) {
            recover();
        }

        @Override
        public void onKill(GeckoSession s) {
            recover();
        }
    };

    /** Sistem moze ugasiti stranicu kad ponestane memorije; vrati je na isto mjesto. */
    private void recover() {
        if (!started) {
            // U pozadini se ne otvara ponovo: to bi trosilo bateriju i opet bi bilo ugaseno.
            dead = true;
            return;
        }
        long now = SystemClock.elapsedRealtime();
        crashes = now - crashedAt < 120_000 ? crashes + 1 : 1;
        crashedAt = now;
        if (crashes <= 2) {
            openSession(url);
            return;
        }
        Panel p = new Panel(this, "Stranica je pala");
        p.note("Satu je vjerovatno ponestalo memorije.");
        p.button("Otvori ponovo", true, () -> {
            closePanel();
            crashes = 0;
            openSession(url);
        });
        show(p);
    }

    /** Na Reelsu ekran ostaje upaljen, ali najduze tri minute bez dodira. */
    private void stayAwake() {
        root.removeCallbacks(dim);
        if (updating) return;
        if (Sections.of(url) == Sections.REELS && !saving) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            root.postDelayed(dim, 180_000);
        } else {
            dim.run();
        }
    }

    private void empty() {
        Log.w(TAG, "Prazna stranica");
        if (updating) return;
        failed = url;
        offline = new Panel(this, "Instagram ne odgovara");
        offline.note("Poslao je praznu stranicu. Sačekaj par minuta ili promijeni mrežu.");
        offline.button("Pokušaj ponovo", true, retry);
        show(offline);
    }

    /** Ponovo otvara stranicu koja nije uspjela; zove se i cim se mreza vrati. */
    private void retry() {
        root.removeCallbacks(retry);
        if (failed == null || session == null || !started) return;
        String target = failed;
        failed = null;
        if (offline != null && panel == offline) closePanel();
        offline = null;
        session.loadUri(target);
    }

    private int share(float part) {
        return Math.round(getResources().getDisplayMetrics().widthPixels * part);
    }

    private void tool(int icon, String name, Runnable action) {
        ImageView view = new ImageView(this);
        view.setImageResource(icon);
        view.setContentDescription(name);
        view.setPadding(share(0.035f), share(0.05f), share(0.035f), share(0.01f));
        view.setOnClickListener(v -> action.run());
        tools.addView(view, new LinearLayout.LayoutParams(share(0.17f), -1));
    }

    private void profile() {
        String me = prefs.getString("me", "");
        if (Sections.profile(me)) open(me);
        else hud.flash(-1, "Prvo otvori početnu");
    }

    /** Feed i Reels idu do ivice; chat i prijava se uvuku da krug ne odsijece tekst i polje za unos. */
    private void layoutPage() {
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) web.getLayoutParams();
        int w = getResources().getDisplayMetrics().widthPixels;
        // Dok je tastatura otvorena, svaki red ekrana ide razgovoru.
        boolean typing = root.getHeight() > 0
                && root.getHeight() < getResources().getDisplayMetrics().heightPixels * 0.85f;
        boolean inset = !fullScreen && !typing && Sections.inset(url) && getResources().getConfiguration().isScreenRound();
        int side = inset ? Math.round(w * 0.08f) : 0;
        boolean inbox = !fullScreen && !typing && Sections.inbox(url);
        boolean thread = !fullScreen && !typing && Sections.thread(url);
        quick.setVisibility(thread ? View.VISIBLE : View.GONE);
        tools.setVisibility(inbox ? View.VISIBLE : View.GONE);
        int top = inbox ? share(0.17f) : inset ? Math.round(w * 0.08f) : 0;
        int bottom = thread ? share(0.17f) : inset ? Math.round(w * 0.13f) : 0;
        if (lp.leftMargin == side && lp.topMargin == top && lp.bottomMargin == bottom) return;
        lp.setMargins(side, top, side, bottom);
        web.setLayoutParams(lp);
    }

    // ---- most prema stranici ----

    private final WebExtension.MessageDelegate messages = new WebExtension.MessageDelegate() {
        @Override
        public void onConnect(WebExtension.Port p) {
            if (!p.sender.isTopLevel()) return;
            port = p;
            if (saving) send("saver", "on", true);
            send("ads", "on", prefs.getBoolean("ads", true));
            p.setDelegate(new WebExtension.PortDelegate() {
                @Override
                public void onPortMessage(Object message, WebExtension.Port from) {
                    if (!(message instanceof JSONObject)) return;
                    JSONObject json = (JSONObject) message;
                    if ("me".equals(json.optString("type"))) {
                        String me = json.optString("path");
                        if (Sections.profile(me)) prefs.edit().putString("me", me).apply();
                        return;
                    }
                    if ("state".equals(json.optString("type"))) {
                        Log.i(TAG, "Blokiranje reklama radi: " + json.optBoolean("ads"));
                        return;
                    }
                    if ("empty".equals(json.optString("type"))) {
                        empty();
                        return;
                    }
                    if ("say".equals(json.optString("type"))) {
                        hud.flash(-1, json.optString("text"));
                        return;
                    }
                    if (!"touch".equals(json.optString("type"))) return;
                    roomLeft = json.optBoolean("left");
                    roomRight = json.optBoolean("right");
                }

                @Override
                public void onDisconnect(WebExtension.Port from) {
                    if (port == from) port = null;
                }
            });
        }
    };

    private boolean send(String type, String key, Object value) {
        if (port == null) return false;
        try {
            port.postMessage(new JSONObject().put("type", type).put(key, value));
            return true;
        } catch (JSONException e) {
            return false;
        }
    }

    private void open(String path) {
        if (session == null) return;
        heading = Sections.of(Sections.HOME + path);
        guard();
        if (!Sections.instagram(url) || !send("go", "path", path)) session.loadUri(Sections.HOME + path);
    }

    // ---- pokreti ----

    @Override
    public boolean dispatchTouchEvent(MotionEvent e) {
        if (panel != null || session == null) return super.dispatchTouchEvent(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                stayAwake();
                downX = e.getX();
                downY = e.getY();
                downAt = e.getEventTime();
                tracking = true;
                roomLeft = roomRight = false;
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
                tracking = false; // zumiranje sa dva prsta
                break;
            case MotionEvent.ACTION_UP:
                float dx = e.getX() - downX, dy = e.getY() - downY;
                long ms = e.getEventTime() - downAt;
                if (tracking && Sections.horizontal(dx, dy, root.getWidth(), ms)
                        && swipe(dx > 0)) {
                    MotionEvent cancel = MotionEvent.obtain(e);
                    cancel.setAction(MotionEvent.ACTION_CANCEL);
                    super.dispatchTouchEvent(cancel);
                    cancel.recycle();
                    return true;
                }
                break;
            default:
                break;
        }
        return super.dispatchTouchEvent(e);
    }

    private boolean swipe(boolean right) {
        switch (Sections.action(url, right, roomLeft, roomRight)) {
            case Sections.BACK:
                if (canGoBack) session.goBack();
                else open(Sections.PATHS[Sections.of(url)]);
                return true;
            case Sections.OPEN:
                int next = Sections.target(url, right);
                hud.flash(next, Sections.NAMES[next]);
                open(Sections.PATHS[next]);
                return true;
            default:
                return false;
        }
    }

    /** Dodirni okvir (touch bezel) na Watch Ultra dolazi kao rotacijski ulaz. */
    @Override
    public boolean dispatchGenericMotionEvent(MotionEvent e) {
        if (e.getAction() != MotionEvent.ACTION_SCROLL || !e.isFromSource(InputDevice.SOURCE_ROTARY_ENCODER)) {
            return super.dispatchGenericMotionEvent(e);
        }
        float turn = -e.getAxisValue(MotionEvent.AXIS_SCROLL);
        float px = turn * ViewConfiguration.get(this).getScaledVerticalScrollFactor();
        if (panel != null) {
            if (panel instanceof Panel) panel.scrollBy(0, Math.round(px));
        } else if (lock != null) {
            return true;
        } else if (Sections.of(url) == Sections.REELS) {
            long now = SystemClock.uptimeMillis();
            if (now - pagedAt > 450) {
                pagedAt = now;
                stayAwake();
                send("page", "dir", turn > 0 ? 1 : -1);
            }
        } else {
            boolean idle = wheel == 0;
            wheel += px;
            if (idle) root.postOnAnimation(() -> {
                float css = getResources().getDisplayMetrics().widthPixels / (float) Engine.WIDTHS[Engine.size(this)];
                send("scroll", "dy", Math.round(wheel / css));
                wheel = 0;
            });
        }
        return true;
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (panel != null) {
            if (!updating) closePanel();
        } else if (session == null) {
            super.onBackPressed();
        } else if (fullScreen) {
            session.exitFullScreen();
        } else if (Sections.sub(url) && canGoBack) {
            session.goBack();
        } else if (Sections.of(url) == Sections.FEED || Sections.of(url) == Sections.REELS) {
            post();
        } else {
            menu();
        }
    }

    // ---- meni ----

    private void show(View next) {
        if (panel != null) root.removeView(panel);
        panel = next;
        root.addView(next, root.indexOfChild(hud), new FrameLayout.LayoutParams(-1, -1));
    }

    private void closePanel() {
        if (panel != null) root.removeView(panel);
        panel = null;
        if (postponed != null) {
            Updater.Release release = postponed;
            postponed = null;
            offer(release);
        }
    }

    /** Feed je cist, pa radnje za objavu na ekranu stoje iza dugmeta Nazad. */
    private void post() {
        Panel p = new Panel(this, "Objava");
        p.button("♥  Sviđa mi se", true, () -> act("like"));
        p.button("Komentari", false, () -> act("comment"));
        p.button("Pošalji", false, () -> act("share"));
        p.button("Meni", false, this::menu);
        show(p);
    }

    private void menu() {
        Panel p = new Panel(this, "BashGram");
        p.button("Obavijesti", false, () -> pick("/notifications/"));
        p.button("Moj profil", false, () -> {
            closePanel();
            profile();
        });
        for (int i = 0; i < 3; i++) {
            String path = Sections.PATHS[i];
            p.button(Sections.NAMES[i], false, () -> pick(path));
        }
        p.button("Pretraga", false, () -> pick("/explore/"));
        p.button("Osvježi", false, () -> {
            closePanel();
            session.reload();
        });
        p.button("Postavke", false, this::settings);
        p.button("Zatvori aplikaciju", false, this::finishAndRemoveTask);
        show(p);
    }

    private void settings() {
        Panel p = new Panel(this, "Postavke");
        p.button("PIN za poruke: " + (hasPin() ? "uključen" : "isključen"), false, this::togglePin);
        p.button("Brzi odgovori", false, this::editReplies);
        boolean ads = prefs.getBoolean("ads", true);
        p.button("Blokiraj reklame: " + (ads ? "da" : "ne"), false, () -> {
            prefs.edit().putBoolean("ads", !ads).apply();
            send("ads", "on", !ads);
            settings();
        });
        boolean saver = prefs.getBoolean("saver", true);
        p.button("Štednja ispod 20 %: " + (saver ? "uključena" : "isključena"), false, () -> {
            prefs.edit().putBoolean("saver", !saver).apply();
            battery(registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED)));
            settings();
        });
        int size = Engine.size(this);
        p.button("Prikaz: " + Engine.WIDTH_NAMES[size], false, () -> {
            prefs.edit().putInt("size", (size + 1) % 3).commit();
            restart();
        });
        p.button("Provjeri ažuriranje", false, () -> checkUpdate(true));
        p.note("Verzija " + version());
        show(p);
    }

    // ---- brzi odgovori ----

    private TextView quickButton() {
        TextView view = new TextView(this);
        view.setText("Brzi odgovor");
        view.setTextColor(Color.WHITE);
        view.setTextSize(12);
        view.setGravity(Gravity.CENTER);
        GradientDrawable shape = new GradientDrawable();
        shape.setCornerRadius(share(0.06f));
        shape.setColor(0xFF1B2233);
        view.setBackground(new InsetDrawable(shape, 0, share(0.01f), 0, share(0.045f)));
        view.setPadding(0, share(0.01f), 0, share(0.045f));
        view.setVisibility(View.GONE);
        view.setOnClickListener(v -> replies());
        return view;
    }

    private List<String> loadReplies() {
        List<String> out = new ArrayList<>();
        try {
            JSONArray saved = new JSONArray(prefs.getString("replies", "[]"));
            for (int i = 0; i < saved.length(); i++) out.add(saved.getString(i));
        } catch (JSONException e) {
            Log.w(TAG, "Odgovori su osteceni, vracam pocetne", e);
        }
        return prefs.contains("replies") && !out.isEmpty() ? out : new ArrayList<>(Arrays.asList(
                "Može", "Zovem te kasnije", "Na poslu sam", "Stižem za 10 minuta", "Hvala", "👍"));
    }

    private void saveReplies(List<String> all) {
        prefs.edit().putString("replies", new JSONArray(all).toString()).apply();
    }

    private void replies() {
        Panel p = new Panel(this, "Pošalji");
        String where = url;
        for (String text : loadReplies()) {
            p.button(text, false, () -> {
                closePanel();
                if (locked || !url.equals(where) || !send("reply", "text", text)) hud.flash(-1, "Nije poslano");
            });
        }
        p.button("Dodaj svoj", true, () -> newReply(this::replies));
        show(p);
    }

    private void editReplies() {
        Panel p = new Panel(this, "Brzi odgovori");
        p.note("Dodirni odgovor da ga obrišeš.");
        List<String> all = loadReplies();
        for (String text : all) {
            p.button(text, false, () -> {
                Panel ask = new Panel(this, "Obrisati?");
                ask.note(text);
                ask.button("Obriši", true, () -> {
                    all.remove(text);
                    saveReplies(all);
                    editReplies();
                });
                ask.button("Zadrži", false, this::editReplies);
                show(ask);
            });
        }
        p.button("Dodaj svoj", true, () -> newReply(this::editReplies));
        p.button("Nazad", false, this::settings);
        show(p);
    }

    private void newReply(Runnable back) {
        Panel p = new Panel(this, "Novi odgovor");
        EditText input = p.input("Upiši ili izgovori");
        p.button("Sačuvaj", true, () -> {
            String text = input.getText().toString().trim();
            if (text.isEmpty()) return;
            hideKeyboard(input);
            List<String> all = loadReplies();
            if (!all.contains(text)) all.add(0, text);
            saveReplies(all);
            back.run();
        });
        p.button("Odustani", false, () -> {
            hideKeyboard(input);
            back.run();
        });
        show(p);
    }

    private void hideKeyboard(View from) {
        getSystemService(InputMethodManager.class).hideSoftInputFromWindow(from.getWindowToken(), 0);
    }

    // ---- PIN za poruke ----

    private boolean hasPin() {
        return prefs.contains("pin");
    }

    /** Pokazuje ili sklanja tastaturu za PIN. Zove se prije nego sto se poruke iscrtaju. */
    private void guard() {
        boolean need = locked && (Sections.of(url) == Sections.CHAT || heading == Sections.CHAT);
        if (need == (lock != null)) return;
        web.setImportantForAccessibility(need
                ? View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS : View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        if (!need) {
            root.removeView(lock);
            lock = null;
            return;
        }
        hideKeyboard(root);
        lock = new Keypad(this, "PIN za poruke", "?", this::forgotPin, value -> {
            if (!checkPin(value, lock)) return;
            locked = false;
            guard();
        });
        block(lock);
        root.addView(lock, root.indexOfChild(quick) + 1, new FrameLayout.LayoutParams(-1, -1));
    }

    private boolean checkPin(String value, Keypad pad) {
        if (Pin.matches(value, prefs.getString("pin", ""))) {
            prefs.edit().remove("fails").remove("until").apply();
            return true;
        }
        int fails = prefs.getInt("fails", 0) + 1;
        // commit: broj gresaka mora ostati i ako neko odmah ugasi aplikaciju
        prefs.edit().putInt("fails", fails)
                .putLong("until", SystemClock.elapsedRealtime() + Pin.delay(fails)).commit();
        if (pad != null) {
            pad.warn("Pogrešan PIN");
            block(pad);
        }
        return false;
    }

    private void block(Keypad pad) {
        int fails = prefs.getInt("fails", 0);
        if (Pin.delay(fails) == 0) return;
        long until = Pin.until(prefs.getLong("until", 0), SystemClock.elapsedRealtime(), fails);
        prefs.edit().putLong("until", until).apply();
        pad.block(until);
    }

    private void togglePin() {
        Keypad[] pad = new Keypad[1];
        if (hasPin()) {
            pad[0] = new Keypad(this, "Trenutni PIN", "✕", this::settings, value -> {
                if (!checkPin(value, pad[0])) return;
                prefs.edit().remove("pin").apply();
                locked = false;
                privacy();
                guard();
                settings();
            });
            block(pad[0]);
        } else {
            String[] first = new String[1];
            pad[0] = new Keypad(this, "Novi PIN", "✕", this::settings, value -> {
                if (first[0] == null) {
                    first[0] = value;
                    pad[0].ask("Ponovi PIN");
                } else if (first[0].equals(value)) {
                    prefs.edit().putString("pin", Pin.create(value)).remove("fails").remove("until").apply();
                    privacy();
                    settings();
                    hud.flash(-1, "PIN je uključen");
                } else {
                    first[0] = null;
                    pad[0].ask("Novi PIN");
                    pad[0].warn("Nije isto");
                }
            });
        }
        show(pad[0]);
    }

    private void forgotPin() {
        Panel p = new Panel(this, "Zaboravljen PIN");
        p.note("PIN se može ukloniti samo uz odjavu s Instagrama na ovom satu.");
        p.button("Odjavi me", true, () -> runtime.getStorageController().clearData(StorageController.ClearFlags.ALL)
                .accept(done -> runOnUiThread(() -> {
                    prefs.edit().remove("pin").remove("fails").remove("until").remove("me").commit();
                    restart();
                }), error -> runOnUiThread(() -> hud.flash(-1, "Odjava nije uspjela"))));
        p.button("Nazad", false, this::closePanel);
        show(p);
    }

    /** Uz PIN se poruke ne vide ni na slicici u listi otvorenih aplikacija. */
    private void privacy() {
        if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(!hasPin());
        else if (hasPin()) getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
    }

    // ---- stednja baterije ----

    private final BroadcastReceiver power = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            battery(intent);
        }
    };

    private void battery(Intent state) {
        if (state == null) return;
        int scale = state.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        int level = state.getIntExtra(BatteryManager.EXTRA_LEVEL, scale) * 100 / Math.max(1, scale);
        boolean charging = state.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
        boolean next = prefs.getBoolean("saver", true) && !charging && level <= (saving ? 22 : 20);
        if (next == saving) return;
        saving = next;
        send("saver", "on", saving);
        stayAwake();
        if (saving) hud.flash(-1, "Štednja: video na dodir");
    }

    // ---- vanjski linkovi ----

    private void external(String uri) {
        String target = Sections.external(uri);
        if (target == null || updating) {
            hud.flash(-1, "Link je blokiran");
            return;
        }
        Panel p = new Panel(this, "Vanjski link");
        p.note(Sections.site(target));
        p.button("Otvori na telefonu", true, () -> {
            closePanel();
            hud.flash(-1, "Šaljem na telefon");
            Phone.open(this, target, ok -> hud.flash(-1, ok ? "Pogledaj telefon" : "Telefon nije povezan"));
        });
        p.button("Zatvori", false, this::closePanel);
        show(p);
    }

    private void act(String what) {
        closePanel();
        if (!send("act", "what", what)) hud.flash(-1, "Stranica se učitava");
    }

    private void pick(String path) {
        closePanel();
        open(path);
    }

    /** Gecko cita velicinu prikaza samo pri pokretanju, pa se proces mora pokrenuti iznova. */
    private void restart() {
        Intent again = Intent.makeRestartActivityTask(getComponentName());
        startActivity(again);
        Runtime.getRuntime().exit(0);
    }

    // ---- azuriranje ----

    private int build() {
        try {
            return (int) getPackageManager().getPackageInfo(getPackageName(), 0).getLongVersionCode();
        } catch (Exception e) {
            return Integer.MAX_VALUE;
        }
    }

    private String version() {
        return "1.0." + build();
    }

    private void checkUpdate(boolean asked) {
        if (updating) return;
        Panel wait = asked ? new Panel(this, "Provjeravam…") : null;
        if (asked) show(wait);
        Updater.check(build(), (release, error) -> {
            if (isDestroyed() || updating) return;
            // Korisnik je u medjuvremenu zatvorio provjeru.
            if (asked && panel != wait) return;
            if (release != null) {
                // Ne prekidaj otvoren meni ili poruku o gresci; ponudi kad se zatvori.
                if (panel != null && !asked) postponed = release;
                else offer(release);
            } else if (asked) {
                Panel p = new Panel(this, error == null ? "Imaš najnoviju verziju" : "Provjera nije uspjela");
                p.note(error == null ? version() : error);
                p.button("U redu", true, this::closePanel);
                show(p);
            }
        });
    }

    private void offer(Updater.Release release) {
        Panel p = new Panel(this, "Nova verzija " + release.name);
        p.note("Imaš " + version() + ".\nPreuzimanje: " + Math.round(release.size / 1e6) + " MB.");
        p.button("Ažuriraj", true, () -> update(release));
        p.button("Kasnije", false, this::closePanel);
        show(p);
    }

    private void update(Updater.Release release) {
        if (!getPackageManager().canRequestPackageInstalls()) {
            waitingForPermission = release;
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + getPackageName())));
            } catch (RuntimeException e) {
                waitingForPermission = null;
                Panel p = new Panel(this, "Treba dozvola");
                p.note("Sat nema ekran za ovu dozvolu. Jednom je uključi preko ADB-a (uputstvo je u README).");
                p.button("U redu", true, this::closePanel);
                show(p);
            }
            return;
        }
        updating = true;
        release.cancelled = false;
        root.removeCallbacks(dim);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        Panel p = new Panel(this, "Preuzimam " + release.name);
        TextView percent = p.note("0 %");
        p.button("Prekini", false, () -> {
            release.cancelled = true;
            percent.setText("Prekidam…");
        });
        show(p);
        Updater.install(this, release, new Updater.Progress() {
            @Override
            public void at(int value) {
                if (release.cancelled) return;
                percent.setText(value + " %");
                hud.progress(value);
            }

            @Override
            public void done(String error) {
                updating = false;
                hud.progress(100);
                if (isDestroyed()) return;
                stayAwake();
                if (!started) releaseWifi();
                if (release.cancelled) {
                    closePanel();
                    return;
                }
                Panel end = new Panel(MainActivity.this, error == null ? "Potvrdi instalaciju" : "Nije uspjelo");
                end.note(error == null ? "Sat će pitati da potvrdiš." : error);
                end.button(error == null ? "Zatvori" : "Pokušaj ponovo", true,
                        error == null ? MainActivity.this::closePanel : () -> update(release));
                show(end);
            }
        });
    }

    // ---- zivotni ciklus ----

    @Override
    protected void onStart() {
        super.onStart();
        started = true;
        if (hasPin() && leftAt != 0 && SystemClock.elapsedRealtime() - leftAt > 60_000) locked = true;
        guard();
        battery(registerReceiver(power, new IntentFilter(Intent.ACTION_BATTERY_CHANGED)));
        requestWifi();
        if (dead) {
            dead = false;
            openSession(url);
        } else if (session != null) {
            session.setActive(true);
            if (failed != null) root.post(retry);
        }
    }

    /** Dodir na ikonu dok aplikacija vec radi u pozadini: opet prvo poruke. */
    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        int section = Sections.of(url);
        if (updating || section == Sections.CHAT || section == Sections.NONE) return;
        closePanel();
        open(Sections.PATHS[Sections.CHAT]);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (waitingForPermission != null) {
            Updater.Release release = waitingForPermission;
            waitingForPermission = null;
            if (getPackageManager().canRequestPackageInstalls()) update(release);
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        started = false;
        leftAt = SystemClock.elapsedRealtime();
        unregisterReceiver(power);
        if (session != null) session.setActive(false);
        if (!updating) releaseWifi();
    }

    @Override
    protected void onDestroy() {
        root.removeCallbacks(dim);
        root.removeCallbacks(retry);
        releaseWifi();
        if (session != null) {
            web.releaseSession();
            if (session.isOpen()) session.close();
        }
        super.onDestroy();
    }

    /** Sat inace ide sporo preko Bluetootha telefona. Dok je aplikacija otvorena, trazi Wi-Fi. */
    private void requestWifi() {
        if (wifi != null) return;
        ConnectivityManager cm = getSystemService(ConnectivityManager.class);
        wifi = new ConnectivityManager.NetworkCallback() {
            private Network bound;

            @Override
            public void onCapabilitiesChanged(Network network, NetworkCapabilities caps) {
                if (wifi != this || network.equals(bound) || !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) return;
                bound = network;
                Log.i(TAG, "Prelazim na Wi-Fi " + network + ": " + cm.bindProcessToNetwork(network));
                if (failed != null) root.post(retry);
            }

            @Override
            public void onLost(Network network) {
                if (wifi != this || !network.equals(bound)) return;
                bound = null;
                Log.i(TAG, "Wi-Fi izgubljen " + network);
                cm.bindProcessToNetwork(null);
            }
        };
        try {
            cm.requestNetwork(new NetworkRequest.Builder()
                    .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .build(), wifi, new Handler(Looper.getMainLooper()));
        } catch (RuntimeException e) {
            Log.w(TAG, "Wi-Fi se ne moze zatraziti", e);
            wifi = null;
        }
    }

    private void releaseWifi() {
        if (wifi == null) return;
        ConnectivityManager cm = getSystemService(ConnectivityManager.class);
        cm.unregisterNetworkCallback(wifi);
        cm.bindProcessToNetwork(null);
        wifi = null;
    }
}
