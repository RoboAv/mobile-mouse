package ru.mobilemouse;

/** State and wire format for one Bluetooth HID mouse connection. */
public final class MouseReports {
    public interface Sender {
        boolean send(byte[] data);
    }

    public static final int LEFT = 1;
    public static final int RIGHT = 2;
    public static final int MIDDLE = 4;
    private static final int BUTTONS = LEFT | RIGHT | MIDDLE;
    private static final int LIMIT = 127;

    private final Sender sender;
    private int held;
    private boolean boot;

    public MouseReports(Sender sender) {
        this.sender = sender;
    }

    public static byte[] descriptor() {
        return new byte[] {
            0x05, 0x01,             // Generic Desktop
            0x09, 0x02,             // Mouse
            (byte) 0xA1, 0x01,      // Application collection
            0x09, 0x01,             // Pointer
            (byte) 0xA1, 0x00,      // Physical collection
            0x05, 0x09,             // Buttons
            0x19, 0x01, 0x29, 0x03, // Usages 1..3
            0x15, 0x00, 0x25, 0x01, // Logical range 0..1
            0x75, 0x01, (byte) 0x95, 0x03,
            (byte) 0x81, 0x02,      // Three independent button bits
            0x75, 0x05, (byte) 0x95, 0x01,
            (byte) 0x81, 0x01,      // Five padding bits
            0x05, 0x01,             // Generic Desktop
            0x09, 0x30, 0x09, 0x31, 0x09, 0x38, // X, Y, wheel
            0x15, (byte) 0x81, 0x25, 0x7F,       // Logical range -127..127
            0x75, 0x08, (byte) 0x95, 0x03,
            (byte) 0x81, 0x06,      // Three signed relative bytes
            (byte) 0xC0, (byte) 0xC0
        };
    }

    public void reset() {
        held = 0;
        boot = false;
    }

    public void setBootProtocol(boolean boot) {
        this.boot = boot;
    }

    /** Android passes this ID separately. Bluetooth HID boot mice always use ID 2. */
    public byte reportId() {
        return (byte) (boot ? 2 : 0);
    }

    public byte[] snapshot() {
        return packet(held, 0, 0, 0);
    }

    private byte[] packet(int buttons, int x, int y, int wheel) {
        if (boot) return new byte[] {(byte) buttons, (byte) x, (byte) y};
        return new byte[] {(byte) buttons, (byte) x, (byte) y, (byte) wheel};
    }

    public void press(int mask) {
        setHeld(held | (mask & BUTTONS));
    }

    public void release(int mask) {
        setHeld(held & ~mask);
    }

    public void releaseAll() {
        setHeld(0);
    }

    private void setHeld(int buttons) {
        if (held == buttons) return;
        held = buttons;
        sender.send(snapshot());
    }

    public void click(int mask) {
        int pressed = held | (mask & BUTTONS);
        if (pressed != held && sender.send(packet(pressed, 0, 0, 0))) {
            sender.send(snapshot());
        }
    }

    public void move(int dx, int dy) {
        relative(dx, dy, 0);
    }

    public void scroll(int wheel) {
        if (!boot) relative(0, 0, wheel);
    }

    private void relative(int x, int y, int wheel) {
        long largest = Math.max(Math.abs((long) x), Math.abs((long) y));
        largest = Math.max(largest, Math.abs((long) wheel));
        long count = (largest + LIMIT - 1) / LIMIT;
        // Interpolate both axes together to follow the same straight line on fast swipes.
        int prevX = 0, prevY = 0, prevWheel = 0;
        for (long step = 1; step <= count; step++) {
            int nextX = (int) (x * step / count);
            int nextY = (int) (y * step / count);
            int nextWheel = (int) (wheel * step / count);
            if (!sender.send(packet(held, nextX - prevX, nextY - prevY, nextWheel - prevWheel))) {
                return;
            }
            prevX = nextX;
            prevY = nextY;
            prevWheel = nextWheel;
        }
    }
}
