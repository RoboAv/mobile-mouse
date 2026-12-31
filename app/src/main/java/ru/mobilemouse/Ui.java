package ru.mobilemouse;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Shared dimensions, colours and small controls for the touchpad and dialogs. */
final class Ui {
    static final int PAPER = 0xFFF2F6FC, MUTED = 0xFFA3B0C4, BLUE = 0xFF8DDCFF;
    static final int CARD = 0xFF171F2C, LINE = 0xFF293547, KEY = 0xFF202C3D;
    static final int GREEN = 0xFF75E3BC, INK = 0xFF0A2130;
    static final int FILL = LinearLayout.LayoutParams.MATCH_PARENT;
    static final int WRAP = LinearLayout.LayoutParams.WRAP_CONTENT;
    final Context context;
    final float density;

    Ui(Context context) {
        this.context = context;
        density = context.getResources().getDisplayMetrics().density;
    }

    int dp(float value) { return Math.round(density * value); }

    LinearLayout.LayoutParams size(int width, int height) {
        return new LinearLayout.LayoutParams(width, height);
    }

    LinearLayout.LayoutParams flex() {
        return new LinearLayout.LayoutParams(0, WRAP, 1);
    }

    LinearLayout row() {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMotionEventSplittingEnabled(true);
        return row;
    }

    LinearLayout column() {
        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setMotionEventSplittingEnabled(true);
        return column;
    }

    GradientDrawable panel(int color, int radius, int stroke) {
        GradientDrawable shape = new GradientDrawable();
        shape.setCornerRadius(dp(radius));
        shape.setColor(color);
        if (stroke != 0) shape.setStroke(Math.max(1, dp(1)), stroke);
        return shape;
    }

    Drawable ripple(int color, int radius) {
        return new RippleDrawable(ColorStateList.valueOf(0x338DDCFF),
                panel(color, radius, 0), panel(0xFFFFFFFF, radius, 0));
    }

    TextView text(String value, int sp, int color, boolean medium) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextSize(sp);
        view.setTextColor(color);
        view.setIncludeFontPadding(false);
        view.setGravity(Gravity.CENTER_VERTICAL);
        if (medium) view.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return view;
    }

    TextView single(String value, int sp, int color, boolean medium) {
        TextView view = text(value, sp, color, medium);
        view.setSingleLine(true);
        view.setEllipsize(TextUtils.TruncateAt.END);
        return view;
    }

    TextView action(String value, boolean primary, Runnable click) {
        TextView view = single(value, 15, primary ? INK : BLUE, true);
        view.setBackground(ripple(primary ? BLUE : KEY, 15));
        view.setGravity(Gravity.CENTER);
        view.setPadding(dp(13), 0, dp(13), 0);
        view.setMinHeight(dp(48));
        view.setFocusable(true);
        view.setOnClickListener(v -> click.run());
        return view;
    }

    ImageView icon(int resource, int color) {
        ImageView view = new ImageView(context);
        view.setImageResource(resource);
        view.setScaleType(ImageView.ScaleType.FIT_CENTER);
        view.setColorFilter(color);
        view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return view;
    }

    ImageView iconAction(int resource, String description, Runnable click) {
        ImageView view = icon(resource, MUTED);
        view.setPadding(dp(12), dp(12), dp(12), dp(12));
        view.setContentDescription(description);
        view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        view.setBackground(ripple(0, 24));
        view.setOnClickListener(v -> click.run());
        view.setFocusable(true);
        return view;
    }
}
