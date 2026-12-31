package ru.mobilemouse;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothClass;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static ru.mobilemouse.Ui.*;

@SuppressLint("MissingPermission")
public final class MainActivity extends Activity implements HidSession.Listener {
    private static final int CONNECT = 10, ADVERTISE = 11, ENABLE = 12, DISCOVERABLE = 13;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable visibilityExpired = this::refreshPicker;
    private Ui ui;
    private ControlPanel panel;
    private Sheet picker, details;
    private SharedPreferences prefs;
    private BluetoothAdapter adapter;
    private HidSession session;
    private BluetoothDevice target;
    private boolean started, requested, ready, connected;
    private boolean closing, pendingPair;
    private Set<BluetoothDevice> previousBonds = Collections.emptySet();
    private int systemPrompt;
    private long visibleUntil;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        ui = new Ui(this);
        prefs = getSharedPreferences("mouse", MODE_PRIVATE);
        BluetoothManager manager = getSystemService(BluetoothManager.class);
        adapter = manager == null ? null : manager.getAdapter();
        panel = new ControlPanel(this, ui, prefs);
        FrameLayout root = new FrameLayout(this);
        root.setMotionEventSplittingEnabled(true);
        root.addView(panel, FILL, FILL);
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((view, insets) -> {
                android.graphics.Insets edges = insets.getInsets(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                view.setPadding(edges.left, edges.top, edges.right, edges.bottom);
                return insets;
            });
        }
        setContentView(root);
        showOffline();
    }

    @Override public void onConfigurationChanged(Configuration config) {
        super.onConfigurationChanged(config);
        panel.cancelInput();
        panel.layoutFor(config);
        if (picker != null) picker.resize();
        if (details != null) details.resize();
    }

    @Override protected void onStart() {
        super.onStart();
        started = true;
        IntentFilter events = new IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED);
        events.addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED);
        // Bluetooth broadcasts may come from the separate Bluetooth system process.
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(changes, events, RECEIVER_EXPORTED);
        else registerReceiver(changes, events);
        if (requested && systemPrompt == 0) prepare();
    }

    @Override protected void onStop() {
        started = false;
        unregisterReceiver(changes);
        closeProfile();
        super.onStop();
    }

    @Override protected void onDestroy() {
        dismissPicker();
        if (details != null) details.dismiss();
        super.onDestroy();
    }

    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (!focus && panel != null) panel.cancelInput();
    }

    void settings() {
        details = new Sheet(ui, "Настройки");
        details.showSettings(prefs, panel::refreshSettings);
    }

    void help() {
        details = new Sheet(ui, "Как пользоваться");
        details.showHelp();
    }

    private void showOffline() {
        panel.display(null, "Bluetooth", "Не подключено", "Подключить", true);
    }

    private void closeProfile() {
        showOffline();
        if (session != null) {
            closing = true;
            session.close(() -> {
                closing = false;
                prepare();
            });
            session = null;
        }
        ready = connected = false;
        main.removeCallbacks(visibilityExpired);
    }

    private void stopMouse() {
        requested = false;
        target = null;
        visibleUntil = 0;
        pendingPair = false;
        previousBonds = Collections.emptySet();
        dismissPicker();
        closeProfile();
    }

    void toggleConnection() {
        if (requested) {
            stopMouse();
            return;
        }
        ensureConnection();
    }

    void ensureConnection() {
        if (requested) return;
        requested = true;
        prepare();
    }

    private boolean permitted(String permission) {
        return Build.VERSION.SDK_INT < 31 || checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
    }

    private void prepare() {
        if (!started || !requested || closing || systemPrompt != 0 || session != null) return;
        if (adapter == null) {
            onFailure("На этом устройстве нет доступного адаптера Bluetooth.");
            return;
        }
        panel.display(null, "Bluetooth", "Подготовка…", "Отмена", false);
        if (!permitted(Manifest.permission.BLUETOOTH_CONNECT)) {
            systemPrompt = CONNECT;
            requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT}, CONNECT);
            return;
        }
        try {
            if (!adapter.isEnabled()) {
                prompt(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE), ENABLE);
                return;
            }
            session = new HidSession(this, adapter, this);
            if (target == null) session.allowNewPairing(visibleUntil, previousBonds);
            session.open();
        } catch (SecurityException ex) {
            permissionError();
        }
    }

    private void prompt(Intent intent, int code) {
        try {
            systemPrompt = code;
            startActivityForResult(intent, code);
        } catch (RuntimeException e) {
            systemPrompt = 0;
            onFailure("Не удалось открыть запрос Android. Проверьте системные настройки Bluetooth.");
        }
    }

    @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        if (code != CONNECT && code != ADVERTISE) return;
        systemPrompt = 0;
        if (!requested) return;
        if (results.length == 0 || results[0] != PackageManager.PERMISSION_GRANTED) {
            permissionError();
        } else if (code == ADVERTISE) {
            if (session != null && ready) pair();
            else {
                pendingPair = true;
                prepare();
            }
        } else prepare();
    }

    private void permissionError() {
        stopMouse();
        Sheet dialog = new Sheet(ui, "Нет разрешения");
        details = dialog;
        dialog.note("В настройках приложения откройте «Разрешения» и разрешите доступ к устройствам поблизости.");
        dialog.button("Открыть настройки", true, () -> {
            dialog.dismiss();
            launch(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())));
        });
        dialog.show();
    }

    private void pair() {
        if (session == null || !ready || target != null) return;
        if (!permitted(Manifest.permission.BLUETOOTH_ADVERTISE)) {
            systemPrompt = ADVERTISE;
            requestPermissions(new String[]{Manifest.permission.BLUETOOTH_ADVERTISE}, ADVERTISE);
            return;
        }
        try {
            previousBonds = new HashSet<>(adapter.getBondedDevices());
        } catch (SecurityException e) {
            permissionError();
            return;
        }
        prompt(new Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE)
                .putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 120), DISCOVERABLE);
    }

    @Override protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (code != ENABLE && code != DISCOVERABLE) return;
        systemPrompt = 0;
        if (!requested) return;
        if (code == ENABLE && result != RESULT_OK) {
            stopMouse();
            return;
        }
        if (code == DISCOVERABLE) {
            if (result > 0) {
                visibleUntil = SystemClock.elapsedRealtime() + result * 1000L;
                if (session != null) session.allowNewPairing(visibleUntil, previousBonds);
            } else toast("Видимость телефона не включена");
        }
        prepare();
        refreshPicker();
    }

    private final BroadcastReceiver changes = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (!requested || systemPrompt != 0) return;
            try {
                if (BluetoothAdapter.ACTION_STATE_CHANGED.equals(intent.getAction())) {
                    if (adapter.getState() == BluetoothAdapter.STATE_OFF) {
                        stopMouse();
                        toast("Bluetooth выключен");
                    }
                } else refreshPicker();
            } catch (SecurityException e) { permissionError(); }
        }
    };

    @Override public void onReady() {
        ready = true;
        if (target != null) {
            session.connect(target);
        } else {
            panel.display(null, "Bluetooth", "Выберите ПК", "Отмена", false);
            if (picker == null) {
                Sheet dialog = new Sheet(ui, "Выберите компьютер");
                picker = dialog;
                dialog.setOnDismissListener(ignored -> {
                    if (picker == dialog) stopMouse();
                });
                dialog.show();
            }
            refreshPicker();
            if (pendingPair) {
                pendingPair = false;
                pair();
            }
        }
    }

    private void dismissPicker() {
        if (picker != null) {
            Sheet old = picker;
            picker = null;
            old.dismiss();
        }
    }

    private void refreshPicker() {
        if (picker == null || !ready || target != null || !started) return;
        try {
            picker.clear();
            main.removeCallbacks(visibilityExpired);
            long remaining = visibleUntil - SystemClock.elapsedRealtime();
            if (remaining > 0) {
                String phone = adapter.getName();
                picker.heading(phone == null ? "Телефон виден по Bluetooth" : "Ищите «" + phone + "»");
                picker.note("На ПК откройте настройки Bluetooth, добавьте телефон и подтвердите код на обоих устройствах. Если подключение не произойдёт автоматически, выберите ПК ниже.");
                main.postDelayed(visibilityExpired, remaining);
            }
            List<BluetoothDevice> list = new ArrayList<>(adapter.getBondedDevices());
            String last = prefs.getString("last", "");
            // Prioritize computers but keep devices with missing or unusual Bluetooth classes selectable.
            List<BluetoothDevice> computers = new ArrayList<>(), other = new ArrayList<>();
            for (BluetoothDevice device : list) {
                BluetoothClass cls = device.getBluetoothClass();
                if (last.equals(device.getAddress())) computers.add(0, device);
                else if (cls != null && cls.getMajorDeviceClass() == BluetoothClass.Device.Major.COMPUTER)
                    computers.add(device);
                else other.add(device);
            }
            if (list.isEmpty() && remaining <= 0) {
                picker.note("Нет сопряжённых устройств. Сделайте телефон видимым на две минуты и добавьте его через Bluetooth на компьютере.");
            }
            if (!computers.isEmpty()) {
                picker.heading("Сопряжённые устройства");
                for (BluetoothDevice device : computers) deviceRow(device, last, true);
            }
            if (remaining <= 0) picker.button("Новый компьютер", true, this::pair);
            else picker.button("Обновить список", false, this::refreshPicker);
            if (!other.isEmpty()) {
                picker.heading(computers.isEmpty() ? "Сопряжённые устройства" : "Другие устройства");
                for (BluetoothDevice device : other) deviceRow(device, last, false);
            }
            picker.button("Настройки Bluetooth", false, () -> launch(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)));
        } catch (SecurityException e) { permissionError(); }
    }

    private void deviceRow(BluetoothDevice device, String last, boolean computer) {
        LinearLayout row = ui.row();
        row.setPadding(ui.dp(13), ui.dp(12), ui.dp(11), ui.dp(12));
        row.setBackground(ui.ripple(KEY, 16));
        row.addView(ui.icon(computer ? R.drawable.ic_pc : R.drawable.ic_bluetooth, BLUE), ui.size(ui.dp(23), ui.dp(23)));
        LinearLayout labels = ui.column();
        labels.setPadding(ui.dp(12), 0, ui.dp(6), 0);
        labels.addView(ui.single(deviceName(device), 16, PAPER, true));
        TextView info = ui.single(last.equals(device.getAddress()) ? "Последнее подключение" : device.getAddress(),
                13, MUTED, false);
        info.setPadding(0, ui.dp(3), 0, 0);
        labels.addView(info);
        row.addView(labels, ui.flex());
        row.addView(ui.icon(R.drawable.ic_forward, MUTED), ui.size(ui.dp(18), ui.dp(18)));
        row.setFocusable(true);
        row.setOnClickListener(v -> {
            if (!ready || target != null) return;
            target = device;
            dismissPicker();
            session.connect(device);
        });
        picker.add(row, 10);
    }

    private String deviceName(BluetoothDevice device) {
        try {
            String name = device.getName();
            if (name != null && !name.trim().isEmpty()) return name;
        } catch (SecurityException ignored) {}
        return "Компьютер";
    }

    @Override public void onConnecting(BluetoothDevice device) {
        target = device;
        visibleUntil = 0;
        previousBonds = Collections.emptySet();
        main.removeCallbacks(visibilityExpired);
        dismissPicker();
        panel.display(null, deviceName(device), "Подключение…", "Отмена", false);
    }

    @Override public void onConnected(BluetoothDevice device) {
        connected = true;
        target = device;
        visibleUntil = 0;
        dismissPicker();
        prefs.edit().putString("last", device.getAddress()).apply();
        panel.display(session, deviceName(device), "Подключено", "Отключить", false);
    }

    @Override public void onCapsLockChanged(boolean enabled) {
        panel.setCapsLock(enabled);
    }

    @Override public void onFailure(String message) {
        boolean wasConnected = connected;
        stopMouse();
        if (!started) return;
        if (details != null) details.dismiss();
        Sheet dialog = new Sheet(ui, wasConnected ? "Связь прервана" : "Нет подключения");
        details = dialog;
        dialog.note(message);
        if (adapter != null) {
            dialog.button("Повторить", true, () -> {
                dialog.dismiss();
                toggleConnection();
            });
            dialog.button("Настройки Bluetooth", false, () -> {
                dialog.dismiss();
                launch(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));
            });
        }
        dialog.show();
    }

    private void toast(String message) { Toast.makeText(this, message, Toast.LENGTH_LONG).show(); }

    private void launch(Intent intent) {
        try { startActivity(intent); }
        catch (RuntimeException e) { toast("Откройте настройки вручную"); }
    }
}
