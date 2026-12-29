package com.basa.bashgram;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** Tanki prsten ucitavanja uz ivicu, tri tacke i naziv sekcije koji se kratko pojavi. */
final class Hud extends View {
    static final int ACCENT = 0xFF37E0C8;
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float dp;
    private int progress = -1;
    private int section = -1;
    private String label;
    private final Runnable hide = () -> {
        label = null;
        invalidate();
    };

    Hud(Context context) {
        super(context);
        dp = getResources().getDisplayMetrics().density;
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(3 * dp);
        ring.setStrokeCap(Paint.Cap.ROUND);
        ring.setColor(ACCENT);
        text.setColor(0xFFFFFFFF);
        text.setTextSize(15 * dp);
        text.setTextAlign(Paint.Align.CENTER);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    void progress(int value) {
        int next = value >= 100 ? -1 : value;
        if (next == progress) return;
        progress = next;
        invalidate();
    }

    void flash(int section, String label) {
        this.section = section;
        this.label = label;
        removeCallbacks(hide);
        postDelayed(hide, 900);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), m = 3 * dp;
        if (progress >= 0) c.drawArc(m, m, w - m, h - m, -90, Math.max(8, progress * 3.6f), false, ring);
        if (label == null) return;
        float half = Math.max(text.measureText(label) / 2, 22 * dp) + 14 * dp;
        float cy = h / 2;
        fill.setColor(0xE6101626);
        c.drawRoundRect(w / 2 - half, cy - 24 * dp, w / 2 + half, cy + 24 * dp, 24 * dp, 24 * dp, fill);
        c.drawText(label, w / 2, cy + (section >= 0 ? 0 : 5 * dp), text);
        if (section < 0) return;
        for (int i = 0; i < 3; i++) {
            fill.setColor(i == section ? ACCENT : 0xFF55607A);
            c.drawCircle(w / 2 + (i - 1) * 10 * dp, cy + 12 * dp, 2.5f * dp, fill);
        }
    }
}
