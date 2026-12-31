package ru.mobilemouse;

import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import static ru.mobilemouse.Ui.*;

final class ControlPanel extends LinearLayout implements TouchEngine.Listener {
    private final MainActivity activity;
    private final Ui ui;
    private final SharedPreferences preferences;
    private final LinearLayout top, header, connection, keys;
    private final TextView name, status, action;
    private final ImageView badge;
    private final PadView pad;
    private final TouchEngine engine;
    private final Key left, right, wheel;
    private HidSession link;
    private int held;
    private boolean tapEnabled, natural, feedback;

    ControlPanel(MainActivity activity, Ui ui, SharedPreferences preferences) {
        super(activity);
        this.activity = activity;
        this.ui = ui;
        this.preferences = preferences;
        setOrientation(VERTICAL);
        setMotionEventSplittingEnabled(true);
        top = ui.column();
        header = ui.row();
        header.addView(ui.icon(R.drawable.ic_mark, BLUE), ui.size(ui.dp(30), ui.dp(30)));
        TextView title = ui.single(activity.getString(R.string.app_name), 22, PAPER, true);
        title.setPadding(ui.dp(11), 0, 0, 0);
        title.setLetterSpacing(-0.025f);
        header.addView(title, ui.flex());
        header.addView(ui.iconAction(R.drawable.ic_help, "Инструкция", activity::help), ui.size(ui.dp(48), ui.dp(48)));
        header.addView(ui.iconAction(R.drawable.ic_settings, "Настройки", activity::settings), ui.size(ui.dp(48), ui.dp(48)));
        top.addView(header);

        connection = ui.row();
        connection.setPadding(ui.dp(12), ui.dp(10), ui.dp(10), ui.dp(10));
        connection.setBackground(ui.panel(CARD, 22, LINE));
        badge = ui.icon(R.drawable.ic_bluetooth, BLUE);
        connection.addView(badge, ui.size(ui.dp(25), ui.dp(25)));
        LinearLayout labels = ui.column();
        labels.setPadding(ui.dp(10), 0, ui.dp(6), 0);
        name = ui.single("Bluetooth", 16, PAPER, true);
        status = ui.single("", 13, MUTED, false);
        status.setPadding(0, ui.dp(3), 0, 0);
        status.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        labels.addView(name);
        labels.addView(status);
        connection.addView(labels, ui.flex());
        action = ui.action("Подключить", true, activity::toggleConnection);
        connection.addView(action, ui.size(WRAP, WRAP));
        top.addView(connection);
        addView(top, ui.size(FILL, WRAP));

        engine = new TouchEngine(ui.density, this);
        pad = new PadView(ui, engine);
        pad.setOnClickListener(v -> {
            if (link != null) tap(MouseReports.LEFT);
            else activity.toggleConnection();
        });
        addView(pad);
        keys = ui.row();
        left = new Key(MouseReports.LEFT, R.drawable.ic_left, "Левая");
        right = new Key(MouseReports.RIGHT, R.drawable.ic_right, "Правая");
        wheel = new Key(MouseReports.MIDDLE, R.drawable.ic_wheel, null);
        keys.addView(left, new LayoutParams(0, FILL, 1));
        LayoutParams center = ui.size(ui.dp(68), FILL);
        center.setMargins(ui.dp(10), 0, ui.dp(10), 0);
        keys.addView(wheel, center);
        keys.addView(right, new LayoutParams(0, FILL, 1));
        addView(keys);
        layoutFor(getResources().getConfiguration());
        refreshSettings();
    }

    void layoutFor(Configuration config) {
        boolean wide = config.screenWidthDp >= 660 && config.screenWidthDp > config.screenHeightDp;
        boolean shortScreen = config.screenHeightDp < 540;
        int inset = ui.dp(shortScreen ? 10 : 16);
        int gap = ui.dp(shortScreen ? 8 : 14);
        setPadding(inset, ui.dp(shortScreen ? 4 : 8), inset, inset);
        top.setOrientation(wide ? HORIZONTAL : VERTICAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        header.setLayoutParams(wide ? new LayoutParams(0, FILL, 1) : ui.size(FILL, ui.dp(54)));
        connection.setLayoutParams(wide ? new LayoutParams(0, WRAP, 1.15f) : ui.size(FILL, WRAP));
        if (wide) ((LayoutParams)connection.getLayoutParams()).leftMargin = gap;
        else ((LayoutParams)connection.getLayoutParams()).topMargin = gap;
        action.setMaxWidth(ui.dp(Math.max(100, (wide ? config.screenWidthDp/2 : config.screenWidthDp) * .43f)));
        LayoutParams stretch = new LayoutParams(FILL, 0, 1);
        stretch.setMargins(0, gap, 0, gap);
        pad.setLayoutParams(stretch);
        keys.setLayoutParams(ui.size(FILL, ui.dp(shortScreen ? 64 : 94)));
        left.setOrientation(shortScreen ? HORIZONTAL : VERTICAL);
        right.setOrientation(shortScreen ? HORIZONTAL : VERTICAL);
    }

    void refreshSettings() {
        tapEnabled = preferences.getBoolean("tap", true);
        natural = preferences.getBoolean("natural", true);
        feedback = preferences.getBoolean("feedback", true);
        engine.setNaturalScroll(natural);
        engine.setTapEnabled(tapEnabled && held == 0);
        engine.setSensitivity(preferences.getInt("speed", 100) / 100f);
    }

    void display(HidSession active, String title, String subtitle, String button, boolean primary) {
        if (link != active) {
            cancelInput();
            link = active;
            pad.setOnline(active != null);
            setKeepScreenOn(active != null);
        }
        boolean connected = active != null;
        badge.setImageResource(connected ? R.drawable.ic_pc : R.drawable.ic_bluetooth);
        badge.setColorFilter(connected ? GREEN : BLUE);
        name.setText(title);
        status.setText(subtitle);
        status.setTextColor(connected ? GREEN : MUTED);
        action.setText(button);
        action.setTextColor(primary ? INK : BLUE);
        action.setBackground(ui.ripple(primary ? BLUE : KEY, 15));
    }

    void cancelInput() {
        pad.cancel();
        held = 0;
        left.clearPress();
        right.clearPress();
        wheel.clearPress();
        engine.setTapEnabled(tapEnabled);
        if (link != null) link.releaseAll();
    }

    private void tick() {
        if (feedback) performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
    }

    @Override public void move(int dx, int dy) { if (link != null) link.move(dx, dy); }
    @Override public void scroll(int wheel) { if (link != null) link.scroll(wheel); }
    @Override public void tap(int button) {
        if (link != null) {
            tick();
            link.click(button);
        }
    }

    private final class Key extends LinearLayout {
        final Drawable up, pushed;
        final ImageView icon;
        final int mask;
        int pointer = -1;
        float startY, lastY;
        boolean rolling;

        Key(int button, int resource, String label) {
            super(activity);
            mask = button;
            setOrientation(VERTICAL);
            setGravity(Gravity.CENTER);
            setFocusable(true);
            setContentDescription(label == null ? "Средняя кнопка. Ведите вверх или вниз для прокрутки."
                    : label + " кнопка мыши");
            up = ui.panel(KEY, 21, 0xFF304158);
            pushed = ui.panel(0xFF254F68, 21, BLUE);
            setBackground(up);
            icon = ui.icon(resource, BLUE);
            addView(icon, ui.size(ui.dp(28), ui.dp(28)));
            if (label != null) {
                TextView text = ui.single(label, 15, PAPER, true);
                text.setPadding(ui.dp(3), ui.dp(5), ui.dp(3), 0);
                addView(text, ui.size(WRAP, WRAP));
            }
            setOnClickListener(v -> {
                if (link != null) tap(mask);
                else activity.toggleConnection();
            });
        }

        void clearPress() {
            pointer = -1;
            setBackground(up);
            setPressed(false);
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            if (link == null) return super.onTouchEvent(event);
            int action = event.getActionMasked();
            int index = event.getActionIndex();
            if (action == MotionEvent.ACTION_DOWN) {
                pointer = event.getPointerId(index);
                setBackground(pushed);
                setPressed(true);
                engine.setTapEnabled(false);
                held |= mask;
                if (mask == MouseReports.MIDDLE) {
                    startY = lastY = event.getY(index);
                    rolling = false;
                } else {
                    tick();
                    link.press(mask);
                }
            } else if (pointer != -1) {
                boolean cancelled = action == MotionEvent.ACTION_CANCEL;
                boolean lifted = (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_POINTER_UP)
                        && event.getPointerId(index) == pointer;
                if (mask == MouseReports.MIDDLE && !cancelled) {
                    int i = event.findPointerIndex(pointer);
                    if (i >= 0) {
                        float y = event.getY(i);
                        if (Math.abs(y - startY) > ui.dp(5)) rolling = true;
                        int delta = (int)((y - lastY) / ui.dp(12));
                        if (delta != 0) {
                            lastY += delta * ui.dp(12);
                            scroll(natural ? delta : -delta);
                        }
                    }
                }
                if (cancelled || lifted) {
                    if (mask != MouseReports.MIDDLE) link.release(mask);
                    else if (!cancelled && !rolling) performClick();
                    held &= ~mask;
                    engine.setTapEnabled(tapEnabled && held == 0);
                    clearPress();
                }
            }
            return true;
        }
    }
}
