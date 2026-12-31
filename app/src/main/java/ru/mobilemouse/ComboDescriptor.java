package ru.mobilemouse;

import java.util.Arrays;

/** One HID service with separate keyboard and mouse application collections. */
public final class ComboDescriptor {
    private ComboDescriptor() {}

    public interface Sender {
        boolean send(byte[] data);
    }

    public static byte[] descriptor() {
        byte[] keyboard = KeyboardReports.descriptor();
        byte[] mouse = MouseReports.descriptor();
        byte[] result = Arrays.copyOf(keyboard, keyboard.length + mouse.length);
        System.arraycopy(mouse, 0, result, keyboard.length, mouse.length);
        return result;
    }

    /** HIDP GET_REPORT counts the ID in BufferSize. Android passes that ID separately. */
    static byte[] fitReply(byte[] data, int bufferSize) {
        return bufferSize > 0 && bufferSize <= data.length
                ? Arrays.copyOf(data, bufferSize - 1) : data;
    }
}
