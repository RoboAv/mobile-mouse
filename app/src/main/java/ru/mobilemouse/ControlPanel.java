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
    static final String BUTTONS_ABOVE = "buttonsAbove";
    private final MainActivity activity;
    private final Ui ui;
    private final SharedPreferences preferences;
    private final LinearLayout top, header, connection, keys, tabs, padTab, keyboardTab;
    private final ImageView brand;
    private final KeyboardPanel keyboard;
    private final TextView title, name, status, action;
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
        brand = ui.icon(R.drawable.ic_mark, BLUE);
        header.addView(brand, ui.size(ui.dp(30), ui.dp(30)));
        title = ui.single(activity.getString(R.string.app_name), 22, PAPER, true);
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

        tabs = ui.row();
        tabs.setPadding(ui.dp(4), ui.dp(4), ui.dp(4), ui.dp(4));
        tabs.setBackground(ui.panel(CARD, 17, LINE));
        padTab = tab("Тачпад", R.drawable.ic_touchpad, false);
        keyboardTab = tab("Клавиатура", R.drawable.ic_keyboard, true);
        addView(tabs);

        engine = new TouchEngine(ui.density, this);
        pad = new PadView(ui, engine);
        pad.setOnClickListener(v -> {
            if (link != null) tap(MouseReports.LEFT);
            else activity.ensureConnection();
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
        keyboard = new KeyboardPanel(activity, ui, preferences);
        addView(keyboard);
        layoutFor(getResources().getConfiguration());
        refreshSettings();
        switchTab(false);
    }

    private LinearLayout tab(String label, int drawable, boolean typing) {
        LinearLayout tab = ui.row();
        tab.setGravity(Gravity.CENTER);
        tab.setFocusable(true);
        tab.setContentDescription(label);
        tab.addView(ui.icon(drawable, BLUE), ui.size(ui.dp(21), ui.dp(21)));
        TextView text = ui.single(label, 15, PAPER, true);
        text.setPadding(ui.dp(7), 0, 0, 0);
        text.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        tab.addView(text, ui.size(WRAP, WRAP));
        tab.setOnClickListener(v -> switchTab(typing));
        tabs.addView(tab, new LayoutParams(0, FILL, 1));
        return tab;
    }

    private void styleTab(LinearLayout tab, boolean selected) {
        tab.setSelected(selected);
        tab.setBackground(ui.ripple(selected ? 0xFF274A61 : 0, 13));
        ((ImageView) tab.getChildAt(0)).setColorFilter(selected ? BLUE : MUTED);
        ((TextView) tab.getChildAt(1)).setTextColor(selected ? PAPER : MUTED);
    }

    private void switchTab(boolean typing) {
        if ((typing ? keyboardTab : padTab).isSelected()) return;
        cancelInput();
        styleTab(padTab, !typing);
        styleTab(keyboardTab, typing);
        pad.setVisibility(typing ? GONE : VISIBLE);
        keys.setVisibility(typing ? GONE : VISIBLE);
        keyboard.setVisibility(typing ? VISIBLE : GONE);
    }

    void layoutFor(Configuration config) {
        boolean wide = config.screenWidthDp >= 560 && config.screenWidthDp > config.screenHeightDp;
        boolean shortScreen = config.screenHeightDp < 630;
        int inset = ui.dp(shortScreen ? 10 : 14);
        int gap = ui.dp(shortScreen ? 7 : 12);
        setPadding(inset, ui.dp(shortScreen ? 4 : 8), inset, inset);
        top.setOrientation(wide ? HORIZONTAL : VERTICAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        // On a horizontal phone use the title space for tabs, leaving room for all rows.
        brand.setVisibility(wide ? GONE : VISIBLE);
        title.setVisibility(wide ? GONE : VISIBLE);
        if (tabs.getParent() != (wide ? header : this)) {
            ((LinearLayout) tabs.getParent()).removeView(tabs);
            if (wide) header.addView(tabs, 0);
            else addView(tabs, 1);
        }
        LayoutParams tabSize = wide ? new LayoutParams(0, ui.dp(50), 1) : ui.size(FILL, ui.dp(50));
        if (!wide) tabSize.topMargin = gap;
        tabs.setLayoutParams(tabSize);
        boolean narrow = wide && config.screenWidthDp < 755;
        for (int i = 0; i < tabs.getChildCount(); i++) {
            LinearLayout tab = (LinearLayout) tabs.getChildAt(i);
            tab.getChildAt(0).setVisibility(narrow ? GONE : VISIBLE);
            TextView label = (TextView) tab.getChildAt(1);
            label.setPadding(narrow ? 0 : ui.dp(7), 0, 0, 0);
            label.setTextSize(narrow ? 13 : 15);
        }
        header.setLayoutParams(wide ? new LayoutParams(0, FILL, 1.1f) : ui.size(FILL, ui.dp(50)));
        connection.setLayoutParams(wide ? new LayoutParams(0, WRAP, 1) : ui.size(FILL, WRAP));
        int vertical = ui.dp(shortScreen ? 5 : 10);
        connection.setPadding(ui.dp(12), vertical, ui.dp(10), vertical);
        if (wide) ((LayoutParams)connection.getLayoutParams()).leftMargin = gap;
        else ((LayoutParams)connection.getLayoutParams()).topMargin = gap;
        action.setMaxWidth(ui.dp(Math.max(100, (wide ? config.screenWidthDp/2 : config.screenWidthDp) * .43f)));
        LayoutParams stretch = new LayoutParams(FILL, 0, 1);
        stretch.topMargin = gap;
        pad.setLayoutParams(stretch);
        LayoutParams lines = new LayoutParams(FILL, 0, 1);
        lines.setMargins(-ui.dp(2), gap, -ui.dp(2), 0);
        keyboard.setLayoutParams(lines);
        keyboard.layoutFor(wide);
        LayoutParams keyRow = ui.size(FILL, ui.dp(shortScreen ? 64 : 94));
        keyRow.topMargin = gap;
        keys.setLayoutParams(keyRow);
        left.setOrientation(shortScreen ? HORIZONTAL : VERTICAL);
        right.setOrientation(shortScreen ? HORIZONTAL : VERTICAL);
    }

    void refreshSettings() {
        boolean above = preferences.getBoolean(BUTTONS_ABOVE, false);
        if (above != (indexOfChild(keys) < indexOfChild(pad))) {
            cancelInput();
            removeView(keys);
            addView(keys, indexOfChild(pad) + (above ? 0 : 1));
        }
        tapEnabled = preferences.getBoolean("tap", true);
        natural = preferences.getBoolean("natural", true);
        feedback = preferences.getBoolean("feedback", true);
        engine.setNaturalScroll(natural);
        engine.setTapEnabled(tapEnabled && held == 0);
        engine.setSensitivity(preferences.getInt("speed", 100) / 100f);
    }

    void setCapsLock(boolean enabled) { keyboard.setCapsLock(enabled); }

    void display(HidSession active, String title, String subtitle, String button, boolean primary) {
        if (link != active) {
            cancelInput();
            link = active;
            keyboard.setLink(active);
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
        keyboard.cancel();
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
                else activity.ensureConnection();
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
