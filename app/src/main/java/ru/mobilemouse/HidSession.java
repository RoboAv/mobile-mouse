package ru.mobilemouse;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothHidDevice;
import android.bluetooth.BluetoothHidDeviceAppSdpSettings;
import android.bluetooth.BluetoothProfile;
import android.content.Context;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.SystemClock;

import java.util.Collections;
import java.util.Set;

/** Owns one registration. The worker serializes Bluetooth IPC, protocol changes and input. */
@SuppressLint("MissingPermission") // The activity requests permissions before opening the profile.
final class HidSession {
    interface Listener {
        void onReady();
        void onConnecting(BluetoothDevice host);
        void onConnected(BluetoothDevice host);
        void onCapsLockChanged(boolean enabled);
        void onFailure(String message);
    }

    private static final int HID = BluetoothProfile.HID_DEVICE;
    private static final String PROFILE_ERROR =
            "Профиль Bluetooth HID недоступен. Закройте другие приложения Bluetooth-мыши или клавиатуры и проверьте поддержку HID Device на телефоне.";
    private static final String LINK_ERROR =
            "Не удалось подключиться. Проверьте Bluetooth на компьютере. Если телефон уже был сопряжён, удалите пару на обоих устройствах и добавьте телефон с ПК через «Новый компьютер» в приложении.";
    private final Context context;
    private final BluetoothAdapter adapter;
    private final Listener listener;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final HandlerThread thread = new HandlerThread("Mouse HID");
    private final Handler worker;
    private final MouseReports mouse = new MouseReports(data -> send(MouseReports.ID, data));
    private final KeyboardReports keyboard = new KeyboardReports(data -> send(KeyboardReports.ID, data));
    private final Runnable profileTimeout = () -> fail(PROFILE_ERROR);
    private final Runnable linkTimeout = () -> fail(LINK_ERROR);
    private volatile boolean closed;
    // The following state is confined to the HID worker.
    private BluetoothHidDevice hid;
    private BluetoothDevice peer;
    private boolean registering, ready, connected, failed;
    private long acceptUntil;
    private Set<BluetoothDevice> alreadyPaired = Collections.emptySet();

    HidSession(Context context, BluetoothAdapter adapter, Listener listener) {
        this.context = context.getApplicationContext();
        this.adapter = adapter;
        this.listener = listener;
        thread.start();
        worker = new Handler(thread.getLooper());
    }

    private void run(Runnable task) {
        worker.post(() -> {
            if (closed || failed) return;
            try {
                task.run();
            } catch (SecurityException e) {
                fail("Разрешите приложению доступ к устройствам поблизости.");
            } catch (RuntimeException e) {
                fail("Сбой Bluetooth. Проверьте, включён ли Bluetooth, и повторите попытку.");
            }
        });
    }

    private void notifyUi(Runnable task) {
        ui.post(() -> { if (!closed) task.run(); });
    }

    private void fail(String message) {
        if (closed || failed) return;
        failed = true;
        notifyUi(() -> listener.onFailure(message));
    }

    void open() {
        run(() -> {
            worker.postDelayed(profileTimeout, 8000);
            if (!adapter.getProfileProxy(context, service, HID)) fail(PROFILE_ERROR);
        });
    }

    private final BluetoothProfile.ServiceListener service = new BluetoothProfile.ServiceListener() {
        @Override public void onServiceConnected(int profile, BluetoothProfile proxy) {
            // A bind can complete after the activity was closed. Always return a late proxy.
            if (!worker.post(() -> {
                if (closed || failed || hid != null) {
                    if (hid != proxy) returnProxy(proxy);
                    return;
                }
                hid = (BluetoothHidDevice) proxy;
                run(() -> {
                    BluetoothHidDeviceAppSdpSettings record = new BluetoothHidDeviceAppSdpSettings(
                            "Mobile Mouse", "Bluetooth touchpad and keyboard", "Mobile Mouse",
                            BluetoothHidDevice.SUBCLASS1_COMBO, ComboDescriptor.descriptor());
                    registering = hid.registerApp(record, null, null, HidSession.this::run, callback);
                    if (!registering) fail(PROFILE_ERROR);
                });
            })) returnProxy(proxy);
        }

        @Override public void onServiceDisconnected(int profile) {
            run(() -> fail("Служба Bluetooth остановлена. Включите Bluetooth и повторите подключение."));
        }
    };

    private void returnProxy(BluetoothProfile proxy) {
        try { adapter.closeProfileProxy(HID, proxy); } catch (RuntimeException ignored) {}
    }

    void allowNewPairing(long elapsedMs, Set<BluetoothDevice> previousBonds) {
        run(() -> {
            acceptUntil = elapsedMs;
            alreadyPaired = previousBonds;
        });
    }

    void connect(BluetoothDevice device) {
        run(() -> {
            if (!ready || peer != null) return;
            begin(device);
            int state = hid.getConnectionState(device);
            if (state == BluetoothProfile.STATE_CONNECTED) linked(device);
            else if (state != BluetoothProfile.STATE_CONNECTING && !hid.connect(device)) fail(LINK_ERROR);
        });
    }

    private void begin(BluetoothDevice device) {
        peer = device;
        acceptUntil = 0;
        notifyUi(() -> listener.onConnecting(device));
        worker.postDelayed(linkTimeout, 18000);
    }

    private void linked(BluetoothDevice device) {
        if (connected) return;
        worker.removeCallbacks(linkTimeout);
        connected = true;
        notifyUi(() -> listener.onConnected(device));
    }

    private final BluetoothHidDevice.Callback callback = new BluetoothHidDevice.Callback() {
        @Override public void onAppStatusChanged(BluetoothDevice pluggedDevice, boolean registered) {
            worker.removeCallbacks(profileTimeout);
            if (!registered) {
                fail(ready ? "Android отключил мышь и клавиатуру. Откройте приложение и подключитесь снова." : PROFILE_ERROR);
                return;
            }
            if (!ready) {
                ready = true;
                notifyUi(listener::onReady);
            }
        }

        @Override public void onConnectionStateChanged(BluetoothDevice device, int state) {
            if (device == null) return;
            if (state == BluetoothProfile.STATE_CONNECTED || state == BluetoothProfile.STATE_CONNECTING) {
                if (peer == null && SystemClock.elapsedRealtime() < acceptUntil
                        && !alreadyPaired.contains(device)) begin(device);
                if (!device.equals(peer)) {
                    // Ignore automatic connections from a different PC remembered by Android.
                    hid.disconnect(device);
                    return;
                }
                if (state == BluetoothProfile.STATE_CONNECTED) linked(device);
            } else if (state == BluetoothProfile.STATE_DISCONNECTED && device.equals(peer)) {
                fail(connected ? "Связь с компьютером потеряна." : LINK_ERROR);
            }
        }

        @Override public void onVirtualCableUnplug(BluetoothDevice device) {
            if (device != null && device.equals(peer)) fail("Компьютер отключил мышь и клавиатуру. Проверьте сопряжение устройств.");
        }

        @Override public void onSetProtocol(BluetoothDevice device, byte protocol) {
            if (device != null && device.equals(peer))
                mouse.setBootProtocol(protocol == BluetoothHidDevice.PROTOCOL_BOOT_MODE);
        }

        @Override public void onGetReport(BluetoothDevice device, byte type, byte id, int bufferSize) {
            if (device == null || !device.equals(peer)) return;
            byte[] data;
            if (type == BluetoothHidDevice.REPORT_TYPE_INPUT && id == MouseReports.ID) {
                data = mouse.snapshot();
            } else if (type == BluetoothHidDevice.REPORT_TYPE_INPUT && id == KeyboardReports.ID) {
                data = keyboard.snapshot();
            } else if (type == BluetoothHidDevice.REPORT_TYPE_OUTPUT && id == KeyboardReports.ID) {
                data = keyboard.ledReport();
            } else if (type == BluetoothHidDevice.REPORT_TYPE_INPUT || type == BluetoothHidDevice.REPORT_TYPE_OUTPUT) {
                hid.reportError(device, BluetoothHidDevice.ERROR_RSP_INVALID_RPT_ID);
                return;
            } else {
                hid.reportError(device, BluetoothHidDevice.ERROR_RSP_UNSUPPORTED_REQ);
                return;
            }
            hid.replyReport(device, type, id, ComboDescriptor.fitReply(data, bufferSize));
        }

        @Override public void onSetReport(BluetoothDevice device, byte type, byte id, byte[] data) {
            if (device == null || !device.equals(peer)) return;
            byte status;
            if (type != BluetoothHidDevice.REPORT_TYPE_OUTPUT) {
                status = BluetoothHidDevice.ERROR_RSP_UNSUPPORTED_REQ;
            } else if (id != KeyboardReports.ID) {
                status = BluetoothHidDevice.ERROR_RSP_INVALID_RPT_ID;
            } else {
                status = updateLeds(data) ? BluetoothHidDevice.ERROR_RSP_SUCCESS
                        : BluetoothHidDevice.ERROR_RSP_INVALID_PARAM;
            }
            // SET_REPORT requires a handshake, including success. Interrupt data needs no reply.
            hid.reportError(device, status);
        }

        @Override public void onInterruptData(BluetoothDevice device, byte id, byte[] data) {
            if (device != null && device.equals(peer) && id == KeyboardReports.ID) updateLeds(data);
        }
    };

    private boolean updateLeds(byte[] data) {
        if (!keyboard.setLeds(data)) return false;
        boolean caps = (data[0] & 2) != 0;
        notifyUi(() -> listener.onCapsLockChanged(caps));
        return true;
    }

    private boolean send(byte id, byte[] data) {
        if (!connected) return false;
        if (hid.sendReport(peer, id, data)) return true;
        fail("Компьютер перестал принимать команды. Подключитесь снова.");
        return false;
    }

    void move(int x, int y) { run(() -> mouse.move(x, y)); }
    void scroll(int wheel) { run(() -> mouse.scroll(wheel)); }
    void press(int mask) { run(() -> mouse.press(mask)); }
    void release(int mask) { run(() -> mouse.release(mask)); }
    void click(int mask) { run(() -> mouse.click(mask)); }
    void keyDown(int usage, int modifiers) { run(() -> keyboard.down(usage, modifiers)); }
    void keyUp(int usage) { run(() -> keyboard.up(usage)); }
    void keyClick(int usage, int modifiers) { run(() -> keyboard.click(usage, modifiers)); }
    void releaseAll() { run(this::releaseInputs); }

    private void releaseInputs() {
        try {
            keyboard.releaseAll();
        } finally {
            mouse.releaseAll();
        }
    }

    void close(Runnable finished) {
        if (closed) return;
        closed = true;
        worker.post(() -> {
            if (hid != null) {
                try { releaseInputs(); } catch (RuntimeException ignored) {}
                if (peer != null) {
                    try { hid.disconnect(peer); } catch (RuntimeException ignored) {}
                }
                if (registering) {
                    try { hid.unregisterApp(); } catch (RuntimeException ignored) {}
                }
                returnProxy(hid);
                hid = null;
            }
            thread.quitSafely();
            ui.post(finished);
        });
    }
}
