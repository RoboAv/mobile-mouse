package ru.mobilemouse;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

/** Eight-byte keyboard reports are identical in Bluetooth boot and report modes. */
final class KeyboardReports {
    static final byte ID = 1;
    static final int CTRL = 1, SHIFT = 2, ALT = 4, WIN = 8;
    private static final int LAST_KEY = 0xDD;
    private static final byte ERROR_ROLLOVER = 1;
    private static final int LED_MASK = 0x1F;

    private final ComboDescriptor.Sender sender;
    // Keep each key's own modifiers so that releasing one key cannot release another's Shift.
    private final Map<Integer, Integer> held = new LinkedHashMap<>();
    private byte leds;

    KeyboardReports(ComboDescriptor.Sender sender) {
        this.sender = sender;
    }

    static byte[] descriptor() {
        return new byte[] {
            0x05, 0x01, 0x09, 0x06,                  // Generic Desktop, Keyboard
            (byte) 0xA1, 0x01, (byte) 0x85, ID,      // Application, report ID
            0x05, 0x07,                              // Keyboard/Keypad
            0x19, (byte) 0xE0, 0x29, (byte) 0xE7,   // Left Ctrl through right GUI
            0x15, 0x00, 0x25, 0x01,
            0x75, 0x01, (byte) 0x95, 0x08,
            (byte) 0x81, 0x02,                       // Eight modifier bits
            0x75, 0x08, (byte) 0x95, 0x01,
            (byte) 0x81, 0x01,                       // Reserved byte
            0x05, 0x08, 0x19, 0x01, 0x29, 0x05,     // Num, Caps, Scroll, Compose, Kana
            0x75, 0x01, (byte) 0x95, 0x05,
            (byte) 0x91, 0x02,                       // Five output LED bits
            0x75, 0x03, (byte) 0x95, 0x01,
            (byte) 0x91, 0x01,                       // Three padding bits
            0x05, 0x07, 0x19, 0x00, 0x29, (byte) LAST_KEY,
            0x15, 0x00, 0x26, (byte) LAST_KEY, 0x00,
            0x75, 0x08, (byte) 0x95, 0x06,
            (byte) 0x81, 0x00,                       // Array of six non-modifier keys
            (byte) 0xC0
        };
    }

    private boolean valid(int usage, int modifiers) {
        if ((modifiers & ~0xFF) != 0) return false;
        if (usage == 0) return modifiers != 0;
        return usage >= 4 && usage <= LAST_KEY;
    }

    void down(int usage, int modifiers) {
        if (!valid(usage, modifiers) || held.containsKey(usage)) return;
        held.put(usage, modifiers);
        sender.send(snapshot());
    }

    void up(int usage) {
        if (held.remove(usage) != null) sender.send(snapshot());
    }

    void click(int usage, int modifiers) {
        if (!valid(usage, modifiers) || (usage != 0 && held.containsKey(usage))) return;
        byte[] before = snapshot();
        byte[] pressed = packet(usage, modifiers);
        if (!Arrays.equals(pressed, before) && sender.send(pressed)) sender.send(before);
    }

    void releaseAll() {
        if (held.isEmpty()) return;
        held.clear();
        sender.send(snapshot());
    }

    byte[] snapshot() {
        return packet(0, 0);
    }

    private byte[] packet(int tap, int modifiers) {
        byte[] result = new byte[8];
        int next = 2;
        for (Map.Entry<Integer, Integer> key : held.entrySet()) {
            modifiers |= key.getValue();
            if (key.getKey() == 0) continue;
            if (next < result.length) result[next] = key.getKey().byteValue();
            next++;
        }
        result[0] = (byte) modifiers;
        if (tap != 0) {
            if (next < result.length) result[next] = (byte) tap;
            next++;
        }
        // USB HID boot keyboards signal overflow in every slot until six or fewer keys remain.
        if (next > result.length) Arrays.fill(result, 2, result.length, ERROR_ROLLOVER);
        return result;
    }

    boolean setLeds(byte[] data) {
        if (data == null || data.length != 1) return false;
        leds = (byte) (data[0] & LED_MASK);
        return true;
    }

    byte[] ledReport() {
        return new byte[] {leds};
    }
}
