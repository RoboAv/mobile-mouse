package ru.mobilemouse;

import android.content.SharedPreferences;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.StateListDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

import static ru.mobilemouse.KeyboardReports.*;
import static ru.mobilemouse.Ui.*;

/** A direct HID keyboard. No IME, local text buffer or clipboard access. */
final class KeyboardPanel extends LinearLayout {
    private static final int PANEL = 0xff192434;
    private static final int LETTER = 0xff28384d;
    private final MainActivity activity;
    private final Ui ui;
    private final SharedPreferences preferences;
    private final Modifiers modifiers = new Modifiers();
    private final List<Key> buttons = new ArrayList<>();
    private HidSession link;
    private boolean russian, symbols, wide, capsLock;

    KeyboardPanel(MainActivity activity, Ui ui, SharedPreferences preferences) {
        super(activity);
        this.activity = activity;
        this.ui = ui;
        this.preferences = preferences;
        russian = preferences.getBoolean("russian", true);
        setMotionEventSplittingEnabled(true);
    }

    void setLink(HidSession session) {
        link = session;
        if (session == null) setCapsLock(false);
    }

    void setCapsLock(boolean enabled) {
        capsLock = enabled;
        refreshModifiers();
    }

    void cancel() {
        modifiers.clear();
        for (Key key : buttons) {
            key.pointer = -1;
            key.setPressed(false);
            key.refresh();
        }
    }

    void layoutFor(boolean horizontal) {
        wide = horizontal;
        setOrientation(wide ? HORIZONTAL : VERTICAL);
        rebuild();
    }

    private void rebuild() {
        cancel();
        if (link != null) link.releaseAll();
        buttons.clear();
        removeAllViews();
        LinearLayout tools = this, letters = this;
        if (wide) {
            tools = ui.column();
            letters = ui.column();
            LayoutParams side = new LayoutParams(0, FILL, .29f);
            side.rightMargin = ui.dp(8);
            addView(tools, side);
            addView(letters, new LayoutParams(0, FILL, .71f));
        }

        LinearLayout language = row(tools);
        language(language, "РУС", true);
        language(language, "ENG", false);
        LinearLayout pc = wide ? row(tools) : language;
        if (!wide) {
            TextView label = ui.single("На ПК", 13, MUTED, false);
            label.setGravity(Gravity.CENTER);
            pc.addView(label, new LayoutParams(0, FILL, 1.15f));
        }
        Key change = key(pc, "Win + Пробел", 0, 0, 2.15f, PANEL);
        change.setContentDescription("Переключить раскладку Windows, Win плюс пробел");
        change.setOnClickListener(v -> {
            if (link == null) activity.ensureConnection();
            else {
                tick();
                link.keyClick(0x2c, WIN);
            }
        });

        LinearLayout hot = row(tools);
        key(hot, "Esc", 0x29);
        key(hot, "Tab", 0x2b);
        if (wide) {
            key(hot, "Del", 0x4c);
            hot = row(tools);
        }
        modifier(hot, "Ctrl", 0, CTRL);
        modifier(hot, "Alt", 0, ALT);
        modifier(hot, "Win", 0, WIN);
        if (!wide) key(hot, "Del", 0x4c);

        LinearLayout arrows = row(tools);
        key(arrows, "Home", 0x4a);
        if (wide) {
            arrow(arrows, "Вверх", R.drawable.ic_up_arrow, 0x52);
            key(arrows, "End", 0x4d);
            arrows = row(tools);
        }
        arrow(arrows, "Влево", R.drawable.ic_left_arrow, 0x50);
        if (!wide) arrow(arrows, "Вверх", R.drawable.ic_up_arrow, 0x52);
        arrow(arrows, "Вниз", R.drawable.ic_down_arrow, 0x51);
        arrow(arrows, "Вправо", R.drawable.ic_right_arrow, 0x4f);
        if (!wide) key(arrows, "End", 0x4d);

        if (symbols) addSymbols(letters);
        else addLetters(letters);

        LinearLayout bottom = row(letters);
        Key layer = key(bottom, symbols ? (russian ? "АБВ" : "ABC") : "#+=", 0, 0, 1.5f, PANEL);
        layer.setContentDescription(symbols ? "Буквы" : "Символы и функциональные клавиши");
        layer.setOnClickListener(v -> { symbols = !symbols; rebuild(); });
        if (symbols) key(bottom, "PgUp", 0x4b);
        else characters(bottom, ",");
        key(bottom, russian ? "Пробел" : "Space", 0, 0x2c, 3.8f, LETTER);
        if (symbols) key(bottom, "PgDn", 0x4e);
        else characters(bottom, ".");
        key(bottom, "Enter", R.drawable.ic_enter, 0x28, 1.8f, BLUE);
        refreshModifiers();
    }

    private void addLetters(LinearLayout parent) {
        LinearLayout numbers = row(parent);
        if (!russian) key(numbers, "Caps", 0, 0x39, 1.5f, PANEL);
        characters(numbers, russian ? "ё1234567890" : "1234567890");
        characters(row(parent), russian ? "йцукенгшщзхъ" : "qwertyuiop");
        LinearLayout middle = row(parent);
        int indent = ui.dp(wide ? 16 : 9);
        middle.setPadding(indent, 0, indent, 0);
        characters(middle, russian ? "фывапролджэ" : "asdfghjkl");
        LinearLayout last = row(parent);
        modifier(last, "Shift", R.drawable.ic_shift, SHIFT);
        characters(last, russian ? "ячсмитьбю" : "zxcvbnm");
        backspace(last);
    }

    private void addSymbols(LinearLayout parent) {
        LinearLayout functions = row(parent);
        for (int i = 0; i < 12; i++) key(functions, "F" + (i + 1), 0x3a + i);
        characters(row(parent), russian ? "!\"№;%:?*()" : "!@#$%^&*()");
        characters(row(parent), russian ? "-_=+\\/" : "-_=+[]{}\\|");
        LinearLayout last = row(parent);
        modifier(last, "Shift", R.drawable.ic_shift, SHIFT);
        if (russian) {
            key(last, "Ins", 0x49);
            key(last, "Caps", 0x39);
            key(last, "PrtSc", 0x46);
        } else {
            characters(last, ";:'\"`~<>/?");
        }
        backspace(last);
    }

    private LinearLayout row(LinearLayout parent) {
        LinearLayout line = ui.row();
        parent.addView(line, new LayoutParams(FILL, 0, 1));
        return line;
    }

    private void language(LinearLayout line, String label, boolean ru) {
        Key key = key(line, label, 0, 0, 1, ru == russian ? BLUE : PANEL);
        key.setSelected(ru == russian);
        key.setContentDescription(ru ? "Русская раскладка на телефоне" : "Английская раскладка на телефоне");
        key.setOnClickListener(v -> {
            if (russian == ru) return;
            russian = ru;
            preferences.edit().putBoolean("russian", ru).apply();
            rebuild();
        });
    }

    private void characters(LinearLayout line, String chars) {
        for (char c : chars.toCharArray()) {
            Key button = key(line, String.valueOf(c), 0, KeyMap.usage(c, russian), 1, LETTER);
            button.extra = KeyMap.modifiers(c, russian);
            button.base = c;
            button.refresh();
        }
    }

    private void modifier(LinearLayout line, String name, int icon, int bit) {
        Key button = key(line, name, icon, 0, icon != 0 ? 1.45f : 1, PANEL);
        button.modifier = bit;
    }

    private void arrow(LinearLayout line, String name, int icon, int usage) {
        key(line, name, icon, usage, 1, PANEL);
    }

    private void backspace(LinearLayout line) {
        key(line, "Backspace", R.drawable.ic_backspace, 0x2a, 1.45f, PANEL);
    }

    private void key(LinearLayout line, String name, int usage) {
        key(line, name, 0, usage, 1, PANEL);
    }

    private Key key(LinearLayout line, String name, int icon, int usage, float weight, int color) {
        Key button = new Key(name, icon, usage, color);
        buttons.add(button);
        line.addView(button, new LayoutParams(0, FILL, weight));
        return button;
    }

    private void tick() {
        if (preferences.getBoolean("feedback", true))
            performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
    }

    private void refreshModifiers() {
        for (Key key : buttons) key.refresh();
    }

    private final class Key extends FrameLayout {
        final TextView caption;
        final int usage;
        int modifier, extra, pointer = -1;
        char base;

        Key(String label, int image, int usage, int color) {
            super(activity);
            this.usage = usage;
            setContentDescription(label);
            setFocusable(true);
            if (image == 0) {
                int size = label.length() == 1 ? 20 : label.matches("F[0-9]+|PgUp|PgDn") ? 13 : 15;
                int tint = color == BLUE ? INK : color == LETTER ? PAPER : BLUE;
                caption = ui.text(label, size, tint, false);
                caption.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
                caption.setGravity(Gravity.CENTER);
                caption.setMaxLines(1);
                caption.setAutoSizeTextTypeUniformWithConfiguration(9, size, 1, TypedValue.COMPLEX_UNIT_SP);
                addView(caption, FILL, FILL);
            } else {
                caption = null;
                ImageView icon = ui.icon(image, color == BLUE ? INK : BLUE);
                icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
                addView(icon, FILL, FILL);
            }
            int margin = ui.dp(wide ? 2 : 2.5f);
            setPadding(margin + ui.dp(1), margin, margin + ui.dp(1), margin);
            StateListDrawable backgrounds = new StateListDrawable();
            backgrounds.addState(new int[]{android.R.attr.state_pressed}, ui.panel(0xff3d6c89, 10, BLUE));
            if (color != BLUE) {
                backgrounds.addState(new int[]{android.R.attr.state_selected}, ui.panel(0xff284f69, 10, BLUE));
            }
            backgrounds.addState(new int[]{}, ui.panel(color, 10, 0));
            setBackground(new InsetDrawable(backgrounds, margin));
            // Focus navigation and accessibility services invoke a complete tap.
            setOnClickListener(v -> {
                if (modifier != 0) {
                    modifiers.press(modifier);
                    modifiers.release(modifier, false);
                } else if (link == null) {
                    activity.ensureConnection();
                    return;
                } else {
                    link.keyClick(usage, extra | modifiers.consume());
                }
                tick();
                refreshModifiers();
            });
        }

        void refresh() {
            if (modifier != 0) setSelected((modifiers.active() & modifier) != 0);
            if (usage == 0x39) setSelected(capsLock);
            if (base != 0) {
                boolean upper = (modifiers.active() & SHIFT) != 0;
                if (capsLock && Character.isLetter(base)) upper = !upper;
                char next = upper ? KeyMap.shifted(base, russian) : base;
                if (caption.getText().charAt(0) != next) {
                    caption.setText(String.valueOf(next));
                    setContentDescription(caption.getText());
                }
            }
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            if (modifier == 0 && (usage == 0 || link == null)) return super.onTouchEvent(event);
            int action = event.getActionMasked(), index = event.getActionIndex();
            if (action == MotionEvent.ACTION_DOWN) {
                pointer = event.getPointerId(index);
                setPressed(true);
                tick();
                if (modifier != 0) modifiers.press(modifier);
                else link.keyDown(usage, extra | modifiers.consume());
                refreshModifiers();
            } else if (pointer >= 0) {
                boolean cancelled = action == MotionEvent.ACTION_CANCEL;
                boolean lifted = (action == MotionEvent.ACTION_POINTER_UP || action == MotionEvent.ACTION_UP)
                        && event.getPointerId(index) == pointer;
                if (cancelled || lifted) {
                    pointer = -1;
                    setPressed(false);
                    if (modifier != 0) {
                        modifiers.release(modifier, cancelled);
                        refreshModifiers();
                    } else link.keyUp(usage);
                }
            }
            return true;
        }
    }
}
