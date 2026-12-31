package ru.mobilemouse;

import android.app.Dialog;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import static ru.mobilemouse.Ui.*;

/** A scrollable native dialog. Stays usable in landscape and with larger system fonts. */
final class Sheet extends Dialog {
    private final Ui ui;
    private final LinearLayout body;

    Sheet(Ui ui, String title) {
        super(ui.context, android.R.style.Theme_Material_Dialog_NoActionBar);
        this.ui = ui;
        setTitle(title);
        setCanceledOnTouchOutside(true);
        Window window = getWindow();
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        window.setDimAmount(.58f);
        LinearLayout box = ui.column();
        box.setBackground(ui.panel(CARD, 26, LINE));
        box.setPadding(ui.dp(20), ui.dp(12), ui.dp(20), ui.dp(20));
        LinearLayout head = ui.row();
        head.addView(ui.text(title, 21, PAPER, true), ui.flex());
        head.addView(ui.iconAction(R.drawable.ic_close, "Закрыть", this::dismiss), ui.size(ui.dp(48), ui.dp(48)));
        box.addView(head);
        body = ui.column();
        ScrollView scroll = new ScrollView(ui.context);
        scroll.addView(body);
        box.addView(scroll);
        setContentView(box);
        resize();
    }

    void resize() {
        int width = ui.context.getResources().getConfiguration().screenWidthDp;
        getWindow().setLayout(ui.dp(Math.min(520, width - 16)), WindowManager.LayoutParams.WRAP_CONTENT);
        WindowManager.LayoutParams params = getWindow().getAttributes();
        params.y = ui.dp(8);
        getWindow().setAttributes(params);
    }

    void clear() { body.removeAllViews(); }

    void add(View view, int margin) {
        LinearLayout.LayoutParams lp = ui.size(FILL, WRAP);
        lp.topMargin = ui.dp(margin);
        body.addView(view, lp);
    }

    void note(String text) {
        TextView v = ui.text(text, 15, MUTED, false);
        v.setLineSpacing(0, 1.18f);
        add(v, 7);
    }

    void heading(String text) { add(ui.text(text, 16, PAPER, true), 16); }

    void button(String text, boolean primary, Runnable click) {
        TextView action = ui.action(text, primary, click);
        action.setSingleLine(false);
        action.setPadding(ui.dp(8), ui.dp(8), ui.dp(8), ui.dp(8));
        add(action, 14);
    }

    void showHelp() {
        heading("Первое подключение");
        note("Нажмите «Подключить» и выберите компьютер. Если его нет в списке, нажмите «Новый компьютер», разрешите видимость телефона и добавьте его в настройках Bluetooth на ПК.");
        heading("Клавиатура");
        note("Откройте поле ввода на компьютере и перейдите на вкладку «Клавиатура». РУС и ENG меняют подписи клавиш на телефоне. Выберите такой же язык на ПК. В Windows для этого нажмите «Win + Пробел».");
        heading("Сочетания клавиш");
        note("Нажмите Ctrl, Alt, Win или Shift, а затем нужную клавишу. Повторное нажатие снимает подсветку. Можно также удерживать клавишу одним пальцем и печатать другим. За кнопкой «#+=» находятся символы и F1–F12.");
        heading("Жесты");
        note("Один палец двигает курсор. Короткое касание одним пальцем заменяет левый клик, двумя — правый. Для двойного клика коснитесь дважды.");
        heading("Перетаскивание");
        note("Удерживайте левую кнопку и ведите по тачпаду другим пальцем. Отпустите кнопку, чтобы отпустить объект.");
        heading("Прокрутка");
        note("Ведите двумя пальцами вверх или вниз. Можно также провести по средней кнопке. Нажатие на неё заменяет клик колёсиком.");
        heading("Во время работы");
        note("Вкладки можно менять без повторного подключения. При сворачивании приложения мышь и клавиатура отключаются. После возврата приложение попробует восстановить связь.");
        button("Понятно", true, this::dismiss);
        show();
    }

    void showSettings(SharedPreferences prefs, Runnable update) {
        heading("Кнопки мыши");
        RadioGroup positions = new RadioGroup(getContext());
        positions.setOrientation(LinearLayout.HORIZONTAL);
        RadioButton above = positionOption("Над тачпадом", R.drawable.ic_buttons_above);
        RadioButton below = positionOption("Под тачпадом", R.drawable.ic_buttons_below);
        RadioGroup.LayoutParams first = new RadioGroup.LayoutParams(0, FILL, 1);
        first.setMarginEnd(ui.dp(10));
        positions.addView(above, first);
        positions.addView(below, new RadioGroup.LayoutParams(0, FILL, 1));
        positions.check(prefs.getBoolean(ControlPanel.BUTTONS_ABOVE, false) ? above.getId() : below.getId());
        positions.setOnCheckedChangeListener((group, id) -> {
            prefs.edit().putBoolean(ControlPanel.BUTTONS_ABOVE, id == above.getId()).apply();
            update.run();
        });
        add(positions, 10);

        int speed = prefs.getInt("speed", 100);
        TextView value = ui.text("Скорость курсора    " + speed + " %", 16, PAPER, true);
        add(value, 16);
        SeekBar slider = new SeekBar(getContext());
        slider.setContentDescription("Скорость курсора в процентах");
        slider.setMin(25);
        slider.setMax(300);
        slider.setProgress(speed);
        slider.setMinimumHeight(ui.dp(48));
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean user) {
                value.setText("Скорость курсора    " + progress + " %");
                if (user) {
                    prefs.edit().putInt("speed", progress).apply();
                    update.run();
                }
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        });
        add(slider, 4);
        toggle("Клик касанием", "tap", prefs, update);
        toggle("Естественная прокрутка", "natural", prefs, update);
        note("При естественной прокрутке содержимое на экране движется вслед за пальцами.");
        toggle("Вибрация при нажатии", "feedback", prefs, update);
        button("Готово", true, this::dismiss);
        show();
    }

    private RadioButton positionOption(String label, int icon) {
        RadioButton option = new RadioButton(getContext());
        option.setId(View.generateViewId());
        option.setButtonDrawable(null);
        option.setText(label);
        option.setTextSize(14);
        option.setGravity(Gravity.CENTER);
        option.setCompoundDrawablesWithIntrinsicBounds(0, icon, 0, 0);
        option.setCompoundDrawablePadding(ui.dp(5));
        int[] checked = {android.R.attr.state_checked};
        ColorStateList colors = new ColorStateList(new int[][]{checked, {}}, new int[]{BLUE, MUTED});
        option.setTextColor(colors);
        option.setCompoundDrawableTintList(colors);
        StateListDrawable background = new StateListDrawable();
        background.addState(checked, ui.panel(0xFF274A61, 14, BLUE));
        background.addState(new int[]{}, ui.ripple(KEY, 14));
        option.setBackground(background);
        option.setPadding(ui.dp(4), ui.dp(10), ui.dp(4), ui.dp(10));
        return option;
    }

    private void toggle(String label, String key, SharedPreferences prefs, Runnable update) {
        Switch toggle = new Switch(getContext());
        toggle.setText(label);
        toggle.setTextSize(16);
        toggle.setTextColor(PAPER);
        toggle.setMinHeight(ui.dp(48));
        toggle.setSwitchPadding(ui.dp(10));
        toggle.setChecked(prefs.getBoolean(key, true));
        toggle.setOnCheckedChangeListener((button, checked) -> {
            prefs.edit().putBoolean(key, checked).apply();
            update.run();
        });
        add(toggle, 10);
    }
}
