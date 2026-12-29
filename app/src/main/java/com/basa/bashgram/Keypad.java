package com.basa.bashgram;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.SystemClock;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Tastatura za PIN, velicine prema okruglom ekranu. Neprozirna je: ispod nje se nista ne vidi. */
final class Keypad extends LinearLayout {
    interface Entered {
        void pin(String value);
    }

    private final Entered entered;
    private final TextView title;
    private final TextView dots;
    private String name;
    private String typed = "";
    private long blockedUntil;
    private String warning;
    private final Runnable calm = () -> {
        warning = null;
        refresh();
    };
    private final Runnable tick = this::refresh;

    /** @param extra natpis lijevog donjeg polja, npr. "?" za zaboravljen PIN */
    Keypad(Context context, String name, String extra, Runnable onExtra, Entered entered) {
        super(context);
        this.name = name;
        this.entered = entered;
        int w = getResources().getDisplayMetrics().widthPixels;
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER_HORIZONTAL);
        setBackgroundColor(Color.BLACK);
        setClickable(true);
        setPadding(0, Math.round(w * 0.055f), 0, 0);
        title = label(w * 0.048f, 0xFFAEB7CC);
        addView(title, new LayoutParams(-2, Math.round(w * 0.07f)));
        dots = label(w * 0.06f, Hud.ACCENT);
        dots.setLetterSpacing(0.35f);
        addView(dots, new LayoutParams(-2, Math.round(w * 0.075f)));
        String[] keys = {"1", "2", "3", "4", "5", "6", "7", "8", "9", extra, "0", "⌫"};
        for (int r = 0; r < 4; r++) {
            LinearLayout row = new LinearLayout(context);
            for (int c = 0; c < 3; c++) {
                String key = keys[r * 3 + c];
                Runnable action = r == 3 && c == 0 ? onExtra
                        : r == 3 && c == 2 ? () -> type(null)
                        : () -> type(key);
                row.addView(key(key, w, action), new LayoutParams(Math.round(w * 0.205f), Math.round(w * 0.172f)));
            }
            addView(row, new LayoutParams(-2, -2));
        }
        refresh();
    }

    private TextView label(float px, int color) {
        TextView view = new TextView(getContext());
        view.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, px);
        view.setTextColor(color);
        view.setGravity(Gravity.CENTER);
        view.setIncludeFontPadding(false);
        return view;
    }

    private TextView key(String text, int w, Runnable action) {
        TextView view = label(w * 0.068f, Color.WHITE);
        view.setText(text);
        if (text.equals("⌫")) view.setContentDescription("Obriši");
        if (text.equals("?")) view.setContentDescription("Zaboravljen PIN");
        GradientDrawable mask = new GradientDrawable();
        mask.setCornerRadius(w * 0.08f);
        mask.setColor(Color.WHITE);
        view.setBackground(new RippleDrawable(ColorStateList.valueOf(0x5537E0C8), null, mask));
        view.setOnClickListener(v -> action.run());
        return view;
    }

    private void type(String digit) {
        if (blocked() > 0) return;
        if (digit == null) typed = typed.isEmpty() ? "" : typed.substring(0, typed.length() - 1);
        else if (typed.length() < Pin.LENGTH) typed += digit;
        refresh();
        if (typed.length() == Pin.LENGTH) {
            String value = typed;
            typed = "";
            // Prvo se iscrta cetvrta tacka, pa tek onda racuna otisak.
            postDelayed(() -> {
                refresh();
                entered.pin(value);
            }, 90);
        }
    }

    void ask(String name) {
        this.name = name;
        typed = "";
        refresh();
    }

    /** Kratka poruka u naslovu; ne brise cifre koje korisnik vec kuca. */
    void warn(String text) {
        warning = text;
        removeCallbacks(calm);
        postDelayed(calm, 1500);
        refresh();
    }

    void block(long until) {
        blockedUntil = until;
        refresh();
    }

    private long blocked() {
        return blockedUntil - SystemClock.elapsedRealtime();
    }

    private void refresh() {
        removeCallbacks(tick);
        long left = blocked();
        title.setText(left > 0 ? "Čekaj " + (left + 999) / 1000 + " s" : warning != null ? warning : name);
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < Pin.LENGTH; i++) out.append(i < typed.length() ? '●' : '○');
        dots.setText(out);
        if (left > 0) postDelayed(tick, 1000);
    }
}
