package com.basa.bashgram;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.text.InputFilter;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Lista dugmadi preko cijelog ekrana: meni, ponuda azuriranja i poruke o gresci. */
final class Panel extends ScrollView {
    private final LinearLayout list;
    private final int dp;

    Panel(Context context, String title) {
        super(context);
        dp = Math.max(1, Math.round(getResources().getDisplayMetrics().density));
        setBackgroundColor(Color.BLACK);
        setVerticalScrollBarEnabled(false);
        setClickable(true);
        setFillViewport(true);
        list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setGravity(Gravity.CENTER);
        int side = Math.round(getResources().getDisplayMetrics().widthPixels * 0.11f);
        int end = Math.round(getResources().getDisplayMetrics().heightPixels * 0.15f);
        list.setPadding(side, end, side, end);
        addView(list, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        text(title, 17, Color.WHITE);
    }

    TextView text(String value, int sp, int color) {
        TextView view = new TextView(getContext());
        view.setText(value);
        view.setTextSize(sp);
        view.setTextColor(color);
        view.setGravity(Gravity.CENTER);
        view.setPadding(4 * dp, 0, 4 * dp, 8 * dp);
        list.addView(view, new LinearLayout.LayoutParams(-1, -2));
        return view;
    }

    TextView note(String value) {
        return text(value, 13, 0xFFAEB7CC);
    }

    EditText input(String hint) {
        EditText view = new EditText(getContext());
        view.setHint(hint);
        view.setTextSize(15);
        view.setTextColor(Color.WHITE);
        view.setHintTextColor(0xFF7F889C);
        view.setGravity(Gravity.CENTER);
        view.setMaxLines(3);
        view.setFilters(new InputFilter[] {new InputFilter.LengthFilter(200)});
        GradientDrawable shape = new GradientDrawable();
        shape.setCornerRadius(24 * dp);
        shape.setColor(0xFF1B2233);
        view.setBackground(shape);
        view.setPadding(14 * dp, 10 * dp, 14 * dp, 10 * dp);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = 6 * dp;
        list.addView(view, lp);
        return view;
    }

    Panel button(String label, boolean main, Runnable action) {
        TextView view = new TextView(getContext());
        view.setText(label);
        view.setTextSize(15);
        view.setTextColor(main ? 0xFF06251F : Color.WHITE);
        view.setGravity(Gravity.CENTER);
        view.setMinHeight(48 * dp);
        view.setPadding(12 * dp, 6 * dp, 12 * dp, 6 * dp);
        GradientDrawable shape = new GradientDrawable();
        shape.setCornerRadius(24 * dp);
        shape.setColor(main ? Hud.ACCENT : 0xFF1B2233);
        view.setBackground(new RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), shape, null));
        view.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = 6 * dp;
        list.addView(view, lp);
        return this;
    }
}
